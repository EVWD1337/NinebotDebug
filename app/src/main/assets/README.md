# Recommended firmware assets

The repository includes the recommended firmware files used by the built-in
recommended-firmware buttons.

The application expects the following filenames. Add firmware only after
confirming that the model, board target and hash are correct.

```text
DIS_WMDLB25FKA0960_v601_blueEncrypt.bin
DIS_WMDLB25FKA0960_v601_speed.bin
DIS_v601_v4_Lighting_BLE_v14_Settings_TFT_R4_blueEncrypt.bin
MZ3_30_original.bin
MZ3_30_speed.bin
MZ3_30_speed_toggle.bin
MZ3_30_TFT_v607_stock.bin
MZ3_30_TFT_v607_egg.bin
FZ330_DIS_61358_stock.bin
FZ330_DIS_61358_speed_v4.bin
FZ3_110_DIS_v14_1_11_stock.bin
FZ3_110_DIS_v14_1_11_speed.bin
MMAX2_110P_stock.bin
MMAX2_110P_speed.bin
MMAX110_MK2_stock.bin
MZMIX25_stock.bin
MZMIX25_speed.bin
MZMAX2025_DIS_candidate.bin
TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin
TFT_Z019CYX25E8C8297_v341_practical_v19_4_blueEncrypt.bin
F2Z_110MAX_TFT_v342.bin
F2Z_DIS_v865_stock.bin
F2Z_DIS_v865_rescue.bin
F2Z_DIS_v865_25.bin
F2Z_110MAX_DIS_2401_stock.bin
F2Z_110MAX_DIS_2401_speed.bin
CZ90_DIS_v1323_stock.bin
CZ90_DIS_v1323_speed.bin
NZMIX_DIS_v314_displayv4.bin
NZMIX_DIS_v314_stock.bin
NZMIX_DIS_ThirdParty_PurpleStrobe.bin
F90M_DIS_v2_5_11_speed.bin
F90M_DIS_v2_5_11_stock.bin
VZMIX_DIS_v3_2_7_stock.bin
VZMIX_DIS_v3_2_7_speed.bin
MZ1_30_DIS_v2_0_4_stock.bin
MZ1_30_DIS_v2_0_4_speed_kw.bin
```

The SHA-256 constants used by the application are defined in
`VehicleHandshakeActivity.java`.

```text
896707ACFF852BA2C8902AD6C9B424690130E72B3B2F5094EA0F0B3939B99973
  DIS_WMDLB25FKA0960_v601_speed.bin

05CE8DF3D7E987291254E627DA1E5DCAC31F27FDBB03BB125CE5D23C099CD1AC
  MZ3_30_original.bin

120CAE28F60EA52FCF0F595800867916F84127822AEBFC741EB09438649A6D24
  MZ3_30_speed.bin

2525EE29E400560ED312F5C793B0E392B3385CFD13959441069F72BE44A22919
  MZ3_30_speed_toggle.bin

3B5A729D2F7977B278BD0588FA9F93934CD593255CCC00DF68FF369F127C4034
  MZ3_30_TFT_v607_stock.bin

7F2810F16761186F21523A213D3C5A3BDF3430C1408F0DD57FF5A4ADA0223D93
  MZ3_30_TFT_v607_egg.bin

412B037F2DDC043316CFB90625535BE7CCA685C630FF4B65D0D29F38C536D28C
  MMAX2_110P_stock.bin

0E463517E5E06D547525681E459807B21BC81496DD5C38D7D322E5E330A82641
  MMAX2_110P_speed.bin

10C06F9FB2FAFEEEFA9D6B5B5F2A23A571AFA5B0392D961DE9343C7299B835FE
  MZMIX25_stock.bin

C0023C8FBDDC0AD9CC258203511BECC8228633ADF437F8A322C0B1369BC519BC
  MZMIX25_speed.bin

1193810DC6E84FAB9EBCDBFF7BB91C771389C7F80CCAD8A0D03E89953274480B
  MZMAX2025_DIS_candidate.bin (412736 bytes)

`MZMAX2025` reuses `MZMIX25_stock.bin` as its DIS original because the
user-provided `DIS_v789-3.1.5_Z01NDML25HHA3487_10c06f9f.bin` is byte-for-byte
identical. Its TFT v607 payload reuses `MZ3_30_TFT_v607_stock.bin`: the
user-provided download has a 0x400-byte outer wrapper, and the remaining
4,019,008 bytes match the built-in asset exactly. The app sends the OTA payload
directly, so it must not use the wrapped download as-is.

`MZMAX2025_DIS_candidate.bin` is a third-party candidate, not a complete speed
unlock image. Static review found one bypassed threshold branch, while another
configuration limit remains. The app labels it as an untested candidate.
The `MMax110MK2` profile (`2VDA`) routes the supplied DIS image through OTA for
stock recovery using `MMAX110_MK2_stock.bin` (434656 bytes). Its SHA-256 is
`ebfda3f868fcdd394e24c63cf28a8d69da78b1d9cd8ca5d5e1b7e5a50c9cbb86`.
The separately named speed file has identical bytes, so the profile provides
one stock recovery asset. On-vehicle validation of this recovery option is pending.

65973F1858607D63F0A0F2E98580FCB1F835E1AFC5280C5BCFCAE788775ACFC1
  F2Z_110MAX_TFT_v342.bin

67550FB0783CE6D202B0437D656D4A0C5049B34D567785166303061C66BEA9D4
  F2Z_DIS_v865_stock.bin

3737F0A709B95820035C4F44EC458784EAAB8545E5068DDED0AA653A5BAF72C9
  F2Z_DIS_v865_rescue.bin

8ADA27246F41818F41CC9333C0EFF4798119B578FA7ABB0E6C61165F21861672
  F2Z_DIS_v865_25.bin

D75F06BAB03A5D5C774066B00F5DFB3878C66DEE5DFE8E1D795459DBAD4740F2
  F2Z_110MAX_DIS_2401_stock.bin

30F8B20F906E0FBE3B8988970099CB7AA4873EBE4C53358F57671EE8E0FB37E0
  F2Z_110MAX_DIS_2401_speed.bin

9D214C1871FC2F4217E8E72EB7333D0EC6D1DFB6F70E89661E22C0FE2106C88D
  CZ90_DIS_v1323_stock.bin

657E0498C52C3B9372EB41B84AFC8543B04EC82545C63AAAA23D6DF0C9BAE927
  CZ90_DIS_v1323_speed.bin
```

