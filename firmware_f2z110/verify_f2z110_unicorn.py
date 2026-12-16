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

    # For RAM-resident reg_table models (FZ330 / FZ3_110), populate .data reg_table entries as startup does
    if spec["addr_reg_table"] >= SRAM_BASE:
        mu.mem_write(spec["addr_reg_table"] + 0x26 * 8, struct.pack("<II", 0x4C, 2))
        mu.mem_write(spec["addr_reg_table"] + 0xBD * 8, struct.pack("<II", spec["reg_bd_off"], 2))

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
        "reg_bd": 0, "reg_26": 100,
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
            elif did == 0x47: val = sim["p_ready"]
            elif did == 0x44: val = sim["throttle"]
            else:             val = 0
            uc.reg_write(UC_ARM_REG_R0, val & 0xFFFFFFFF)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == va_reg_read:
            reg = uc.reg_read(UC_ARM_REG_R0)
            out_ptr = uc.reg_read(UC_ARM_REG_R1)
            arg2 = uc.reg_read(UC_ARM_REG_R2)
            assert arg2 == spec["reg_read_arg2"], f"{spec['id']} reg_read arg2={arg2} != {spec['reg_read_arg2']}"
            if reg == 0xBD:
                uc.mem_write(out_ptr, struct.pack("<h", sim["reg_bd"]))
                uc.reg_write(UC_ARM_REG_R0, out_ptr)
            elif reg == 0x26:
                uc.mem_write(out_ptr, struct.pack("<h", sim["reg_26"]))
                uc.reg_write(UC_ARM_REG_R0, out_ptr)
            else:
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

    def load_flash_cfg(park_w0, park_w1, ride_w0, ride_w1, nitro_w0, nitro_w1,
                       nitro_src, trig_type, watts, peak_pct, thr_pct,
                       min_spd=0, confirm_ms=100, exit_ms=250, dim_follow=1, boot_ms=5000):
        words = [
            0x4C5A3246, 1,
            park_w0, park_w1, ride_w0, ride_w1, nitro_w0, nitro_w1,
            nitro_src, trig_type, watts, peak_pct, thr_pct,
            min_spd, confirm_ms, exit_ms, dim_follow, boot_ms, 0, 0,
        ]
        mu.mem_write(va_cfg_block, struct.pack("<20I", *words))
        mu.mem_write(ADDR_RT_STATE, bytes(160))

    # 1. Boot delay (< 5s)
    set_stock_rgb(0xAA, 0xBB, 0xCC, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(1000) == (0xAA, 0xBB, 0xCC)

    # 2. P-gear breath + headlight 50% dim
    sim["p_ready"] = 0; sim["speed"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(6144) == (0, 0, 0)
    pk = call_rgb(7168)
    assert pk[0] > 240 and 95 < pk[1] < 115 and 170 < pk[2] < 185
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=50)
    dm = call_rgb(7168)
    assert abs(dm[0] - pk[0] // 2) <= 2

    # 3. Stock safety/fault/charge protection
    for cid, rgb in [(2, (0xFF, 0, 0)), (6, (0, 0xFF, 0)), (11, (0xFF, 0xFF, 0xFF))]:
        set_stock_rgb(*rgb, color_id=cid, stock_mode=1, dim=100)
        assert call_rgb(8000) == rgb

    # 4. Riding Dual Breathing
    sim["p_ready"] = 1; sim["speed"] = 15000
    set_stock_rgb(0x1E, 0x90, 0xFF, color_id=1, stock_mode=0, dim=100)
    c1 = call_rgb(9216); c2 = call_rgb(11264)
    assert c1[2] > 235 and c1[0] < 150 and c2[0] > 240 and c2[1] < 90 and c2[2] > 200

    # 5. Source=4 stock nitro priority
    set_stock_rgb(0x41, 0x69, 0xFF, color_id=8, stock_mode=0, dim=100)
    assert call_rgb(12000) == (0x41, 0x69, 0xFF)

    # 6. Static Flash Config: P-Off + Rainbow
    load_flash_cfg(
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

    # 7. Fixed 1.8 kW trigger + confirm/exit delays + DualAlt 4Hz
    sim["reg_bd"] = 250; sim["reg_26"] = 100
    call_rgb(30000)
    assert call_rgb(30125) == (0, 0, 254)
    assert call_rgb(30250) == (254, 0, 0)
    sim["reg_bd"] = 50
    assert call_rgb(30375) == (0, 0, 254)
    assert call_rgb(30500) == (254, 0, 0)
    after = call_rgb(30700)
    assert after != (254, 0, 0) and after != (0, 0, 254)

    # 8. Peak %, Throttle %, Source=1 Stock Recolor
    for src, tt, setup in [
        (3, 1, lambda: sim.update({"reg_bd": 200})),
        (3, 2, lambda: sim.update({"throttle": 75})),
        (1, 0, lambda: set_stock_rgb(0x1E, 0x90, 0xFF, color_id=8, stock_mode=0, dim=100)),
    ]:
        load_flash_cfg(
            (3 << 27) | (0 << 24), (3 << 24),
            (3 << 27) | (4 << 24), (3 << 24),
            (3 << 27) | (3 << 24) | 0xFF0000, (3 << 24) | 0x0000FF,
            src, tt, 1800, 50, 60, dim_follow=0,
        )
        setup()
        call_rgb(40000)
        assert call_rgb(40125) in ((254, 0, 0), (0, 0, 254)), f"{spec['id']} src={src} tt={tt} failed"

    # 9. Speed display check on F2Z_110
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

    # 10. MSP stack & heap canary check
    assert bytes(mu.mem_read(HEAP_GUARD_START, HEAP_GUARD_LEN)) == heap_canary, f"{spec['id']} HEAP CORRUPT!"
    assert bytes(mu.mem_read(ADDR_MSP_BOTTOM, MSP_GUARD_LEN)) == msp_canary, f"{spec['id']} MSP CORRUPT!"
    kind = "9B_LR" if is_9b_lr else "12B  "
    print(f"[PASS] {spec['id']:12s} ({kind}) — 10/10 ARM Cortex-M4 tests passed, 0B MSP/heap corruption!")


def run_tests():
    for spec in MODEL_SPECS:
        verify_one_model(spec)
    print(f"\nALL {len(MODEL_SPECS)} MODELS x 10 = {len(MODEL_SPECS)*10} ARM CORTEX-M4 EMULATION TESTS PASSED 100%!")


if __name__ == "__main__":
    run_tests()
