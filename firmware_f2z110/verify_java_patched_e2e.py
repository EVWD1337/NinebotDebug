import pathlib, struct, zlib
from unicorn import Uc, UC_ARCH_ARM, UC_MODE_THUMB, UC_HOOK_CODE
from unicorn.arm_const import UC_ARM_REG_R0, UC_ARM_REG_R1, UC_ARM_REG_R3, UC_ARM_REG_SP, UC_ARM_REG_LR, UC_ARM_REG_PC
import sys
PROJ = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(PROJ / "firmware_f2z110"))
from build_f2z110_fw import tea_decrypt

fw_path = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else (PROJ / "firmware_f2z110" / "java_patched_test.bin")
enc = fw_path.read_bytes()
dec = tea_decrypt(enc)
plen = struct.unpack_from("<I", dec, 0x0C)[0]
hcrc = struct.unpack_from("<I", dec, 0x10)[0]
payload = dec[0x400:0x400 + plen]
assert (zlib.crc32(payload) & 0xFFFFFFFF) == hcrc, "Java-patched CRC32 mismatch!"

FLASH_BASE = 0x00010400
mu = Uc(UC_ARCH_ARM, UC_MODE_THUMB)
mu.mem_map(0x00010000, 0x00080000)
mu.mem_map(0x20000000, 0x00030000)
mu.mem_write(FLASH_BASE, payload)
msp_canary = b"\xEF\xBE\xAD\xDE" * 256
mu.mem_write(0x2002FC00, msp_canary)

sim = {"tick": 6000, "speed": 0, "p_ready": 0, "power_w": 2000}
def hc(uc, addr, sz, ud):
    if addr == FLASH_BASE + 0x041204:
        uc.reg_write(UC_ARM_REG_R0, sim["tick"]); uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
    elif addr == FLASH_BASE + 0x015A08:
        d = uc.reg_read(UC_ARM_REG_R0)
        if d == 3:      val = sim["speed"]
        elif d == 0x2A: val = sim["power_w"] & 0xFFFF
        elif d == 0x47: val = sim["p_ready"]
        elif d == 0x18: val = 1
        else:           val = 0
        uc.reg_write(UC_ARM_REG_R0, val)
        uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
    elif addr == FLASH_BASE + 0x019FDC:
        uc.emu_stop()
    elif addr == 0x0003D9C8:
        uc.reg_write(UC_ARM_REG_R0, 0)
        uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))
mu.hook_add(UC_HOOK_CODE, hc)

def step(tick):
    sim["tick"] = tick
    mu.reg_write(UC_ARM_REG_SP, 0x20028000)
    mu.reg_write(UC_ARM_REG_LR, 0x0007F001)
    mu.emu_start((FLASH_BASE + 0x019FD8) | 1, 0x0007F000, count=20000)
    return tuple(mu.mem_read(0x2000F5AD, 3))

# Stock orange, headlight 50% dim (Java config set followHeadlightDim=false -> should stay 100%!)
mu.mem_write(0x2000F5AD, bytes([0xFF, 0xA5, 0x00]))
mu.mem_write(0x200106A0, struct.pack("<IBBB", 1, 0, 0, 0))
mu.mem_write(0x20000ACC, bytes([50]))

# 1. P-gear -> Java configured Solid #000000 (off!)
led0 = step(6000)
assert led0 == (0, 0, 0), f"Java-patched P-gear black off failed: {led0}"
# 2. Riding at 4.0 km/h (< min_speed 5.5 km/h!) -> Nitro blocked even at 2000 W -> Rainbow!
sim["p_ready"] = 1; sim["speed"] = 4000; sim["power_w"] = 2000
led_rb = step(16384)
assert led_rb[0] > 240 and led_rb[1] < 10 and led_rb[2] < 10, f"Java-patched Riding Rainbow failed: {led_rb}"
# 3. Riding at 25.0 km/h with ONLY 500 W (< 1800 W) -> MUST NOT trigger nitro (stays Rainbow!)
sim["speed"] = 25000; sim["power_w"] = 500
step(18000)
led_500w = step(18432)
assert led_500w[1] > 240 and led_500w[2] > 240, f"Java-patched FALSE nitro trigger at 500W: {led_500w}"
# 4. Riding at 8.0 km/h (>= 5.5 km/h) + 2000 W (>= 1800 W), confirmDelay=200ms -> DualAlt 10Hz (#C400FA <-> #FF9500) at 100% (dim disabled!)
sim["speed"] = 8000; sim["power_w"] = 2000
step(20000)                  # start confirm timer
led_even = step(20200)       # +200ms -> 20200/50 = 404 (even -> #C400FA)
led_odd  = step(20250)       # +50ms  -> 20250/50 = 405 (odd  -> #FF9500)
assert led_even == (0xC3, 0x00, 0xF9), f"Java-patched Nitro C1 wrong: {led_even}"
assert led_odd  == (0xFE, 0x94, 0x00), f"Java-patched Nitro C2 wrong: {led_odd}"
# 5. Speed display function (0x00037588) at 38.5 km/h -> 385 (unlocked, not clamped to 250!)
mu.reg_write(UC_ARM_REG_R0, 38500)
mu.reg_write(UC_ARM_REG_SP, 0x20028000)
mu.reg_write(UC_ARM_REG_LR, 0x0007F001)
mu.emu_start(0x00037588 | 1, 0x0007F000, count=5000)
disp_spd = mu.reg_read(UC_ARM_REG_R0)
assert disp_spd == 385, f"Java-patched speed display unlock failed: {disp_spd}"

# 6. Safe-mode (zero BLE RX hook): verify 0x02BAA0 is 100% stock 30 B5 CB B0 and executes stock prologue directly!
assert dec[0x02BAA0:0x02BAA4] == bytes.fromhex("30b5cbb0"), f"Safe-mode RX bytes not stock: {dec[0x02BAA0:0x02BAA4].hex()}"
mu.reg_write(UC_ARM_REG_R0, 0x20029000)
mu.reg_write(UC_ARM_REG_SP, 0x20028000)
mu.reg_write(UC_ARM_REG_LR, 0x0007F001)
mu.emu_start((FLASH_BASE + 0x02B6A0) | 1, FLASH_BASE + 0x02B6A4, count=10)
assert mu.reg_read(UC_ARM_REG_PC) == (FLASH_BASE + 0x02B6A4), f"Safe-mode RX PC unexpected: {mu.reg_read(UC_ARM_REG_PC):#x}"
assert mu.reg_read(UC_ARM_REG_SP) == (0x20028000 - 12 - 0x12C), "Safe-mode RX stock prologue SP wrong!"

assert bytes(mu.mem_read(0x2002FC00, 1024)) == msp_canary, "MSP canary corrupted!"
print(f"[PASS] End-to-End Java-Patched (SafeMode) -> ARM Cortex-M4 Emulation: P-off=(0,0,0), 500W@25kmh=NoNitro, Rainbow={led_rb}, Nitro10Hz={led_even}<->{led_odd}, SpeedDisplay={disp_spd/10:.1f}km/h, RxHook=STOCK(0% touched)!")
