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
    ("F2Z_DIS_v865_lighting_v1.bin",           414800, "5BA857F5300DDB6E9061C4D40A9B679E2B82B76E992ECBA87B0FAF92FCD483F8"),
    ("F2Z_110MAX_DIS_2401_lighting_v1.bin",    425288, "AEABA6DC821AE63D18E9275F743203176E85C5589ADB016908F06311D7CA3A38"),
    ("CZ90_DIS_v1323_lighting_v1.bin",         439992, "4263785F4973D98C127E90F8EA9A18008DCC315A2AF750256F10ABC12767E043"),
    ("MZMIX25_DIS_lighting_v1.bin",            414736, "DDBCAB22654F8DC748D8BED704A5C7FD67C7AAD253323D228F79F7FAC5E4BE54"),
    ("MMAX2_110P_DIS_lighting_v1.bin",         433304, "493AF8E2BF3715B68B624FE52CA05486E7C2CF2E37ABA849B46B804198A443B9"),
    ("MMAX110_MK2_DIS_lighting_v1.bin",        436656, "BFA0826425FD0C45069FEC767551BA074664223B469D3C6B7DA1C3E866A43E83"),
    ("MZ3_30_DIS_lighting_v1.bin",             420104, "D1B9EB350683917D1E9270617312BBB31B52EDD29D6159D122B9B44E8B6E56CF"),
    ("FZ330_DIS_61358_lighting_v1.bin",        406720, "505FF77D20BA815E3A77E21DED50D5EFBB2E542D6FE915247055269729F71B7A"),
    ("FZ3_110_DIS_v14_1_11_lighting_v1.bin",   414768, "DD1A3EDA4B4641D8EF3B0B441702C5AEA539522DB66DAAF2059237FA8A567D29"),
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