`F2Z_DIS_v865_stock.bin` keeps the original `RAW F2ZVCU` container and is used
by the `F2z 110` profile's “恢复原厂固件”. `F2Z_DIS_v865_rescue.bin` contains the same F2z v865
payload but uses the MZ2024 `RAW MZMIXVC1` container for cross-flash recovery.
`F2Z_DIS_v865_25.bin` is the vehicle-tested F2z v865 display-limit unlock and
keeps the original `RAW F2ZVCU` container.

F2Z_110MAX_DIS_2401_lighting_base.bin is the version-six DIS 2401 lighting generator base supplied by 春知寒. Its SHA-256 is eee3fe2abb4b8f6d9bfd48ee614c2651f0749c97040eb074fe95f327917fedaa and size is 430156 bytes. The generator checks the base before changing its documented lighting configuration words and container CRC, then applies TEA encryption. Generated packages are limited to 0KDK F2z 110 Max half-color displays.

`F2Z_110MAX_DIS_2401_stock.bin` and `F2Z_110MAX_DIS_2401_speed.bin` are the
separate `F2z 110 Max` DIS 2401 pair. Both use the `RAW D3X2FCT` container.
The speed image differs from stock by one payload byte plus its payload CRC.

Custom firmware does not need to be copied into this directory. The application
also supports Android's system document picker. Recommended-firmware buttons
still read the exact filenames above from this directory.

The removed boot-animation packages are intentionally not included.

The MZMIX2024 lighting button uses `DIS_v601_v4_Lighting_BLE_v14_Settings_TFT_R4_blueEncrypt.bin`
(392968 bytes; SHA-256 `77c36de59ecd2dcea6e660bf70fddbd4611982922536879fa5ba96feeff4fd5c`).
It keeps rainbow mode, alternates running-light colors globally, and supports a
1–10 Hz strobe rate for P, running-light, and power-trigger effects.
Power-trigger single-color modes use the selected primary color for every
running-light marker. Version 14 R4 supports vehicle settings communication
with the matching TFT v19.4 menu firmware.

F7 v2 enables the display fix: ON removes the 25 km/h cap and OFF applies it
before unit conversion. It starts off, uses RAM only, and resets to off on every
firmware restart. Version 1 requests and replies are rejected. The app reads the
actual state, requires the write ACK, and reads again before showing success.
P descriptors and native vehicle speed-control code are preserved.

The `FZ330` profile is selected automatically for vehicle code `36DC`.
Its two DIS assets are unchanged copies of the files supplied by 兵尐:

