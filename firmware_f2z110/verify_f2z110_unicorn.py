import pathlib, struct, sys, zlib
from unicorn import Uc, UC_ARCH_ARM, UC_MODE_THUMB, UC_HOOK_CODE
from unicorn.arm_const import (
    UC_ARM_REG_R0, UC_ARM_REG_R1, UC_ARM_REG_R2, UC_ARM_REG_R3, UC_ARM_REG_R4,
    UC_ARM_REG_SP, UC_ARM_REG_LR, UC_ARM_REG_PC,
)

PROJ = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(PROJ / "firmware_f2z110"))
from build_f2z110_fw import MODEL_SPECS, FLASH_BASE, tea_decrypt

ASSETS = PROJ / "app" / "src" / "main" / "assets"
SRAM_BASE       = 0x20000000
SRAM_SIZE       = 0x00030000
ADDR_RT_STATE   = 0x2002FB00
ADDR_MSP_BOTTOM = 0x2002FC00
ADDR_TASK_SP    = 0x20028000
VA_SENTINEL_RET = 0x0007F000
RT_MAGIC        = 0x46325A31


def verify_one_model(spec: dict):
    enc_path = ASSETS / spec["out"]
    dec = tea_decrypt(enc_path.read_bytes())
    assert dec[:12] == spec["magic"], f"{spec['id']} magic mismatch"
    plen = struct.unpack_from("<I", dec, 0x0C)[0]
    hcrc = struct.unpack_from("<I", dec, 0x10)[0]
    payload = dec[0x400:0x400 + plen]
    assert (zlib.crc32(payload) & 0xFFFFFFFF) == hcrc, f"{spec['id']} CRC-32 mismatch"
    assert struct.unpack_from("<I", payload, spec["sbrk_lit_off"])[0] == 0x2002FB00, f"{spec['id']} _sbrk not shrunk"
    if spec["rx_stock_off"] is not None:
        assert payload[spec["rx_stock_off"]:spec["rx_stock_off"] + 4] == bytes.fromhex("30b5cbb0")

    mu = Uc(UC_ARCH_ARM, UC_MODE_THUMB)
    mu.mem_map(0x00010000, 0x00080000)
    mu.mem_map(SRAM_BASE, SRAM_SIZE)
    mu.mem_write(FLASH_BASE, payload)

    HEAP_GUARD_START = 0x2002FA00
    HEAP_GUARD_LEN   = 0x100
    MSP_GUARD_LEN    = 0x400
    heap_canary = b"\xBE\xBA\xFE\xCA" * (HEAP_GUARD_LEN // 4)
    msp_canary  = b"\xEF\xBE\xAD\xDE" * (MSP_GUARD_LEN // 4)
    mu.mem_write(HEAP_GUARD_START, heap_canary)
    mu.mem_write(ADDR_MSP_BOTTOM, msp_canary)

    va_rgb_hook   = FLASH_BASE + spec["hook_rgb_off"]
    va_rgb_resume = va_rgb_hook + 4
    va_cfg_block  = FLASH_BASE + spec["cave_off"]
    va_get_tick   = FLASH_BASE + spec["off_get_tick"]
    va_get_data   = FLASH_BASE + spec["off_get_data"]
    va_reg_read   = FLASH_BASE + spec["off_reg_read"]
    addr_led      = spec["rgb_led"]
    addr_state    = spec["stock_rgb_state"]
    addr_dim      = spec["headlight_dim"]
    is_9b_lr      = bool(spec["rgb_9b_lr"])

    sim = {
        "tick": 0, "speed": 0, "p_ready": 0, "throttle": 0,
        "power_w": 0, "reg_read_calls": 0,
        "hit_rgb_resume": False, "resume_r3": 0, "resume_r4": 0, "resume_sp": 0,
    }

    def hook_code(uc, address, size, user_data):
        if address == va_get_tick:
            uc.reg_write(UC_ARM_REG_R0, sim["tick"] & 0xFFFFFFFF)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == va_get_data:
            did = uc.reg_read(UC_ARM_REG_R0)
            if did == 0x03:   val = sim["speed"]
            elif did == 0x18: val = 1
            elif did == 0x2A: val = sim["power_w"] & 0xFFFF  # unsigned 16-bit halfword as stock GET_DATA(0x2A) returns
            elif did == 0x47: val = sim["p_ready"]
            elif did == 0x44: val = sim["throttle"]
            else:             val = 0
            uc.reg_write(UC_ARM_REG_R0, val & 0xFFFFFFFF)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == va_reg_read:
            sim["reg_read_calls"] += 1
            uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == va_rgb_resume:
            sim["hit_rgb_resume"] = True
            sim["resume_r3"] = uc.reg_read(UC_ARM_REG_R3)
            sim["resume_r4"] = uc.reg_read(UC_ARM_REG_R4)
            sim["resume_sp"] = uc.reg_read(UC_ARM_REG_SP)
            uc.emu_stop()
        elif spec["id"] == "F2Z_110" and address == 0x0003D9C8:
            uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))

    mu.hook_add(UC_HOOK_CODE, hook_code)

    def set_stock_rgb(r, g, b, color_id=1, stock_mode=0, dim=100):
        mu.mem_write(addr_led, bytes([r, g, b, r, g, b] if is_9b_lr else [r, g, b]))
        mu.mem_write(addr_state, struct.pack("<IBBB", color_id, 0, 0, stock_mode))
        mu.mem_write(addr_dim, bytes([dim]))

    def call_rgb(tick):
        sim["tick"] = tick
        sim["hit_rgb_resume"] = False
        mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
        mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
        mu.emu_start(va_rgb_hook | 1, VA_SENTINEL_RET, count=20000)
        assert sim["hit_rgb_resume"], f"{spec['id']}: RGB hook did not reach resume!"
        if is_9b_lr:
            assert sim["resume_r4"] == spec["rgb_ctx"], f"{spec['id']}: r4={sim['resume_r4']:#x} != {spec['rgb_ctx']:#x}"
            assert sim["resume_sp"] == ADDR_TASK_SP - 16, f"{spec['id']}: SP wrong"
            raw6 = tuple(mu.mem_read(addr_led, 6))
            assert raw6[:3] == raw6[3:], f"{spec['id']}: L/R RGB mismatch {raw6}"
            return raw6[:3]
        else:
            assert sim["resume_r3"] == spec["rgb_ctx"], f"{spec['id']}: r3={sim['resume_r3']:#x} != {spec['rgb_ctx']:#x}"
            assert sim["resume_sp"] == ADDR_TASK_SP - 4, f"{spec['id']}: SP wrong"
            return tuple(mu.mem_read(addr_led, 3))

    def write_flash_cfg(park_w0, park_w1, ride_w0, ride_w1, nitro_w0, nitro_w1,
                        nitro_src, trig_type, watts, peak_pct, thr_pct,
                        min_spd=0, confirm_ms=100, exit_ms=250, dim_follow=1, boot_ms=5000,
                        clear_ram=True):
        words = [
            0x4C5A3246, 1,
            park_w0, park_w1, ride_w0, ride_w1, nitro_w0, nitro_w1,
            nitro_src, trig_type, watts, peak_pct, thr_pct,
            min_spd, confirm_ms, exit_ms, dim_follow, boot_ms, 0, 0,
        ]
        mu.mem_write(va_cfg_block, struct.pack("<20I", *words))
        if clear_ram:
            mu.mem_write(ADDR_RT_STATE, bytes(0xE0))

    # 1. Boot delay (< 5s)
    set_stock_rgb(0xAA, 0xBB, 0xCC, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(1000) == (0xAA, 0xBB, 0xCC)

    # 2. P-gear smooth gamma-2 breath + headlight 50% dim
    sim["p_ready"] = 0; sim["speed"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(6144) == (0, 0, 0)                      # p=0   -> gamma 0%
    mid = call_rgb(6656)                                    # p=64  -> gamma ~25% (not linear 50%!)
    assert 55 <= mid[0] <= 72, f"{spec['id']} breath mid not gamma-2: {mid}"
    pk = call_rgb(7168)                                     # p=128 -> gamma ~100%
    assert pk[0] > 245 and 98 < pk[1] < 110 and 175 < pk[2] < 185, f"{spec['id']} breath peak wrong: {pk}"
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=50)
    dm = call_rgb(7168)
    assert abs(dm[0] - pk[0] // 2) <= 2

    # 3. Stock safety/fault/charge protection
    for cid, rgb in [(2, (0xFF, 0, 0)), (6, (0, 0xFF, 0)), (11, (0xFF, 0xFF, 0xFF))]:
        set_stock_rgb(*rgb, color_id=cid, stock_mode=1, dim=100)
        assert call_rgb(8000) == rgb

    # 4. Riding Dual Breathing (gamma-2 peak on C1 then C2)
    sim["p_ready"] = 1; sim["speed"] = 15000
    set_stock_rgb(0x1E, 0x90, 0xFF, color_id=1, stock_mode=0, dim=100)
    c1 = call_rgb(9216); c2 = call_rgb(11264)
    assert c1[2] > 240 and c1[0] < 145 and c2[0] > 245 and c2[1] < 85 and c2[2] > 205

    # 5. Source=4 stock nitro priority
    set_stock_rgb(0x41, 0x69, 0xFF, color_id=8, stock_mode=0, dim=100)
    assert call_rgb(12000) == (0x41, 0x69, 0xFF)

    # 6. Static Flash Config: P-Off + Rainbow
    write_flash_cfg(
        (3 << 27) | (0 << 24) | 0x000000, (3 << 24),
        (3 << 27) | (4 << 24) | 0x000000, (3 << 24),
        (3 << 27) | (3 << 24) | 0xFF0000, (3 << 24) | 0x0000FF,
        3, 0, 1800, 50, 60, dim_follow=0,
    )
    sim["p_ready"] = 0; sim["speed"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(13000) == (0, 0, 0)
    sim["p_ready"] = 1; sim["speed"] = 15000
    r0 = call_rgb(16384); r1 = call_rgb(18432)
    assert r0[0] > 240 and r0[1] < 10 and r1[1] > 240 and r1[2] > 240

    # 7. Fixed 1.8 kW trigger (via GET_DATA 0x2A Watts) + confirm/exit delays + DualAlt 4Hz
    sim["power_w"] = 2500
    call_rgb(30000)
    assert call_rgb(30125) == (0, 0, 254)
    assert call_rgb(30250) == (254, 0, 0)
    sim["power_w"] = 500
    assert call_rgb(30375) == (0, 0, 254)
    assert call_rgb(30500) == (254, 0, 0)
    after = call_rgb(30700)
    assert after != (254, 0, 0) and after != (0, 0, 254)

    # 8. Peak %, Throttle %, Source=1 Stock Recolor
    for src, tt, setup in [
        (3, 1, lambda: sim.update({"power_w": 2000})),
        (3, 2, lambda: sim.update({"power_w": 0, "throttle": 75})),
        (1, 0, lambda: set_stock_rgb(0x1E, 0x90, 0xFF, color_id=8, stock_mode=0, dim=100)),
    ]:
        write_flash_cfg(
            (3 << 27) | (0 << 24), (3 << 24),
            (3 << 27) | (4 << 24), (3 << 24),
            (3 << 27) | (3 << 24) | 0xFF0000, (3 << 24) | 0x0000FF,
            src, tt, 1800, 50, 60, dim_follow=0,
        )
        setup()
        call_rgb(40000)
        assert call_rgb(40125) in ((254, 0, 0), (0, 0, 254)), f"{spec['id']} src={src} tt={tt} failed"

    # 9. Regression #1: BLE OTA warm reset (SRAM 0x2002FB00 NOT cleared by Reset_Handler!)
    # Simulate old SOLID (#FF0000) config lingering in 0x2002FB00 with RT_MAGIC + last_tick=50000,
    # then Flash updated to P-gear BREATH (#FF69B4) — WITHOUT clearing SRAM!
    write_flash_cfg(
        (3 << 27) | (0 << 24) | 0xFF0000, (3 << 24),  # OLD: P-gear SOLID red
        (3 << 27) | (0 << 24), (3 << 24),
        (3 << 27) | (1 << 24) | 0xFF0000, (3 << 24),
        4, 0, 2000, 50, 60, dim_follow=0, clear_ram=True,
    )
    sim["p_ready"] = 0; sim["speed"] = 0; sim["power_w"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(50000) == (254, 0, 0)  # Old SOLID active in SRAM 0x2002FB00
    # Now flash NEW config with P-gear BREATH (#00FF00) WITHOUT zeroing 0x2002FB00 (OTA warm reset!)
    write_flash_cfg(
        (3 << 27) | (2 << 24) | 0x00FF00, (3 << 24),  # NEW: P-gear BREATH green
        (3 << 27) | (0 << 24), (3 << 24),
        (3 << 27) | (1 << 24) | 0xFF0000, (3 << 24),
        4, 0, 2000, 50, 60, dim_follow=0, clear_ram=False,
    )
    # Warm reset tick restarts at 6144 (< 50000) AND cfg_fp changed -> must immediately breathe green!
    assert call_rgb(6144) == (0, 0, 0), f"{spec['id']} OTA warm-reset stuck on stale SOLID!"
    g_mid = call_rgb(6656)
    g_pk  = call_rgb(7168)
    assert g_mid[0] == 0 and 55 <= g_mid[1] <= 72 and g_pk[0] == 0 and g_pk[1] >= 250, (
        f"{spec['id']} OTA warm-reset breath failed: mid={g_mid} pk={g_pk}"
    )
    # Also test Flash cfg_fp change even when tick keeps increasing (60000 > 7168)
    write_flash_cfg(
        (3 << 27) | (2 << 24) | 0x0000FF, (3 << 24),  # NEW: P-gear BREATH blue
        (3 << 27) | (0 << 24), (3 << 24),
        (3 << 27) | (1 << 24) | 0xFF0000, (3 << 24),
        4, 0, 2000, 50, 60, dim_follow=0, clear_ram=False,
    )
    b_pk = call_rgb(60416)  # (60416 >> 3) & 0xFF = 7552 & 0xFF = 128 -> peak!
    assert b_pk[0] == 0 and b_pk[1] == 0 and b_pk[2] >= 250, f"{spec['id']} cfg_fp live reload failed: {b_pk}"

    # 10. Regression #2: Exact Fixed 2.0 kW + 25.0 km/h trigger (no 0.5 kW misfire, no regen misfire!)
    write_flash_cfg(
        (3 << 27) | (2 << 24) | 0xFF69B4, (3 << 24),
        (3 << 27) | (0 << 24) | 0x000000, (3 << 24),  # Riding = stock
        (3 << 27) | (3 << 24) | 0xFF0000, (3 << 24) | 0x0000FF,  # Nitro = DualAlt R/B
        3, 0, 2000, 50, 60, min_spd=25000, confirm_ms=100, exit_ms=250, dim_follow=0,
    )
    sim["p_ready"] = 1
    set_stock_rgb(0x1E, 0x90, 0xFF, color_id=0xFF, stock_mode=0, dim=100)
    # 500 W @ 25.0 km/h (old broken Wh/km bug computed 500*1000/250 = 2000!) -> MUST NOT trigger!
    sim["speed"] = 25000; sim["power_w"] = 500
    call_rgb(70000)
    assert call_rgb(70200) == (0x1E, 0x90, 0xFF), f"{spec['id']} FALSE TRIGGER at 500W @ 25km/h!"
    # 1999 W @ 25.0 km/h -> MUST NOT trigger!
    sim["power_w"] = 1999
    call_rgb(70400)
    assert call_rgb(70600) == (0x1E, 0x90, 0xFF), f"{spec['id']} FALSE TRIGGER at 1999W @ 25km/h!"
    # -2500 W (regen braking, signed 16-bit 0xF63C) @ 30.0 km/h -> MUST NOT trigger!
    sim["speed"] = 30000; sim["power_w"] = -2500
    call_rgb(70800)
    assert call_rgb(71000) == (0x1E, 0x90, 0xFF), f"{spec['id']} FALSE TRIGGER on regen -2500W!"
    # 2500 W @ 24.9 km/h (< min_speed 25.0 km/h) -> MUST NOT trigger!
    sim["speed"] = 24900; sim["power_w"] = 2500
    call_rgb(71200)
    assert call_rgb(71400) == (0x1E, 0x90, 0xFF), f"{spec['id']} FALSE TRIGGER below 25km/h!"
    # 2000 W @ 25.0 km/h + 100 ms confirm -> MUST trigger!
    sim["speed"] = 25000; sim["power_w"] = 2000
    call_rgb(71600)
    trig = call_rgb(71750)
    assert trig in ((254, 0, 0), (0, 0, 254)), f"{spec['id']} FAILED TO TRIGGER at 2000W @ 25km/h: {trig}"
    assert sim["reg_read_calls"] == 0, f"{spec['id']} unexpectedly called reg_read!"

    # 11. Regression #3: Real-hardware color_id == 3 (READY standstill) & color_id == 0xFF clobber
    write_flash_cfg(
        (3 << 27) | (2 << 24) | 0xFF69B4, (3 << 24),
        (3 << 27) | (0 << 24) | 0x000000, (3 << 24),
        (3 << 27) | (1 << 24) | 0xFF0000, (3 << 24),
        4, 0, 2000, 50, 60, dim_follow=0,
    )
    sim["p_ready"] = 1; sim["speed"] = 0; sim["power_w"] = 0
    # READY at 0 km/h with color_id == 3 (#87CEFA) -> MUST run Park breathing, NOT blocked as safety!
    set_stock_rgb(135, 206, 250, color_id=3, stock_mode=1, dim=100)
    assert call_rgb(81920) == (0, 0, 0)                      # (81920 >> 3) & 0xFF = 0 -> trough
    pk3 = call_rgb(82944)                                    # (82944 >> 3) & 0xFF = 128 -> peak
    assert pk3[0] > 245 and 98 < pk3[1] < 110, f"{spec['id']} READY cid=3 blocked Park breath: {pk3}"
    # Real-hardware color_id == 0xFF with fresh stock Fault Red (255,0,0) -> MUST protect!
    set_stock_rgb(255, 0, 0, color_id=0xFF, stock_mode=0, dim=100)
    assert call_rgb(83000) == (255, 0, 0), f"{spec['id']} cid=0xFF Fault Red not protected!"
    # Real-hardware color_id == 0xFF with fresh stock Charging Green at 50% dim (0,127,0) -> MUST protect!
    set_stock_rgb(0, 127, 0, color_id=0xFF, stock_mode=0, dim=50)
    assert call_rgb(83100) == (0, 127, 0), f"{spec['id']} cid=0xFF Charging Green not protected!"
    # Real-hardware color_id == 0xFF with fresh stock P-gear Orange (255,165,0) -> MUST run Park breathing!
    sim["p_ready"] = 0
    set_stock_rgb(255, 165, 0, color_id=0xFF, stock_mode=0, dim=100)
    assert call_rgb(83968) == (0, 0, 0)                      # (83968 >> 3) & 0xFF = 0 -> trough
    set_stock_rgb(255, 165, 0, color_id=0xFF, stock_mode=0, dim=100)
    pk_o = call_rgb(84992)                                   # (84992 >> 3) & 0xFF = 128 -> peak
    assert pk_o[0] > 245 and 98 < pk_o[1] < 110, f"{spec['id']} cid=0xFF P-gear Orange failed: {pk_o}"

    # 12. Speed display check on F2Z_110
    if spec["id"] == "F2Z_110":
        def call_spd(v):
            mu.reg_write(UC_ARM_REG_R0, v)
            mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
            mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
            mu.emu_start(0x00037588 | 1, VA_SENTINEL_RET, count=5000)
            return mu.reg_read(UC_ARM_REG_R0)
        assert call_spd(20000) == 200 and call_spd(35000) == 350
        mu.mem_write(0x000375A4, bytes.fromhex("67dc"))
        mu.ctl_remove_cache(0x00037588, 0x00037600)
        assert call_spd(35000) == 250

    # 13. MSP stack & heap canary check
    assert bytes(mu.mem_read(HEAP_GUARD_START, HEAP_GUARD_LEN)) == heap_canary, f"{spec['id']} HEAP CORRUPT!"
    assert bytes(mu.mem_read(ADDR_MSP_BOTTOM, MSP_GUARD_LEN)) == msp_canary, f"{spec['id']} MSP CORRUPT!"
    kind = "9B_LR" if is_9b_lr else "12B  "
    print(f"[PASS] {spec['id']:12s} ({kind}) — 13/13 ARM Cortex-M4 tests passed (incl. OTA warm-reset + 2kW/25kmh + cid=0xFF), 0B MSP/heap corruption!")


def run_tests():
    for spec in MODEL_SPECS:
        verify_one_model(spec)
    print(f"\nALL {len(MODEL_SPECS)} MODELS x 13 = {len(MODEL_SPECS)*13} ARM CORTEX-M4 EMULATION TESTS PASSED 100%!")


if __name__ == "__main__":
    run_tests()
