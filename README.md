# Ninebot Debug

面向 Ninebot 仪表控制器的 Android BLE 工具，包含 Encryption2 认证、DIS/TFT
IAP 写入、固件回滚和常用诊断功能。

> 本仓库包含应用源码和界面实际引用的推荐 DIS/TFT 固件。实验开机图、
> 全屏动画和未引用的固件包不在仓库内。

## 支持范围

- 扫描 Ninebot BLE 广播，并支持无过滤扫描。
- 根据车辆 SN 前四位显示车型名称和代号。
- Encryption2 身份读取与临时配对认证。
- 主界面分为车辆、固件和设置；车辆页与固件页均可选择车型方案。
- 当前型号没有 TFT 内置固件时显示“暂无固件”并禁用 TFT 写入。
- 从系统文件选择器加载自定义 DIS/TFT 固件，不限制固件文件大小。
- 将现有可靠固件归类为“推荐固件”，与自定义文件使用相同的 IAP 流程。
- 所有固件写入均需要两次独立确认。
- 刷写进度显示剩余时间估算，并根据实际包速率动态修正。
- 每次启动显示免责声明，提供继续和退出操作。
- DIS 固件 IAP 写入与回滚。
- TFT 固件 IAP 写入与回滚。
- `WMDLB25FKA0960 v601` 与 `Z019CYX25E8C8297 v341` 的本地设备适配。
- 固件版本选择：`MZMIX2024`、`MZ3 30`、
  `MZMAX2025`、`Mmax2 110P`、`MMax110MK2` 与 `MZ MIX 25`。
- 新增 `MZ3 30 v2.37.8412` 原厂与速度解锁固件。
- 新增 `Mmax2 110P v6.4.1` 原厂与解速固件。
- 新增 `MMax110MK2`（`2VDA`）车型方案与 DIS 原厂恢复入口，可自动识别并选择。
- 新增 `MZ MIX 25 v3.1.5` 原厂与解速固件。
- 新增 `MZMAX2025` 独立方案，复用校验一致的 DIS 原厂和 TFT v607 载荷，并加入拾贰提供的候选 DIS。
- 用户上传的解速固件在按钮下方标注“第三方用户上传固件”。
- 扫描到 `4LDA` / `4LDB` 车辆后自动切换到 `MZ3 30` 方案，仍可手动选择其它方案。
- 扫描到 `2PDE` / `2PDD`（Mz110，实车验证可刷原厂与解速固件）后自动切换到 `MZ MIX 25`。
- 扫描到 `1RDA` / `1RDF` 后自动切换到 `Mmax2 110P`。
- 原 `未测试固件` 方案已合并进 `MZMIX2024`，扫描到 `0WDA` 时自动选择统一方案。
- 新增只修改速度显示的 `DIS_WMDLB25FKA0960_v601_speed.bin`。
- 原 F2z v865 DIS 固件修正为 `F2z 110`。
- 新增 `F2z 110 Max` DIS 2401 原厂与显示解锁固件。
- `F2z 110 Max` 新增 DIS 2401 灯效包生成器，可分别配置低 P 档灯和行车灯的常亮/呼吸、颜色及周期；限定 `0KDK` 半彩屏，生成包沿用本地 DIS 双确认写入流程。底包由春知寒整理提供。
- 新增 `FZ330` DIS 61358 原厂与显示解锁固件及 TFT v2.5.15 原厂恢复，识别码 `36DC` 自动选择，仍可手动切换。
- `FZ330` TFT v2.5.15 与现有 MZ3 v607 TFT 载荷 SHA-256 完全一致，使用同一资产，尚未实车刷写验证。
- 新增 `Fz3 110` DIS v14.1.11 原厂与速度显示解锁固件（实车验证）及 TFT v607 原厂恢复（复用一致的 v607 资产），识别码 `36DB` 自动选择，仍可手动切换。
- 新增 `Cz90` DIS v1323 原厂与显示解锁固件，识别码 `0MDA` 自动选择，仍可手动切换。
  显示解锁固件来自第三方上传，按钮下方标注“第三方用户上传固件”。
- 新增 `Fz110` 车型（识别码 `N9DP` 自动选择，仍可手动切换）。固件与 F90M 完全一致，
  不新增固件文件；`F90M / 老款 FZMix` 方案更名为 `F90M / Fz110 / 老款 FZMix`，
  原厂与解速固件别名同步更新。
