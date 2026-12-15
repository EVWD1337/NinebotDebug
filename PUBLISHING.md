# GitHub publishing checklist

## Commit to the source repository

The following source and project files should be committed:

```text
.github/workflows/android.yml
.gitattributes
.gitignore
LICENSE
PUBLISHING.md
README.md
THIRD_PARTY_NOTICES.md
build.gradle
settings.gradle
gradle.properties
gradlew
gradlew.bat
gradle/wrapper/gradle-wrapper.jar
gradle/wrapper/gradle-wrapper.properties
app/build.gradle
app/proguard-rules.pro
app/src/main/AndroidManifest.xml
app/src/main/assets/README.md
app/src/main/assets/*.bin  (recommended firmware only)
app/src/main/java/**
app/src/test/java/**
app/src/main/res/**
```

## Do not commit

```text
*.apk
*.aab
local.properties
keystore.properties
*.jks
*.keystore
.gradle/
**/build/
hs_err_pid*.log
replay_pid*.log
captures/
```

| Recommended asset | SHA-256 |
|---|---|
| `DIS_WMDLB25FKA0960_v601_blueEncrypt.bin` | `7B1FE3E991E46BD17AE0F5BFD817EFCAA00B94A4C895B58752C1E3742321E6F5` |
| `DIS_WMDLB25FKA0960_v601_speed.bin` | `896707ACFF852BA2C8902AD6C9B424690130E72B3B2F5094EA0F0B3939B99973` |
| `MZ3_30_original.bin` | `05CE8DF3D7E987291254E627DA1E5DCAC31F27FDBB03BB125CE5D23C099CD1AC` |
| `MZ3_30_speed.bin` | `120CAE28F60EA52FCF0F595800867916F84127822AEBFC741EB09438649A6D24` |
| `MMAX2_110P_stock.bin` | `412B037F2DDC043316CFB90625535BE7CCA685C630FF4B65D0D29F38C536D28C` |
| `MMAX2_110P_speed.bin` | `0E463517E5E06D547525681E459807B21BC81496DD5C38D7D322E5E330A82641` |
| `MMAX110_MK2_stock.bin` | `EBFDA3F868FCDD394E24C63CF28A8D69DA78B1D9CD8CA5D5E1B7E5A50C9CBB86` |
| `MZMIX25_stock.bin` | `10C06F9FB2FAFEEEFA9D6B5B5F2A23A571AFA5B0392D961DE9343C7299B835FE` |
| `MZMIX25_speed.bin` | `C0023C8FBDDC0AD9CC258203511BECC8228633ADF437F8A322C0B1369BC519BC` |
| `TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin` | `6610F143CC2C11B0EDE7815DB923E775F0751AEA42653995B7EB063C02583BFA` |
| `TFT_Z019CYX25E8C8297_v341_power_panel_v17_blueEncrypt.bin` | `5D0D1864988425474C3E712601915F7E7B07E0C43CDFCE8267C58A31862A8310` |
| `DIS_v601_v4_Lighting_BLE_v14_Settings_blueEncrypt.bin` | `17AA57AEA3F6C1460D5287D249EA969EC3FC9BC8E2CBDB861E5659959077669A` |
| `F2Z_DIS_v865_stock.bin` | `67550FB0783CE6D202B0437D656D4A0C5049B34D567785166303061C66BEA9D4` |
| `F2Z_DIS_v865_rescue.bin` | `3737F0A709B95820035C4F44EC458784EAAB8545E5068DDED0AA653A5BAF72C9` |
| `F2Z_DIS_v865_25.bin` | `8ADA27246F41818F41CC9333C0EFF4798119B578FA7ABB0E6C61165F21861672` |
| `F2Z_110MAX_DIS_2401_stock.bin` | `D75F06BAB03A5D5C774066B00F5DFB3878C66DEE5DFE8E1D795459DBAD4740F2` |
| `F2Z_110MAX_DIS_2401_speed.bin` | `30F8B20F906E0FBE3B8988970099CB7AA4873EBE4C53358F57671EE8E0FB37E0` |
| `NZMIX_DIS_v314_displayv4.bin` | `D074A84E0CE663BB2F620964222AC7C4D69B177DF6D53A136374B70F42503D67` |
| `NZMIX_DIS_v314_stock.bin` | `3AC421AEBD2FADC6026A8DAA559B51108F7B76C91D9940C55C7DA5866C98D380` |
| `NZMIX_DIS_ThirdParty_PurpleStrobe.bin` | `6066979F355701CF663248C2269C828CB62013D2E1369154FE588C48B19C8747` |
| `F90M_DIS_v2_5_11_speed.bin` | `A55C25797249ABB41282B1095C1D096D46562D8D8E8E663C3E4D99C56EA9A12C` |
| `F90M_DIS_v2_5_11_stock.bin` | `F81B55EAC73154D1D172DD04FD499ADAD5D2AF99D95BB5639476117DB5721E17` |
| `FZ3_110_DIS_v14_1_11_stock.bin` | `6517DF9504977B51FD071415F57978CE337FEF766ABDAE7F0CDF4D25277C25D4` |
| `FZ3_110_DIS_v14_1_11_speed.bin` | `50E9CA9994B63BFC79838FE1B64B61970BE5CF5F5DDDF9264849F0616CCC720E` |

These paths are covered by `.gitignore`.

## Suggested commands

```bash
git init
git add .
git status
git commit -m "Initial open-source release"
git branch -M main
git remote add origin https://github.com/USERNAME/NinebotDebug.git
git push -u origin main
```

Before pushing, run:

```bash
git status --ignored
git grep -n -I -E "password|secret|keystore|token|api[_-]?key"
```

## Releases

Source code can be committed normally. If distributing a compiled APK through
GitHub Releases:

- use a dedicated release signing key;
- never upload the signing keystore or passwords;
- include only the recommended firmware binaries listed above;
- publish hashes next to release artifacts.