```text
FZ330_DIS_61358_stock.bin (404728 bytes)
  Source: XSBing-FZ3-30仪表控制器DIS_v14.16.6123(61358).bin
  SHA-256: 87b9c481a582a1d8f7ee98728470778fda569b98ef75d44415e075ffdbc2d86d

FZ330_DIS_61358_speed_v4.bin (404728 bytes)
  Source: XSBing-FZ3-30DIS_61358_24X03_speed_v4.bin
  SHA-256: 911364703f9833233b3b25f21ce02428cae53942d85f029fe1f1bcb85bf0f7f0
```

FZ330 TFT v2.5.15 stock OTA image is byte-for-byte identical to
`MZ3_30_TFT_v607_stock.bin` (4,019,008 bytes; SHA-256
`3b5a729d2f7977b278bd0588fa9f93934cd593255ccc00df68ff369f127c4034`). The
FZ330 profile reuses this payload instead of bundling a duplicate file. It is
available as a stock TFT restore; it has not been tested by flashing an FZ330.
FZ330 has no voltage-display or MZMIX2024 lighting image.

The `Fz3 110` profile is selected automatically for vehicle code `36DB`.
Its DIS pair is based on the official cloud OTA image v14.1.11 (`RAW 24X03`,
internal build `15.15.6353`):

```text
FZ3_110_DIS_v14_1_11_stock.bin (412776 bytes)
  SHA-256: 6517df9504977b51fd071415f57978ce337fef766abdae7f0cdf4d25277c25d4

FZ3_110_DIS_v14_1_11_speed.bin (412776 bytes)
  SHA-256: 50e9ca9994b63bfc79838fe1b64b61970be5cf5f5dddf9264849f0616ccc720e
```

`FZ3_110_DIS_v14_1_11_speed.bin` applies the same 4-byte display-limit branch
patch (`ble.w -> b.w` at image offset `0x023556` and `ble -> b` at `0x023648`,
bypassing the 25.099 km/h display clamp) as `FZ330_DIS_61358_speed_v4.bin`,
updates the `RAW` image CRC-32 (`0x7b4f1eb2 -> 0xd3c6bb5b`), and has been
verified on a `36DB` vehicle. Fz3 110 cloud TFT v607 is byte-for-byte identical
to `MZ3_30_TFT_v607_stock.bin` and reuses that shared asset without duplicating
it. Fz3 110 has no voltage-display or MZMIX2024 lighting image.

The `FzMIX 2025` profile is selected automatically for vehicle code `2TDA`.
Its DIS stock image is the user-supplied official OTA downgrade package from
issue #234 (unmodified `blueEncrypt`, `RAW FZMIXVCU`, internal version
`13.7.6091((Release-FzMix_VCU)7bf6bee5)`):

```text
FZMIX_2025_DIS_0D07_stock.bin (426264 bytes)
  Source: DIS/0D07.bin (Z09ZDV825DMB1778, issue #234)
  SHA-256: d278d3487dace91d2aafc3767dc2a85c7462a5fcb78cbe2235c585945c223960

FZMIX_2025_DIS_0D07_speed.bin (426264 bytes)
  Derived from the stock image above
  SHA-256: fa936fa68c8c5959765648d5ef75e9f3145c75e9a6dfba2b9dd63fa8aaf0b2af
```

`FZMIX_2025_DIS_0D07_speed.bin` is DIS-only and applies two code patches plus
the container CRC-32 (strictly 8 plaintext diff bytes): at payload offset
`0x004714`, `ble.w -> b.w` (`40 f3 df 80 -> 00 f0 df b8`) bypasses the
25.999 km/h display clamp; at payload offset `0x0047e6`,
`str r2,[r4] -> str r3,[r4]` (`22 60 -> 23 60`) writes the actual speed instead
of the configured limit in the `config[4] != 0` branch. The external power
signal `0x00` path (`0x004bb0..0x004bee`) has no 400W clamp, matching
MZMIX2024. It updates the `RAW FZMIXVCU` image CRC-32
(`0x84650051 -> 0x913a7f4b`) and has been verified on a `2TDA` vehicle
(downgraded from stock DIS `0D09`).

The supplied FzMIX 2025 TFT v341 (`0155.bin`) image is byte-for-byte identical
to `TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin` and reuses that shared asset
without duplicating it. No TFT modification is required for the FzMIX 2025
speed display unlock; stock TFT recovery has not been verified by flashing an
FzMIX 2025. FzMIX 2025 has no voltage-display or MZMIX2024 lighting image.

