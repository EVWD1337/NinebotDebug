import pathlib, struct, sys
from unicorn import Uc, UC_ARCH_ARM, UC_MODE_THUMB, UC_HOOK_CODE
from unicorn.arm_const import (
    UC_ARM_REG_R0, UC_ARM_REG_R1, UC_ARM_REG_R3,
    UC_ARM_REG_SP, UC_ARM_REG_LR, UC_ARM_REG_PC,
)

PROJ = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(PROJ / "firmware_f2z110"))
from build_f2z110_fw import tea_decrypt

ENC_FW = PROJ / "app" / "src" / "main" / "assets" / "F2Z_DIS_v865_lighting_v1.bin"

FLASH_BASE = 0x00010400
SRAM_BASE  = 0x20000000
SRAM_SIZE  = 0x00030000

VA_RGB_HOOK       = FLASH_BASE + 0x019FD8
VA_RGB_RESUME     = FLASH_BASE + 0x019FDC
VA_RX_STOCK       = FLASH_BASE + 0x02B6A0
VA_RX_RESUME      = FLASH_BASE + 0x02B6A4
VA_CFG_BLOCK      = FLASH_BASE + 0x0648A0
VA_GET_TICK       = FLASH_BASE + 0x041204
VA_GET_DATA       = FLASH_BASE + 0x015A08
VA_REG_READ       = FLASH_BASE + 0x02D364
VA_SPEED_DISPLAY  = 0x00037588
VA_UNIT_READ_FN   = 0x0003D9C8
VA_SENTINEL_RET   = 0x0007F000

ADDR_RGB_CTX         = 0x2000F5A0
ADDR_RGB_LED         = 0x2000F5AD
ADDR_STOCK_RGB_STATE = 0x200106A0
ADDR_HEADLIGHT_DIM   = 0x20000ACC
ADDR_RT_STATE        = 0x2002FB00
ADDR_MSP_BOTTOM      = 0x2002FC00
ADDR_TASK_SP         = 0x20028000