- 新增 `F90M DIS V2.5.11 实时功率版`（位于“其他固件”折叠区）。基于 speed 固件，仅调整仪表显示逻辑：车速不为 0 时使用里程位置的 5 位数码管显示实时电机功率，停车 1 秒或原厂切换为非续航画面后恢复原厂显示；正常画面沿用原厂逻辑，功率显示期间不改变 km/h 与 mph 的点亮状态。v9 已实车验证云端电池电量恢复（此前 v8 刷入后出现电量归零/停止更新）；轨迹等其他云端数据、其他型号仍需验证；刷机有风险，请确认仪表型号并保留原厂恢复固件。
- `NZMIX` 车型方案可手动选择。DIS 原厂恢复使用用户提供的 V1.3.14。V1.3.14 displayv4 由 Zeus 提供。「加速紫色爆闪解25」标注为第三方用户上传。
- MZMIX2024 菜单配套固件更新为 DIS v14 TFT R4 和 TFT v341 实用布局 v19.4，必须配套刷写才能与车辆设置菜单通讯。
- `F90M / Fz110 / 老款 FZMix` 方案可手动选择，包含 DIS V2.5.11 原厂恢复及第三方速度固件，尚未实车刷写验证。
- 新增 MZMIX2024 P 档灯、行车灯及功率爆闪设置，支持 1–10 Hz 灯效和开机后重置的 25 km/h 显示切换，其他型号隐藏灯光区域。
- MZMIX2024 TFT v341 v19.4 菜单固件使用独立 TFT 写入入口。
- `VZ MIX` V3.2.7、`MZ1 30` V2.0.4 车型方案可手动选择，分别提供原厂与解速固件，MZ1 30 解速固件含 KW 显示。均标注为第三方用户上传。
- 设置和贡献人员使用独立页面，整页横向滑动切换。
- 全部应用页面使用统一深色配色、自绘调色与自定义控件；固件操作按用途折叠。

车型表位于：

```text
app/src/main/java/com/reawork/tftpatcher/VehicleModelCatalog.java
```

扫描时车辆广播名通常是 SN，例如 `0WDAB2422J3513`。车型表使用前四位
`0WDA` 匹配 `MzMIX 2024`。如果同一代号对应多个车型，会合并显示。车型名称和
代号可以直接在 `VehicleModelCatalog.java` 的手动维护区修改。
`2PDA` 同时对应 MZMAX2025 和 MMAX2 110P，因此扫描后不自动切换这两个固件方案；
请在固件列表里手动选择正确型号。

推荐 DIS 列表最后一项为“恢复原厂固件”。推荐 TFT 只保留原厂恢复版，
内置自定义图片/动画包已移除。

## 当前版本

```text
versionCode 86
versionName 2.9.2
```

2.9.2 新增 Fz110 适配及 F2z 110 Max 灯效工具，更新 MZMIX2024 TFT，修复 F90M 固件传输。

### 开屏寻犬通知

开屏从 Gitee `version.json` 读取通知配置，独立于软件版本更新：

```json
{
  "fd": true,
  "fdTitle": "洪山区寻犬｜黑色老年泰迪",
  "fdContent": "寻犬启事正文",
  "fdContact": "QQ 3752174063"
}
```

仅布尔值 `true` 显示自绘弹窗，5 秒后可以关闭；将 `fd` 改为 `false` 即可关闭。
照片随 APK 内置，正文与联系方式可远程修改。成功拉取的配置缓存最多 7 天，
断网时使用有效缓存；首次离线且无缓存时正常进入应用。
`version.json` 指向 GitHub 的最新发布页；寻犬通知字段由 Gitee 配置控制。

MZMIX2024 的 DIS 推荐项为原厂恢复和速度解锁。速度解锁只修改仪表速度显示上限。
DIS 时间电压变体已移除，菜单固件使用 TFT v19.4 与 DIS v14 TFT R4 配套组合。

固件下拉框提供：

```text
MZMIX2024 -> DIS 原厂恢复 / 速度解锁、DIS v14 TFT R4、TFT v19.4 菜单固件
MZ3 30 -> MZ3 30 v2.37.8412
FZ330 -> FZ330 DIS 61358
Fz3 110 -> Fz3 110 DIS v14.1.11
Mmax2 110P -> Mmax2 110P v6.4.1
MZ MIX 25 -> MZ MIX 25 v3.1.5
F2z 110 -> F2z 110 v865
F2z 110 Max -> F2z 110 Max v2401
Cz90 -> Cz90 DIS v1323
F90M / Fz110 / 老款 FZMix -> DIS V2.5.11（原厂恢复 / 速度固件 / 实时功率版，三方共用）
VZ MIX -> V3.2.7（原厂恢复 / 解速，第三方用户上传）
MZ1 30 -> V2.0.4（原厂恢复 / 解速+KW，第三方用户上传）
```

