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

EXPECTED_ASSETS = [
    ("F2Z_DIS_v865_lighting_v1.bin",           414848, "396F8195F3BCBF3723FA069648F4A497FE880440C15DCD9D739EDEE550B6FFE4"),
    ("F2Z_110MAX_DIS_2401_lighting_v1.bin",    425328, "ED78845F880E31B9C12B8EA8335D4D109FA57537825DE490AD9C124FB31F0C26"),
    ("CZ90_DIS_v1323_lighting_v1.bin",         440032, "55A668F5BB812858D78D0C8B58255DCF0341425575482BA02B4861C830079CBB"),
    ("MZMIX25_DIS_lighting_v1.bin",            414752, "EECA0D90EAE19F2A18D18F50E8305BB080C6CEED1D317594E5F8CE8C41F84770"),
    ("MMAX2_110P_DIS_lighting_v1.bin",         433328, "501D1594B6AD3709AFC76BD0EA7172A86E3A7BB85137273956A961CCB8B3BBE5"),
    ("MMAX110_MK2_DIS_lighting_v1.bin",        436680, "03B9844FE6A8D43E2A43AD0FBA3DA31A7F3BFC908C65005CFDE3D8729BF83252"),
    ("MZ3_30_DIS_lighting_v1.bin",             420128, "B286C851E64484F656F8C2A57E0C5C6B167359004E2F432810CEC22EC3AB27C9"),
    ("FZ330_DIS_61358_lighting_v1.bin",        406752, "02F8CAB717BBDE1FFE1D2A305A16C5F53C07A92EDA7F5A85B761DDC3FD1F94CA"),
    ("FZ3_110_DIS_v14_1_11_lighting_v1.bin",   414792, "68AD6CFEAA8D64E3AF024D73EC378D49031EEB27364A6497F81087555A7B14F0"),
]

FORBIDDEN_MARKERS = [b"2DB51D0D", b"95EA1655", b"0BC76FCF", b"8FF36B1E", b"F2zLightingBleProtocol"]

with zipfile.ZipFile(APK_PATH, "r") as zf:
    names = zf.namelist()
    print(f"APK: {APK_PATH.name} ({APK_PATH.stat().st_size:,} bytes, {len(names)} entries)")

    dex_names = sorted(n for n in names if n.startswith("classes") and n.endswith(".dex"))
    assert dex_names, "No DEX files found in APK!"
    all_dex = b"".join(zf.read(n) for n in dex_names)
    print(f"DEX files: {dex_names} (total {len(all_dex):,} bytes)")

    for fname, exp_len, exp_sha in EXPECTED_ASSETS:
        data = zf.read(f"assets/{fname}")
        sha = hashlib.sha256(data).hexdigest().upper()
        assert len(data) == exp_len, f"{fname}: len {len(data)} != {exp_len}"
        assert sha == exp_sha, f"{fname}: sha {sha} != {exp_sha}"
        assert exp_sha.encode("ascii") in all_dex, f"Missing SHA for {fname} in DEX!"
        print(f"[PASS] assets/{fname:38s}: {len(data):6d} B, SHA-256={sha[:16]}... (matched in DEX)")

    for marker in [b"F2zLightingConfig", b"F2zLightingFirmwareBuilder", b"F2zLightingStudioDialog", b"F2Z 110/90"]:
        assert marker in all_dex, f"Missing marker in DEX: {marker!r}"
    for forbidden in FORBIDDEN_MARKERS:
        assert forbidden not in all_dex, f"Found stale/removed marker in DEX: {forbidden!r}"
    print("[PASS] All 9 lighting firmware assets + DEX classes verified (zero stale/BLE-hook markers).")

print("[ALL APK CHECKS PASSED]")
