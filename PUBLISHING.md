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
| `DIS_WMDLB25FKA0960_v601_time_voltage_v1_blueEncrypt.bin` | `406B2D3BC67CA73159D2308975D3DB827D80671427859FBF133C3147034D803A` |
| `DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v1_blueEncrypt.bin` | `AA3F4C55AAB061A9B5F76FC685369572C4E5A19D352325501C93997C66763260` |
| `DIS_WMDLB25FKA0960_v601_time_voltage_v2_index33_blueEncrypt.bin` | `9374BE930B5C176270A3C2E0001A9FBFE8B1AC5095C890A1DB170822BEAF23E5` |
| `DIS_WMDLB25FKA0960_v601_display_full_v4_time_voltage_v2_index33_blueEncrypt.bin` | `EEFCB3C7A4A13F295E041A79B0FF09AC0CC434E37A0F8DB7102446C5AE1C74DC` |
| `MZ3_30_original.bin` | `05CE8DF3D7E987291254E627DA1E5DCAC31F27FDBB03BB125CE5D23C099CD1AC` |
| `MZ3_30_speed.bin` | `120CAE28F60EA52FCF0F595800867916F84127822AEBFC741EB09438649A6D24` |
| `MMAX2_110P_stock.bin` | `412B037F2DDC043316CFB90625535BE7CCA685C630FF4B65D0D29F38C536D28C` |
| `MMAX2_110P_speed.bin` | `0E463517E5E06D547525681E459807B21BC81496DD5C38D7D322E5E330A82641` |
| `MZMIX25_stock.bin` | `10C06F9FB2FAFEEEFA9D6B5B5F2A23A571AFA5B0392D961DE9343C7299B835FE` |
| `MZMIX25_speed.bin` | `C0023C8FBDDC0AD9CC258203511BECC8228633ADF437F8A322C0B1369BC519BC` |
| `TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin` | `6610F143CC2C11B0EDE7815DB923E775F0751AEA42653995B7EB063C02583BFA` |
| `F2Z_DIS_v865_stock.bin` | `67550FB0783CE6D202B0437D656D4A0C5049B34D567785166303061C66BEA9D4` |
| `F2Z_DIS_v865_rescue.bin` | `3737F0A709B95820035C4F44EC458784EAAB8545E5068DDED0AA653A5BAF72C9` |
| `F2Z_DIS_v865_25.bin` | `8ADA27246F41818F41CC9333C0EFF4798119B578FA7ABB0E6C61165F21861672` |
| `F2Z_110MAX_DIS_2401_stock.bin` | `D75F06BAB03A5D5C774066B00F5DFB3878C66DEE5DFE8E1D795459DBAD4740F2` |
| `F2Z_110MAX_DIS_2401_speed.bin` | `30F8B20F906E0FBE3B8988970099CB7AA4873EBE4C53358F57671EE8E0FB37E0` |
| `NZMIX_DIS_v314_displayv4.bin` | `D074A84E0CE663BB2F620964222AC7C4D69B177DF6D53A136374B70F42503D67` |
| `NZMIX_DIS_v318_stock.bin` | `1E38AF0528ECD3727BA160701AFA93F089BEE0FFBB3F7B97A86C382D15760CD5` |
| `F90M_DIS_v2_5_11_speed.bin` | `A55C25797249ABB41282B1095C1D096D46562D8D8E8E663C3E4D99C56EA9A12C` |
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