The `Cz90` profile is selected automatically for vehicle code `0MDA`.
Its two DIS assets are unchanged copies of the files supplied by LINGSHINs
(https://github.com/LINGSHINs/cz90ninebotdebug):

```text
CZ90_DIS_v1323_stock.bin (438024 bytes)
  Source: cz90_dis_v1323_official.bin
  SHA-256: 9d214c1871fc2f4217e8e72eb7333d0ec6d1dfb6f70e89661e22c0fe2106c88d

CZ90_DIS_v1323_speed.bin (438024 bytes)
  Source: cz90_dis_v1323_dispunlock.bin
  SHA-256: 657e0498c52c3b9372eb41b84afc8543b04ec82545c63aaaa23d6df0c9bae927
```

The speed image is a third-party display-unlock upload and is labeled
“第三方用户上传固件” in the app. Cz90 has no built-in TFT, voltage-display or
MZMIX2024 lighting image.

The `NZMIX` manual firmware profile includes the user-supplied V1.3.14 stock
image, a V1.3.14 display image from Zeus, and the earlier purple strobe boost
image uploaded by a third party. The app offers them separately under “其他固件”.

```text
NZMIX_DIS_v314_displayv4.bin (102408 bytes)
  Source: NZMIX_DIS_V1解码_3_14_displayv4.bin
  Replaced by: nzmix.V1.3.14.display-v4(1).bin
  SHA-256: d074a84e0ce663bb2f620964222ac7c4d69b177df6d53a136374b70f42503d67

NZMIX_DIS_v314_stock.bin (102408 bytes)
  Source: nzmix.仪表控制器.V1.3.14.bin
  SHA-256: 3ac421aebd2fadc6026a8daa559b51108f7b76c91d9940c55c7da5866c98d380

NZMIX_DIS_ThirdParty_PurpleStrobe.bin (102408 bytes)
  Source: third-party user upload
  SHA-256: 6066979f355701cf663248c2269c828cb62013d2e1369154fe588c48b19c8747
```

The app verifies each file's size and SHA-256 before writing. The V1.3.14 stock
image and the third-party upload await on-vehicle validation.

The manual `F90M / Fz110 / 老款 FZMix` profile offers V2.5.11 stock recovery and a
third-party speed image. Both files are bundled as supplied.

```text
F90M_DIS_v2_5_11_stock.bin (103688 bytes)
  Source: f90m.仪表控制器.V2.5.11.BIN
  SHA-256: f81b55eac73154d1d172dd04fd499adad5d2af99d95bb5639476117db5721e17

F90M_DIS_v2_5_11_speed.bin (103688 bytes)
  Source: F90M_DIS_V2_5_11.bin
  SHA-256: a55c25797249abb41282b1095c1d096d46562d8d8e8e663c3e4d99c56ea9a12c
```

The speed image passed container checksum validation. On-vehicle validation
of both images is pending.

The `Fz110` vehicle (code `N9DP`) auto-selects this shared profile and
reuses the two images above without duplicating them.


The manually selected VZ MIX and MZ1 30 profiles use the supplied
third-party DIS firmware images.

```text
VZMIX_DIS_v3_2_7_stock.bin (99888 bytes)
  SHA-256: c6fec3c61b19a26b4b8e0c13e858a9d1d9ef21780ac816309944a8869b08734c
VZMIX_DIS_v3_2_7_speed.bin (99888 bytes)
  SHA-256: 99d1da481d9b840d6dc93832f6f8b0e861500fe8c97161cdbf709e387fe23e62
MZ1_30_DIS_v2_0_4_stock.bin (367104 bytes)
  SHA-256: 01f9ae9a0d97ad2ec249cd91a7e3d6f72966a82d85221165a961a26fa35de80b
MZ1_30_DIS_v2_0_4_speed_kw.bin (367104 bytes)
  SHA-256: af40988b50df9ca53ca9f7d3587661e673ca4394d25ab6a44b678f5dbd1028d5
```

The MZMIX2024 TFT v341 practical menu v19.4 package is exposed only for the
MZMIX2024 profile:

```text
TFT_Z019CYX25E8C8297_v341_practical_v19_4_blueEncrypt.bin
  1812784 bytes
  SHA-256: 3fe2124b494fe8e9a001c9b6fc512995f04c1e97057f73c4704e0db46cd1bed0
```

This TFT firmware must be flashed together with DIS v14 TFT R4 for vehicle
settings communication. The supplied paired-firmware test covers simulated
register reads, writes and readback confirmation. On-vehicle communications
remain unverified.
