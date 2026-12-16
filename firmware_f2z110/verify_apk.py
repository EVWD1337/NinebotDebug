import hashlib
import pathlib
import sys
import zipfile

PROJ = pathlib.Path(__file__).resolve().parent.parent
APK_PATH = (
    pathlib.Path(sys.argv[1])
    if len(sys.argv) > 1
    else (PROJ / "app" / "build" / "outputs" / "apk" / "debug" / "app-debug.apk")
)
EXPECTED_BASE_LEN = 414800
EXPECTED_BASE_SHA = "8FF36B1EDE04AE5A6BAAA5C00BB244B951ECAC09C3B8307A5B1B9EA3F1147E3F"
FORBIDDEN_MARKERS = [b"2DB51D0D", b"95EA1655", b"0BC76FCF", b"F2zLightingBleProtocol"]

with zipfile.ZipFile(APK_PATH, "r") as zf:
    names = zf.namelist()
    print(f"APK: {APK_PATH.name} ({APK_PATH.stat().st_size:,} bytes, {len(names)} entries)")

    fw_bytes = zf.read("assets/F2Z_DIS_v865_lighting_v1.bin")
    fw_sha = hashlib.sha256(fw_bytes).hexdigest().upper()
    assert len(fw_bytes) == EXPECTED_BASE_LEN, f"Unexpected lighting asset length: {len(fw_bytes)}"
    assert fw_sha == EXPECTED_BASE_SHA, f"Unexpected lighting asset SHA-256: {fw_sha}"
    print(f"[PASS] assets/F2Z_DIS_v865_lighting_v1.bin: {len(fw_bytes)} B, SHA-256={fw_sha}")

    stock_bytes = zf.read("assets/F2Z_DIS_v865_stock.bin")
    stock_sha = hashlib.sha256(stock_bytes).hexdigest().upper()
    print(f"[PASS] assets/F2Z_DIS_v865_stock.bin: {len(stock_bytes)} B, SHA-256={stock_sha}")

    dex_names = sorted(n for n in names if n.startswith("classes") and n.endswith(".dex"))
    assert dex_names, "No DEX files found in APK!"
    all_dex = b"".join(zf.read(n) for n in dex_names)
    print(f"DEX files: {dex_names} (total {len(all_dex):,} bytes)")

    required_markers = [
        EXPECTED_BASE_SHA.encode("ascii"),
        b"F2zLightingConfig",
        b"F2zLightingFirmwareBuilder",
        b"F2zLightingStudioDialog",
        b"unlockSpeedDisplay25",
        b"F2Z 110/90",
    ]
    for marker in required_markers:
        assert marker in all_dex, f"Missing marker in DEX: {marker!r}"
    for forbidden in FORBIDDEN_MARKERS:
        assert forbidden not in all_dex, f"Found stale/removed marker in DEX: {forbidden!r}"
    print("[PASS] All F2Z 110/90 lighting classes & SHA-256 verified in DEX (zero BLE-live-read/stale hash).")

print("[ALL APK CHECKS PASSED]")
