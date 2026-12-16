import pathlib, struct, sys
from unicorn import Uc, UC_ARCH_ARM, UC_MODE_THUMB, UC_HOOK_CODE
from unicorn.arm_const import (
    UC_ARM_REG_R0, UC_ARM_REG_R1, UC_ARM_REG_R2, UC_ARM_REG_R3,
    UC_ARM_REG_R4, UC_ARM_REG_R5, UC_ARM_REG_R6, UC_ARM_REG_R7,
    UC_ARM_REG_R8, UC_ARM_REG_R9, UC_ARM_REG_R10, UC_ARM_REG_R11,
    UC_ARM_REG_R12, UC_ARM_REG_SP, UC_ARM_REG_LR, UC_ARM_REG_PC,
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
VA_RX_HOOK        = FLASH_BASE + 0x02B6A0
VA_RX_RESUME      = FLASH_BASE + 0x02B6A4
VA_GET_TICK       = FLASH_BASE + 0x041204
VA_GET_DATA       = FLASH_BASE + 0x015A08
VA_GET_STATE      = FLASH_BASE + 0x029E18
VA_REG_READ       = FLASH_BASE + 0x02D364
VA_TX_SEND        = FLASH_BASE + 0x030A8C
VA_SPEED_DISPLAY  = 0x00037588
VA_UNIT_READ_FN   = 0x0003D9C8
VA_SENTINEL_RET   = 0x0007F000

ADDR_RGB_CTX         = 0x2000F5A0
ADDR_RGB_LED         = 0x2000F5AD
ADDR_STOCK_RGB_STATE = 0x200106A0
ADDR_HEADLIGHT_DIM   = 0x20000ACC
ADDR_RT_STATE        = 0x2002FB00
ADDR_MSP_BOTTOM      = 0x2002FC00
ADDR_TASK_SP         = 0x20028000  # Simulated RTOS thread stack (PSP)
ADDR_PKT_BUF         = 0x20029000
ADDR_DATA_BUF        = 0x20029100

def run_tests():
    dec = tea_decrypt(ENC_FW.read_bytes())
    plen = struct.unpack_from("<I", dec, 0x0C)[0]
    payload = dec[0x400:0x400 + plen]

    # Static check: _sbrk shrunk cleanly to 0x2002FB00
    sbrk_lim = struct.unpack_from("<I", payload, 0x0426EC)[0]
    assert sbrk_lim == 0x2002FB00, f"_sbrk limit {sbrk_lim:#x} != 0x2002FB00"

    mu = Uc(UC_ARCH_ARM, UC_MODE_THUMB)
    mu.mem_map(0x00010000, 0x00080000)
    mu.mem_map(SRAM_BASE, SRAM_SIZE)
    mu.mem_write(FLASH_BASE, payload)

    # Write guard canaries: heap top below 0x2002FB00 & entire MSP stack 0x2002FC00..0x20030000
    HEAP_GUARD_START = 0x2002FA00
    HEAP_GUARD_LEN   = 0x100
    MSP_GUARD_LEN    = 0x400
    heap_canary = b"\xBE\xBA\xFE\xCA" * (HEAP_GUARD_LEN // 4)
    msp_canary  = b"\xEF\xBE\xAD\xDE" * (MSP_GUARD_LEN // 4)
    mu.mem_write(HEAP_GUARD_START, heap_canary)
    mu.mem_write(ADDR_MSP_BOTTOM, msp_canary)

    # Simulated hardware / vehicle state
    sim = {
        "tick": 0,
        "speed": 0,
        "p_ready": 0,
        "throttle": 0,
        "reg_bd": 0,
        "reg_26": 100,
        "tx_frames": [],
        "hit_rgb_resume": False,
        "hit_rx_resume": False,
        "rx_resume_sp": 0,
        "rx_resume_r0": 0,
        "rgb_resume_r3": 0,
        "rgb_resume_sp": 0,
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
                # Real F2z 110 0x2D364 tail-calls memcpy -> returns out_ptr != 0!
                uc.reg_write(UC_ARM_REG_R0, out_ptr)
            elif reg == 0x26:
                uc.mem_write(out_ptr, struct.pack("<h", sim["reg_26"]))
                uc.reg_write(UC_ARM_REG_R0, out_ptr)
            else:
                uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == VA_TX_SEND:
            pkt_ptr = uc.reg_read(UC_ARM_REG_R0)
            raw_hdr = bytes(uc.mem_read(pkt_ptr, 16))
            proto, chn, plen_tx, src, dst, cmd, resv, idx, pad, dptr = struct.unpack("<BBHBBBBHHI", raw_hdr)
            data = bytes(uc.mem_read(dptr, plen_tx)) if plen_tx > 0 else b""
            sim["tx_frames"].append((proto, chn, plen_tx, src, dst, cmd, idx, data))
            uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
        elif address == VA_RGB_RESUME:
            sim["hit_rgb_resume"] = True
            sim["rgb_resume_r3"] = uc.reg_read(UC_ARM_REG_R3)
            sim["rgb_resume_sp"] = uc.reg_read(UC_ARM_REG_SP)
            uc.emu_stop()
        elif address == VA_RX_RESUME:
            sim["hit_rx_resume"] = True
            sim["rx_resume_r0"] = uc.reg_read(UC_ARM_REG_R0)
            sim["rx_resume_sp"] = uc.reg_read(UC_ARM_REG_SP)
            uc.emu_stop()
        elif address == VA_UNIT_READ_FN:
            # Leave [sp+5] == 0 (km/h display unit)
            uc.reg_write(UC_ARM_REG_R0, 0)
            uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))

    mu.hook_add(UC_HOOK_CODE, hook_code)

    def set_stock_rgb(r, g, b, color_id=1, stock_mode=0, dim=100):
        mu.mem_write(ADDR_RGB_LED, bytes([r, g, b]))
        mu.mem_write(ADDR_STOCK_RGB_STATE, struct.pack("<IBBB", color_id, 0, 0, stock_mode))
        mu.mem_write(ADDR_HEADLIGHT_DIM, bytes([dim]))

    def get_led():
        return tuple(mu.mem_read(ADDR_RGB_LED, 3))

    def call_rgb(tick):
        sim["tick"] = tick
        sim["hit_rgb_resume"] = False
        mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
        mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
        mu.reg_write(UC_ARM_REG_R4, 0x11223344)
        mu.reg_write(UC_ARM_REG_R5, 0x55667788)
        mu.emu_start(VA_RGB_HOOK | 1, VA_SENTINEL_RET, count=20000)
        assert sim["hit_rgb_resume"], "Hook 1 did not reach VA_RGB_RESUME!"
        assert sim["rgb_resume_r3"] == ADDR_RGB_CTX, f"r3={sim['rgb_resume_r3']:#x} != {ADDR_RGB_CTX:#x}"
        assert sim["rgb_resume_sp"] == ADDR_TASK_SP - 4, f"SP={sim['rgb_resume_sp']:#x} (expected -4 for pushed r4)"
        pushed_r4 = struct.unpack("<I", mu.mem_read(ADDR_TASK_SP - 4, 4))[0]
        assert pushed_r4 == 0x11223344, f"Displaced PUSH r4 corrupted: {pushed_r4:#x}"
        assert mu.reg_read(UC_ARM_REG_R5) == 0x55667788, "Callee-saved r5 corrupted!"
        return get_led()

    def call_rx(pkt_tuple):
        sim["tx_frames"].clear()
        sim["hit_rx_resume"] = False
        mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
        mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
        mu.reg_write(UC_ARM_REG_R4, 0xAABBCCDD)
        mu.reg_write(UC_ARM_REG_R5, 0xEEFF0011)
        if pkt_tuple is None:
            mu.reg_write(UC_ARM_REG_R0, 0)
        else:
            proto, chn, src, dst, cmd, idx, data = pkt_tuple
            mu.mem_write(ADDR_DATA_BUF, data)
            hdr = struct.pack("<BBHBBBBHHI", proto, chn, len(data), src, dst, cmd, 0, idx, 0, ADDR_DATA_BUF if data else 0)
            mu.mem_write(ADDR_PKT_BUF, hdr)
            mu.reg_write(UC_ARM_REG_R0, ADDR_PKT_BUF)
        mu.emu_start(VA_RX_HOOK | 1, VA_SENTINEL_RET, count=20000)
        if sim["hit_rx_resume"]:
            # Stock handler expects PUSH {r4,r5,lr} (12B) + SUB sp,#0x12C (300B) = -0x138
            assert sim["rx_resume_sp"] == ADDR_TASK_SP - 0x138, f"RX SP={sim['rx_resume_sp']:#x}"
            return ("PASSTHROUGH", None)
        else:
            assert mu.reg_read(UC_ARM_REG_SP) == ADDR_TASK_SP, "Consumed RX SP leaked!"
            assert mu.reg_read(UC_ARM_REG_R4) == 0xAABBCCDD
            assert mu.reg_read(UC_ARM_REG_R5) == 0xEEFF0011
            return ("CONSUMED", list(sim["tx_frames"]))

    # -------- TEST 1: Boot delay passthrough (< 5000 ms) --------
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(1000) == (0xFF, 0xA5, 0x00), "Boot delay must keep stock RGB!"
    print("[PASS] Test 1: Boot delay passthrough (< 5000ms)")

    # -------- TEST 2: P-gear default Breathing (#FF69B4) + Headlight 50% dim --------
    sim["p_ready"] = 0; sim["speed"] = 0
    # shift=3 -> period = 256*8 = 2048 ms; tick=6136 -> p=255 -> trough (0,0,0); tick=7160 -> p=127 -> peak tri=254
    assert call_rgb(6136) == (0, 0, 0), "Expected breathing trough at p=255"
    led_bright = call_rgb(7160)
    assert led_bright[0] > 240 and 95 <= led_bright[1] <= 110 and 170 <= led_bright[2] <= 185, f"Unexpected P-breath peak: {led_bright}"
    # Headlight ON (dim=50) -> halves brightness!
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=50)
    led_dim = call_rgb(7160)
    assert abs(led_dim[0] - led_bright[0] // 2) <= 2, f"Headlight 50% dim failed: {led_dim} vs {led_bright}"
    print(f"[PASS] Test 2: P-gear breathing trough=(0,0,0), peak={led_bright}, headlight-50%-dim={led_dim}")

    # -------- TEST 3: Safety / warning color protection (red fault=2, green charge=6) --------
    set_stock_rgb(0xFF, 0x00, 0x00, color_id=2, stock_mode=0, dim=100)
    assert call_rgb(7000) == (0xFF, 0x00, 0x00), "Fault red color MUST NOT be overwritten!"
    set_stock_rgb(0x00, 0xFF, 0x00, color_id=6, stock_mode=0, dim=100)
    assert call_rgb(7100) == (0x00, 0xFF, 0x00), "Charge green color MUST NOT be overwritten!"
    print("[PASS] Test 3: Stock safety/fault/charge indicator protection")

    # -------- TEST 4: Normal Riding Dual Breathing (#87CEFA -> #FF4FD8) --------
    sim["p_ready"] = 1; sim["speed"] = 15000  # 15.0 km/h
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    # p9 = (tick >> 3) & 0x1FF: 127 => tick=9208 (c1=#87CEFA peak), 256+127=383 => tick=11256 (c2=#FF4FD8 peak)
    c1_led = call_rgb(9208)
    c2_led = call_rgb(11256)
    assert c1_led[2] > c1_led[0] and c1_led[2] > 230, f"Dual breath C1 (#87CEFA) wrong: {c1_led}"
    assert c2_led[0] > 230 and c2_led[2] > 200 and c2_led[1] < 90, f"Dual breath C2 (#FF4FD8) wrong: {c2_led}"
    print(f"[PASS] Test 4: Riding Dual Breathing C1={c1_led}, C2={c2_led}")

    # -------- TEST 5: Stock Original Nitro Priority (source=4, color_id=7) --------
    set_stock_rgb(0x41, 0x69, 0xFF, color_id=7, stock_mode=0, dim=100)
    assert call_rgb(12000) == (0x41, 0x69, 0xFF), "Source=4 must restore stock nitro RGB!"
    print("[PASS] Test 5: Source=4 Stock Original Nitro Priority restores stock RGB")

    # -------- TEST 6: Hook 2 RX - NULL r0 & normal packet passthrough (NO WFI bug!) --------
    status, _ = call_rx(None)
    assert status == "PASSTHROUGH" and sim["rx_resume_r0"] == 0, "NULL r0 must pass through cleanly to 0x02B6A4!"
    status, _ = call_rx((0x66, 0x02, 0x3E, 0x01, 0x01, 0x1A, b"\x02"))
    assert status == "PASSTHROUGH" and sim["rx_resume_r0"] == ADDR_PKT_BUF, "Normal cmd=0x01 must pass through!"
    print("[PASS] Test 6: Hook 2 RX NULL & normal packet passthrough (Bug #1 eliminated)")

    # -------- TEST 7: BLE F1 Read & Write (Rainbow + Riding Stock Mode 0 + P Solid #000000 Off) --------
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF1, b""))
    assert status == "CONSUMED" and len(txs) == 1
    proto, chn, txlen, src, dst, cmd, idx, data = txs[0]
    assert (proto, chn, txlen, src, dst, cmd, idx) == (0x66, 0x02, 16, 0x01, 0x3E, 0x71, 0xF1), f"Bad F1 TX hdr: {txs[0][:7]}"
    assert data[0] == 4 and data[15] == 0xA5
    # Write F1: Park = Solid #000000 (off), Ride = Rainbow (mode 4)
    f1_set = bytes([4, (3 << 3) | 0, 0, 0, 0, 0, 0, 0, (3 << 3) | 4, 0, 0, 0, 0, 0, 0, 0xA5])
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF1, f1_set))
    assert status == "CONSUMED" and txs[0][7] == f1_set
    # Verify Park = Off
    sim["p_ready"] = 0; sim["speed"] = 0
    set_stock_rgb(0xFF, 0xA5, 0x00, color_id=1, stock_mode=0, dim=100)
    assert call_rgb(13000) == (0, 0, 0), "P-gear black #000000 must turn off LED!"
    # Verify Ride = Rainbow changes color over time
    sim["p_ready"] = 1; sim["speed"] = 15000
    r0 = call_rgb(16384)   # phase=4096 -> idx=0 -> #FF0000
    r1 = call_rgb(18432)   # +2048ms -> idx=16 -> #00FFFF
    assert r0[0] > 240 and r0[1] < 10 and r0[2] < 10, f"Rainbow idx 0 wrong: {r0}"
    assert r1[0] < 10 and r1[1] > 240 and r1[2] > 240, f"Rainbow idx 16 wrong: {r1}"
    print(f"[PASS] Test 7: BLE F1 Read/Write + P-Off + 32-seg Rainbow ({r0} -> {r1})")

    # -------- TEST 8: BLE F4 Power Diagnostic (Bug #3 fixed: reg_read memcpy return!) --------
    sim["reg_bd"] = 250; sim["reg_26"] = 100  # 250 * 1000 / 100 = 2500 W
    sim["tick"] = 20000
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF4, b""))
    assert status == "CONSUMED" and len(txs) == 1
    proto, chn, txlen, src, dst, cmd, idx, data = txs[0]
    assert (proto, chn, txlen, src, dst, cmd, idx) == (0x66, 0x02, 13, 0x01, 0x3E, 0x71, 0xF4)
    ver, flags, norm, raw, div, tk, mk = struct.unpack("<BBhhhIB", data)
    assert ver == 1 and flags == 7 and norm == 2500 and raw == 250 and div == 100 and mk == 0xA5, f"F4 bad: {(ver,flags,norm,raw,div,tk,mk)}"
    print(f"[PASS] Test 8: BLE F4 Power Diagnostic (flags=7, watts={norm}W, raw={raw}, div={div}) (Bug #3 & #4 eliminated)")

    # -------- TEST 9: BLE F8 Custom Fixed kW Trigger + Confirm/Exit Delays + Dual Alternating 4 Hz --------
    # Set F8: nitro_source=3 (CustomOnly), trig_type=0 (Fixed kW), watts=1800, thr=60, dim_follow=0, shifts=3,3,3
    f8_set = struct.pack("<BBBHHBBBBBB", 1, 3, 0, 1800, 60, 0, 3, 3, 3, 0xA5, 0)[:11]
    f8_set = struct.pack("<BBBHBBBBBB", 1, 3, 0, 1800, 60, 0, 3, 3, 3, 0xA5)
    assert len(f8_set) == 11
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF8, f8_set))
    assert status == "CONSUMED" and txs[0][2] == 22 and txs[0][7][0] == 1 and txs[0][7][21] == 0xA5
    # Also set Nitro mode via F5: enabled=1, peak=50%, mode=3 (DualAlt) @ 4 Hz, C1=#FF0000, C2=#0000FF
    f5_set = bytes([3, 1, 50, (3 << 3) | 3, 0xFF, 0x00, 0x00, 0x00, 0x00, 0xFF, 0xA5])
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF5, f5_set))
    assert status == "CONSUMED" and txs[0][2] == 21 and txs[0][7][0] == 3 and txs[0][7][20] == 0xA5

    # Now drive power=2500 W (>= 1800 W): confirm_delay=100ms
    sim["reg_bd"] = 250; sim["reg_26"] = 100
    call_rgb(30000)                  # starts confirm timer
    led_c1 = call_rgb(30125)         # +125ms >= 100ms -> Nitro ACTIVE! 30125/125 = 241 (odd -> C2 #0000FF)
    led_c2 = call_rgb(30250)         # 30250/125 = 242 (even -> C1 #FF0000)
    assert led_c1 == (0, 0, 254), f"DualAlt odd half wrong: {led_c1}"
    assert led_c2 == (254, 0, 0), f"DualAlt even half wrong: {led_c2}"
    # Drop power below threshold -> stays active during 250ms exit delay, exits after 250ms!
    sim["reg_bd"] = 50
    assert call_rgb(30375) == (0, 0, 254)   # starts exit timer (still nitro!)
    assert call_rgb(30500) == (254, 0, 0)   # +125ms < 250ms (still nitro!)
    led_after = call_rgb(30700)             # +325ms >= 250ms -> exited nitro back to Riding Rainbow!
    assert led_after != (254, 0, 0) and led_after != (0, 0, 254)
    print(f"[PASS] Test 9: Custom 1.8kW Trigger + 100ms Confirm / 250ms Exit + DualAlt 4Hz ({led_c1} <-> {led_c2})")

    # -------- TEST 10: Peak %, Throttle %, Source=1 Stock Recolor, Source=0 Off, F1 Reset --------
    # Switch to Peak % trigger (trig_type=1, source=3, watts=1800, thr=60, dim=0)
    f8_peak = struct.pack("<BBBHBBBBBB", 1, 3, 1, 1800, 60, 0, 3, 3, 3, 0xA5)
    call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF8, f8_peak))
    # Clear peak via F5 (8 zero bytes, native PowerPeakProtocol.clearPeakRequest!)
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF5, bytes(8)))
    assert status == "CONSUMED"
    f5_clr = txs[0][7]
    assert f5_clr[10] == 0 and struct.unpack_from("<hhBI", f5_clr, 11) == (0, 0, 0, 0), f"clearPeak bad: {f5_clr.hex()}"
    # Learn peak=200 -> 200*100 > 200*50 -> triggers after 100ms!
    sim["reg_bd"] = 200
    call_rgb(40000)
    assert call_rgb(40125) in ((254, 0, 0), (0, 0, 254)), "Peak % trigger failed!"
    # Switch to Throttle % trigger (trig_type=2, source=3, thr=60)
    f8_thr = struct.pack("<BBBHBBBBBB", 1, 3, 2, 1800, 60, 0, 3, 3, 3, 0xA5)
    call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF8, f8_thr))
    sim["throttle"] = 30
    call_rgb(41000); call_rgb(41400)  # exit nitro
    sim["throttle"] = 75
    call_rgb(42000)
    assert call_rgb(42125) in ((254, 0, 0), (0, 0, 254)), "Throttle % trigger failed!"
    # Source=1 (Stock Trigger Recolor) with stock color 8
    f8_s1 = struct.pack("<BBBHBBBBBB", 1, 1, 0, 1800, 60, 0, 3, 3, 3, 0xA5)
    call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF8, f8_s1))
    set_stock_rgb(0x1E, 0x90, 0xFF, color_id=8, stock_mode=0, dim=100)
    call_rgb(43000)
    assert call_rgb(43125) in ((254, 0, 0), (0, 0, 254)), "Source=1 stock recolor failed!"
    # F1 Reset (16 zero bytes) restores Flash defaults!
    status, txs = call_rx((0x66, 0x02, 0x3E, 0x01, 0x70, 0xF1, bytes(16)))
    assert status == "CONSUMED" and txs[0][7][1] == ((3 << 3) | 2) and txs[0][7][8] == ((3 << 3) | 5)
    print("[PASS] Test 10: Peak %, Throttle %, Source=1 Stock Recolor, F1 Reset-to-Defaults")

    # -------- TEST 11: Speedometer 25 km/h Display-Cap Unlock (VA 0x00037588 / patch 0x000375A4) --------
    def call_speed_display(speed_mkmh):
        mu.reg_write(UC_ARM_REG_R0, speed_mkmh)
        mu.reg_write(UC_ARM_REG_SP, ADDR_TASK_SP)
        mu.reg_write(UC_ARM_REG_LR, VA_SENTINEL_RET | 1)
        mu.emu_start(VA_SPEED_DISPLAY | 1, VA_SENTINEL_RET, count=5000)
        return mu.reg_read(UC_ARM_REG_R0)

    d20 = call_speed_display(20000)
    d35_unlocked = call_speed_display(35000)
    assert d20 == 200, f"20 km/h display wrong: {d20}"
    assert d35_unlocked == 350, f"35 km/h unlocked display wrong (should be 350, not clamped 250): {d35_unlocked}"
    # Temporarily restore stock 67 DC (bgt #0x37676) to prove stock clamping at 250 (25.0 km/h)
    mu.mem_write(0x000375A4, bytes.fromhex("67dc"))
    mu.ctl_remove_cache(0x00037588, 0x00037600)
    d35_stock = call_speed_display(35000)
    assert d35_stock == 250, f"Stock 35 km/h clamp check wrong: {d35_stock}"
    mu.mem_write(0x000375A4, bytes.fromhex("00bf"))
    mu.ctl_remove_cache(0x00037588, 0x00037600)
    print(f"[PASS] Test 11: Speed Display 25 km/h Cap Unlocked (20km/h->{d20/10:.1f}, 35km/h->{d35_unlocked/10:.1f}, stock->{d35_stock/10:.1f})")

    # -------- TEST 12: MSP Stack & Heap Canary Integrity Check (Bug #2 eliminated!) --------
    assert bytes(mu.mem_read(HEAP_GUARD_START, HEAP_GUARD_LEN)) == heap_canary, "HEAP GUARD CORRUPTED!"
    assert bytes(mu.mem_read(ADDR_MSP_BOTTOM, MSP_GUARD_LEN)) == msp_canary, "MSP STACK GUARD CORRUPTED!"
    print("[PASS] Test 12: 0 bytes written to MSP stack (0x2002FC00..0x20030000) or heap (< 0x2002FB00)!")
    print("\nALL 12 CORTEX-M4 EMULATION TESTS PASSED 100%!")

if __name__ == "__main__":
    run_tests()
