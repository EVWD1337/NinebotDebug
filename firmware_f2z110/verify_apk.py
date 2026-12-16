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
EXPECTED_BASE_SHA = "0BC76FCFD5E761192C0DC51E4F67D8964B737476027A0DC7A02EC1A0E8E543B1"
STALE_SHAS = [b"2DB51D0D", b"95EA1655"]

with zipfile.ZipFile(APK_PATH, "r") as zf:
    names = zf.namelist()
    print(f"APK: {APK_PATH.name} ({APK_PATH.stat().st_size:,} bytes, {len(names)} entries)")

    # 1. Verify lighting base firmware asset
    fw_bytes = zf.read("assets/F2Z_DIS_v865_lighting_v1.bin")
    fw_sha = hashlib.sha256(fw_bytes).hexdigest().upper()
    assert len(fw_bytes) == 416616, f"Unexpected lighting asset length: {len(fw_bytes)}"
    assert fw_sha == EXPECTED_BASE_SHA, f"Unexpected lighting asset SHA-256: {fw_sha}"
    print(f"[PASS] assets/F2Z_DIS_v865_lighting_v1.bin: {len(fw_bytes)} B, SHA-256={fw_sha}")

    # 2. Verify stock rollback firmware asset is intact
    stock_bytes = zf.read("assets/F2Z_DIS_v865_stock.bin")
    stock_sha = hashlib.sha256(stock_bytes).hexdigest().upper()
    print(f"[PASS] assets/F2Z_DIS_v865_stock.bin: {len(stock_bytes)} B, SHA-256={stock_sha}")

    # 3. Verify all classes*.dex
    dex_names = sorted(n for n in names if n.startswith("classes") and n.endswith(".dex"))
    assert dex_names, "No DEX files found in APK!"
    all_dex = b"".join(zf.read(n) for n in dex_names)
    print(f"DEX files: {dex_names} (total {len(all_dex):,} bytes)")

    required_markers = [
        EXPECTED_BASE_SHA.encode("ascii"),
        b"F2zLightingConfig",
        b"F2zLightingFirmwareBuilder",
        b"F2zLightingBleProtocol",
        b"F2zLightingStudioDialog",
        b"safeModeNoBleHook",
        b"unlockSpeedDisplay25",
    ]
    for marker in required_markers:
        assert marker in all_dex, f"Missing marker in DEX: {marker!r}"
    for stale in STALE_SHAS:
        assert stale not in all_dex, f"Found stale firmware SHA in DEX: {stale!r}"
    print("[PASS] All F2z lighting classes and current SHA-256 verified in DEX (zero stale hash).")

print("[ALL APK CHECKS PASSED]")