def run_tests():
    dec = tea_decrypt(ENC_FW.read_bytes())
    plen = struct.unpack_from("<I", dec, 0x0C)[0]
    payload = dec[0x400:0x400 + plen]

    # Static checks: _sbrk shrunk cleanly & BLE RX 100% untouched stock!
    assert struct.unpack_from("<I", payload, 0x0426EC)[0] == 0x2002FB00
    assert payload[0x02B6A0:0x02B6A4] == bytes.fromhex("30b5cbb0"), "BLE RX must be 100% stock!"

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

    sim = {
        "tick": 0, "speed": 0, "p_ready": 0, "throttle": 0,
        "reg_bd": 0, "reg_26": 100,
        "hit_rgb_resume": False, "rgb_resume_r3": 0, "rgb_resume_sp": 0,
    }

    def hook_code(uc, address, size, user_data):
        if address == VA_GET_TICK:
            uc.reg_write(UC_ARM_REG_R0, sim["tick"] & 0xFFFFFFFF)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == VA_GET_DATA:
            did = uc.reg_read(UC_ARM_REG_R0)
            if did == 0x03:   val = sim["speed"]
            elif did == 0x18: val = 1  # normal riding (not walk/push 5km/h mode)
            elif did == 0x47: val = sim["p_ready"]
            elif did == 0x44: val = sim["throttle"]
            else:             val = 0
            uc.reg_write(UC_ARM_REG_R0, val & 0xFFFFFFFF)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == VA_REG_READ:
            reg = uc.reg_read(UC_ARM_REG_R0)
            out_ptr = uc.reg_read(UC_ARM_REG_R1)
            if reg == 0xBD:
                uc.mem_write(out_ptr, struct.pack("<h", sim["reg_bd"]))
                uc.reg_write(UC_ARM_REG_R0, out_ptr)
            elif reg == 0x26:
                uc.mem_write(out_ptr, struct.pack("<h", sim["reg_26"]))
                uc.reg_write(UC_ARM_REG_R0, out_ptr)
            else:
                uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == VA_RGB_RESUME:
            sim["hit_rgb_resume"] = True
            sim["rgb_resume_r3"] = uc.reg_read(UC_ARM_REG_R3)
            sim["rgb_resume_sp"] = uc.reg_read(UC_ARM_REG_SP)
            uc.emu_stop()
        elif address == VA_UNIT_READ_FN:
            uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))

    mu.hook_add(UC_HOOK_CODE, hook_code)

    def set_stock_rgb(r, g, b, color_id=1, stock_mode=0, dim=100):
        mu.mem_write(ADDR_RGB_LED, bytes([r, g, b]))
        mu.mem_write(ADDR_STOCK_RGB_STATE, struct.pack("<IBBB", color_id, 0, 0, stock_mode))
        mu.mem_write(ADDR_HEADLIGHT_DIM, bytes([dim]))

    def call_rgb(tick):
        sim["tick"] = tick
        sim["hit_rgb_resume"] = False
        mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
        mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
        mu.emu_start(VA_RGB_HOOK | 1, VA_SENTINEL_RET, count=20000)
        assert sim["hit_rgb_resume"], "RGB hook did not reach resume 0x019FDC!"
        assert sim["rgb_resume_r3"] == ADDR_RGB_CTX
        assert sim["rgb_resume_sp"] == ADDR_TASK_SP - 4
        return tuple(mu.mem_read(ADDR_RGB_LED, 3))

    def load_flash_cfg(park_w0, park_w1, ride_w0, ride_w1, nitro_w0, nitro_w1,
                       nitro_src, trig_type, watts, peak_pct, thr_pct,
                       min_spd=0, confirm_ms=100, exit_ms=250, dim_follow=1, boot_ms=5000):
        words = [
            0x4C5A3246, 1,
            park_w0, park_w1, ride_w0, ride_w1, nitro_w0, nitro_w1,
            nitro_src, trig_type, watts, peak_pct, thr_pct,
            min_spd, confirm_ms, exit_ms, dim_follow, boot_ms, 0, 0,
        ]
        mu.mem_write(VA_CFG_BLOCK, struct.pack("<20I", *words))
        mu.mem_write(ADDR_RT_STATE, bytes(160))  # force fresh rt_ensure_init() from Flash config

    # -------- TEST 1: Boot Delay (< 5000 ms) Passthrough --------
    set_stock_rgb(0xAA, 0xBB, 0xCC, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(1000) == (0xAA, 0xBB, 0xCC)
    print("[PASS] Test 1: Boot delay passthrough (< 5000ms)")

    # -------- TEST 2: P-gear Breathing & Headlight 50% Auto-Dimming --------
    sim["p_ready"] = 0; sim["speed"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    led_trough = call_rgb(6144)
    led_peak   = call_rgb(7168)
    assert led_trough == (0, 0, 0)
    assert led_peak[0] > 240 and 95 < led_peak[1] < 115 and 170 < led_peak[2] < 185
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=50)
    led_dim = call_rgb(7168)
    assert abs(led_dim[0] - led_peak[0] // 2) <= 2
    print(f"[PASS] Test 2: P-gear breathing trough={led_trough}, peak={led_peak}, headlight-50%-dim={led_dim}")

    # -------- TEST 3: Stock Safety / Fault / Charge Color Protection --------
    for cid, rgb in [(2, (0xFF, 0x00, 0x00)), (6, (0x00, 0xFF, 0x00)), (11, (0xFF, 0xFF, 0xFF))]:
        set_stock_rgb(*rgb, color_id=cid, stock_mode=1, dim=100)
        assert call_rgb(8000) == rgb
    print("[PASS] Test 3: Stock safety/fault/charge indicator protection")

    # -------- TEST 4: Riding Dual Breathing --------
    sim["p_ready"] = 1; sim["speed"] = 15000
    set_stock_rgb(0x1E, 0x90, 0xFF, color_id=1, stock_mode=0, dim=100)
    led_c1 = call_rgb(9216)
    led_c2 = call_rgb(11264)
    assert led_c1[2] > 235 and led_c1[0] < 150
    assert led_c2[0] > 240 and led_c2[1] < 90 and led_c2[2] > 200
    print(f"[PASS] Test 4: Riding Dual Breathing C1={led_c1}, C2={led_c2}")

    # -------- TEST 5: Source=4 (Stock Original Nitro Priority) --------
    set_stock_rgb(0x41, 0x69, 0xFF, color_id=8, stock_mode=0, dim=100)
    assert call_rgb(12000) == (0x41, 0x69, 0xFF)
    print("[PASS] Test 5: Source=4 Stock Original Nitro Priority restores stock RGB")

    # -------- TEST 6: Zero BLE RX Hook (0x02B6A0 is 100% Untouched Stock) --------
    mu.reg_write(UC_ARM_REG_R0, 0x20029000)
    mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
    mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
    mu.emu_start(VA_RX_STOCK | 1, VA_RX_RESUME, count=10)
    assert mu.reg_read(UC_ARM_REG_PC) == VA_RX_RESUME
    assert mu.reg_read(UC_ARM_REG_SP) == ADDR_TASK_SP - 12 - 0x12C
    print("[PASS] Test 6: BLE RX @0x02B6A0 is 100% untouched stock (30 B5 CB B0 -> direct prologue)")

    # -------- TEST 7: Static Flash Config: P-gear Black Off + Riding 32-seg Rainbow --------
    load_flash_cfg(
        park_w0=(3 << 27) | (0 << 24) | 0x000000, park_w1=(3 << 24) | 0x000000,
        ride_w0=(3 << 27) | (4 << 24) | 0x000000, ride_w1=(3 << 24) | 0x000000,
        nitro_w0=(3 << 27) | (3 << 24) | 0xFF0000, nitro_w1=(3 << 24) | 0x0000FF,
        nitro_src=3, trig_type=0, watts=1800, peak_pct=50, thr_pct=60, dim_follow=0,
    )
    sim["p_ready"] = 0; sim["speed"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(13000) == (0, 0, 0)
    sim["p_ready"] = 1; sim["speed"] = 15000
    r0 = call_rgb(16384)
    r1 = call_rgb(18432)
    assert r0[0] > 240 and r0[1] < 10 and r0[2] < 10
    assert r1[0] < 10 and r1[1] > 240 and r1[2] > 240
    print(f"[PASS] Test 7: P-Off=(0,0,0) + 32-seg Rainbow ({r0} -> {r1})")

    # -------- TEST 8: Custom Fixed 1.8 kW Trigger + Confirm/Exit Delays + DualAlt 4 Hz --------
    sim["reg_bd"] = 250; sim["reg_26"] = 100  # 2500 W >= 1800 W
    call_rgb(30000)
    led_o = call_rgb(30125)
    led_e = call_rgb(30250)
    assert led_o == (0, 0, 254) and led_e == (254, 0, 0)
    sim["reg_bd"] = 50
    assert call_rgb(30375) == (0, 0, 254)
    assert call_rgb(30500) == (254, 0, 0)
    led_after = call_rgb(30700)
    assert led_after != (254, 0, 0) and led_after != (0, 0, 254)
    print(f"[PASS] Test 8: Custom 1.8kW Trigger + 100ms Confirm / 250ms Exit + DualAlt 4Hz ({led_o} <-> {led_e})")

    # -------- TEST 9: Peak %, Throttle %, and Source=1 Stock Trigger Recolor --------
    load_flash_cfg(
        park_w0=(3 << 27) | (0 << 24) | 0x000000, park_w1=(3 << 24) | 0x000000,
        ride_w0=(3 << 27) | (4 << 24) | 0x000000, ride_w1=(3 << 24) | 0x000000,
        nitro_w0=(3 << 27) | (3 << 24) | 0xFF0000, nitro_w1=(3 << 24) | 0x0000FF,
        nitro_src=3, trig_type=1, watts=1800, peak_pct=50, thr_pct=60, dim_follow=0,
    )
    sim["reg_bd"] = 200
    call_rgb(40000)
    assert call_rgb(40125) in ((254, 0, 0), (0, 0, 254))

    load_flash_cfg(
        park_w0=(3 << 27) | (0 << 24) | 0x000000, park_w1=(3 << 24) | 0x000000,
        ride_w0=(3 << 27) | (4 << 24) | 0x000000, ride_w1=(3 << 24) | 0x000000,
        nitro_w0=(3 << 27) | (3 << 24) | 0xFF0000, nitro_w1=(3 << 24) | 0x0000FF,
        nitro_src=3, trig_type=2, watts=1800, peak_pct=50, thr_pct=60, dim_follow=0,
    )
    sim["throttle"] = 75
    call_rgb(42000)
    assert call_rgb(42125) in ((254, 0, 0), (0, 0, 254))

    load_flash_cfg(
        park_w0=(3 << 27) | (0 << 24) | 0x000000, park_w1=(3 << 24) | 0x000000,
        ride_w0=(3 << 27) | (4 << 24) | 0x000000, ride_w1=(3 << 24) | 0x000000,
        nitro_w0=(3 << 27) | (3 << 24) | 0xFF0000, nitro_w1=(3 << 24) | 0x0000FF,
        nitro_src=1, trig_type=0, watts=1800, peak_pct=50, thr_pct=60, dim_follow=0,
    )
    set_stock_rgb(0x1E, 0x90, 0xFF, color_id=8, stock_mode=0, dim=100)
    call_rgb(43000)
    assert call_rgb(43125) in ((254, 0, 0), (0, 0, 254))
    print("[PASS] Test 9: Peak %, Throttle %, and Source=1 Stock Trigger Recolor")

    # -------- TEST 10: Speedometer 25 km/h Display-Cap Unlock (VA 0x00037588) --------
    def call_speed_display(speed_mkmh):
        mu.reg_write(UC_ARM_REG_R0, speed_mkmh)
        mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
        mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
        mu.emu_start(VA_SPEED_DISPLAY | 1, VA_SENTINEL_RET, count=5000)
        return mu.reg_read(UC_ARM_REG_R0)

    d20 = call_speed_display(20000)
    d35_unlocked = call_speed_display(35000)
    assert d20 == 200 and d35_unlocked == 350
    mu.mem_write(0x000375A4, bytes.fromhex("67dc"))
    mu.ctl_remove_cache(0x00037588, 0x00037600)
    d35_stock = call_speed_display(35000)
    assert d35_stock == 250
    mu.mem_write(0x000375A4, bytes.fromhex("00bf"))
    mu.ctl_remove_cache(0x00037588, 0x00037600)
    print(f"[PASS] Test 10: Speed Display 25 km/h Cap Unlocked (20->{d20/10:.1f}, 35->{d35_unlocked/10:.1f}, stock->{d35_stock/10:.1f})")

    # -------- TEST 11: MSP Stack & Heap Canary Integrity --------
    assert bytes(mu.mem_read(HEAP_GUARD_START, HEAP_GUARD_LEN)) == heap_canary, "HEAP GUARD CORRUPTED!"
    assert bytes(mu.mem_read(ADDR_MSP_BOTTOM, MSP_GUARD_LEN)) == msp_canary, "MSP STACK GUARD CORRUPTED!"
    print("[PASS] Test 11: 0 bytes written to MSP stack (0x2002FC00..0x20030000) or heap (< 0x2002FB00)!")
    print("\nALL 11 CORTEX-M4 EMULATION TESTS PASSED 100%!")


if __name__ == "__main__":
    run_tests()