选择 `F2z 110` 后，“仅写入速度解锁”使用实车验证的
`F2Z_DIS_v865_25.bin`；“恢复原厂固件”使用 `F2Z_DIS_v865_stock.bin`。
该型号还保留 `F2Z_DIS_v865_rescue.bin` 兼容救砖包和 v342 TFT 临时固件。

选择 `F90M / Fz110 / 老款 FZMix` 后，可在“其他固件”折叠区使用
`F90M_DIS_v2_5_11_speed_power_km.bin`（v9）。该实时功率版固件基于 speed 固件，
在车速不为 0 时用里程位 5 位数码管显示实时电机功率，停车 1 秒后恢复原厂显示。
模式 A 仅在原厂续航画面且 ready 时显示；模式 B 不要求 ready，只要车速不为 0
即可显示。两模式通过左转+双闪+加档键长按 2 秒切换，切换要求大灯处于手动亮起档；
若长按过程中加档键实际触发了换挡，本次切换会被拒绝。v9 修复了旧版把补丁代码
放在 .data 区、启动时覆盖 RAM 的问题；实车刷入 v9 后云端电池电量恢复，历史电量归零/停止更新的起始时间与刷入 v8 吻合。
v9 已实车验证云端电池电量恢复（此前 v8 刷入后出现电量归零/停止更新）；轨迹等其他云端数据、其他型号仍需验证；刷机有风险，
请确认仪表型号并保留原厂恢复固件。

选择 `F2z 110 Max` 后，“仅写入速度解锁”使用
`F2Z_110MAX_DIS_2401_speed.bin`；“恢复原厂固件”使用
`F2Z_110MAX_DIS_2401_stock.bin`。可从对应车型页面生成 DIS 2401 灯效包，
仅适用于 `0KDK` 半彩屏，不适用于 F2z 110 v865 或其他车型/屏幕版本。
当前没有该型号的 TFT 和救砖资产，对应按钮会显示“暂无固件”。

## 不包含的内容

以下文件不会提交到 GitHub：

- APK、AAB 和 Gradle 构建缓存。
- Android KeyStore、签名密钥及 `keystore.properties`。
- BLE 抓包、车辆序列号、日志和个人数据。
- 未引用的固件、实验开机图和逆向分析生成资源。

“推荐固件”按钮会读取本仓库 `assets/` 中的推荐固件包。
“自定义固件文件”按钮使用 Android 系统文件选择器读取用户提供的文件。
自定义固件不需要复制到项目中。推荐固件目录位于：

```text
app/src/main/assets/
```

所需文件名和 SHA-256 参见
[`app/src/main/assets/README.md`](app/src/main/assets/README.md)。

## 构建

环境：

- JDK 17
- Android SDK 34
- Gradle 8.7

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
```

Windows：

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "C:\path\to\android-sdk"
.\gradlew.bat assembleDebug
```

Debug APK 输出到：

```text
app/build/outputs/apk/debug/app-debug.apk
```

## 发布签名

仓库不包含签名密钥。发布签名可通过根目录下不提交的
`keystore.properties` 配置：

```properties
storeFile=/absolute/path/to/release.jks
storePassword=change-me
keyAlias=release
keyPassword=change-me
```

不要将 `.jks`、`.keystore` 或密码提交到 Git。

## 源码结构

```text
app/src/main/java/com/reawork/tftpatcher/
  VehicleHandshakeActivity.java  扫描、认证、固件选择与 IAP 操作
  VehicleBleClient.java          GATT、协议帧、OTA 与 RGB 属性
  NinebotEncryption2.java        Encryption2 会话加密
  NinebotTea.java                DIS/TFT OTA 容器加密
  PairingKeyStore.java           Android KeyStore 本地密钥保存
  SplashActivity.java            启动页
  ColorWheelView.java            RGB 色轮控件
```

## 安全说明

固件写入会影响车辆设备。提交前请确认目标板 ID、设备型号和固件包匹配。
本项目只随源码分发界面实际引用的推荐固件；使用自定义固件时应自行确认来源和权限。

项目历史中的自定义 TFT 启动钩子实验包已知可能导致 TFTAPP 无法完成启动，
并连带使仪表本地 BLE 服务不可用。该实验固件不属于源代码发行内容，也不要通过
GitHub Releases 分发。

## 许可证

应用源代码使用 [MIT License](LICENSE)。AndroidX/Material 组件及 Ninebot
相关名称、协议和固件仍归各自权利人所有。
