# Recommended firmware assets

The repository includes the recommended firmware files used by the built-in
recommended-firmware buttons.

The application expects the following filenames. Add firmware only after
confirming that the model, board target and hash are correct.

```text
DIS_WMDLB25FKA0960_v601_blueEncrypt.bin
DIS_WMDLB25FKA0960_v601_speed.bin
DIS_WMDLB25FKA0960_v601_time_voltage_v1_blueEncrypt.bin
DIS_WMDLB25FKA0960_v601_time_voltage_v2_index33_blueEncrypt.bin
DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v1_blueEncrypt.bin
DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v2_index33_blueEncrypt.bin
MZ3_30_original.bin
MZ3_30_speed.bin
FZ330_DIS_61358_stock.bin
FZ330_DIS_61358_speed_v4.bin
MMAX2_110P_stock.bin
MMAX2_110P_speed.bin
MZMIX25_stock.bin
MZMIX25_speed.bin
TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin
F2Z_110MAX_TFT_v342.bin
F2Z_DIS_v865_stock.bin
F2Z_DIS_v865_rescue.bin
F2Z_DIS_v865_25.bin
F2Z_110MAX_DIS_2401_stock.bin
F2Z_110MAX_DIS_2401_speed.bin
CZ90_DIS_v1323_stock.bin
CZ90_DIS_v1323_speed.bin
```

Time-voltage variants:

```text
V1: DIS property 0xB1
V2: DIS property 0x33, matching the protector-board voltage
```

```text
9374BE930B5C176270A3C2E0001A9FBFE8B1AC5095C890A1DB170822BEAF23E5
  DIS_WMDLB25FKA0960_v601_time_voltage_v2_index33_blueEncrypt.bin

EEFCB3C7A4A13F295E041A79B0FF09AC0CC434E37A0F8DB7102446C5AE1C74DC
  DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v2_index33_blueEncrypt.bin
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

412B037F2DDC043316CFB90625535BE7CCA685C630FF4B65D0D29F38C536D28C
  MMAX2_110P_stock.bin

0E463517E5E06D547525681E459807B21BC81496DD5C38D7D322E5E330A82641
  MMAX2_110P_speed.bin

10C06F9FB2FAFEEEFA9D6B5B5F2A23A571AFA5B0392D961DE9343C7299B835FE
  MZMIX25_stock.bin

C0023C8FBDDC0AD9CC258203511BECC8228633ADF437F8A322C0B1369BC519BC
  MZMIX25_speed.bin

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

`F2Z_110MAX_DIS_2401_stock.bin` and `F2Z_110MAX_DIS_2401_speed.bin` are the
separate `F2z 110 Max` DIS 2401 pair. Both use the `RAW D3X2FCT` container.
The speed image differs from stock by one payload byte plus its payload CRC.

Custom firmware does not need to be copied into this directory. The application
also supports Android's system document picker. Recommended-firmware buttons
still read the exact filenames above from this directory.

The removed boot-animation packages are intentionally not included.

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

FZ330 has no built-in TFT, voltage-display or MZMIX2024 lighting image.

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
