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
- 新增 `FZ330` DIS 61358 原厂与显示解锁固件及 TFT v2.5.15 原厂恢复，识别码 `36DC` 自动选择，仍可手动切换。
- `FZ330` TFT v2.5.15 与现有 MZ3 v607 TFT 载荷 SHA-256 完全一致，使用同一资产，尚未实车刷写验证。
- 新增 `Fz3 110` DIS v14.1.11 原厂与速度显示解锁固件（实车验证）及 TFT v607 原厂恢复（复用一致的 v607 资产），识别码 `36DB` 自动选择，仍可手动切换。
- 新增 `Cz90` DIS v1323 原厂与显示解锁固件，识别码 `0MDA` 自动选择，仍可手动切换。
  显示解锁固件来自第三方上传，按钮下方标注“第三方用户上传固件”。
- `NZMIX` 车型方案可手动选择。DIS 原厂恢复使用用户提供的 V1.3.14。V1.3.14 displayv4 由 Zeus 提供。「加速紫色爆闪解25」标注为第三方用户上传。
- MZMIX2024 灯效固件更新为 v14，老杨不喝汤提供新增设置功能的固件。
- 已收录的 F90M 车辆可自动匹配 `F90M / 老款 FZMix`。未匹配时可通过「全部设备」扫描，核对车型和仪表版本后手动选择方案。DIS v2.5.11 使用 128 B 标准分包，包含用户提供的 V2.5.11 原厂恢复（尚未实车验证）和第三方表显解锁，支持可选的[氮气紫闪补丁](#f90m-氮气紫闪补丁)。
- 新增 MZMIX2024 P 档灯、行车灯及功率爆闪设置，支持 1–10 Hz 灯效和开机后重置的 25 km/h 显示切换，其他型号隐藏灯光区域。
- 新增 MZMIX2024 TFT v341 电压、电流与功率面板 v17，使用独立 TFT 写入入口；模拟测试通过，实车通信与电流精度尚未验证。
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
versionCode 84
versionName 2.9.0
```

2.9.0 构建 84 回退了 NZMIX 解速固件。启动时在寻犬公告确认后显示本次更新公告。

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
DIS 时间电压变体已移除，TFT v17 的电压、电流和功率面板继续保留。

固件下拉框提供：

```text
MZMIX2024 -> DIS 原厂恢复 / 速度解锁、灯光调节、25 显示设置、TFT v17 电压电流功率面板
MZ3 30 -> MZ3 30 v2.37.8412
FZ330 -> FZ330 DIS 61358
Fz3 110 -> Fz3 110 DIS v14.1.11
Mmax2 110P -> Mmax2 110P v6.4.1
MZ MIX 25 -> MZ MIX 25 v3.1.5
F2z 110 -> F2z 110 v865
F2z 110 Max -> F2z 110 Max v2401
Cz90 -> Cz90 DIS v1323
F90M / 老款 FZMix -> F90M DIS V2.5.11（原厂恢复 / 表显解锁，可选氮气紫闪）
```

选择 `F2z 110` 后，“仅写入速度解锁”使用实车验证的
`F2Z_DIS_v865_25.bin`；“恢复原厂固件”使用 `F2Z_DIS_v865_stock.bin`。
该型号还保留 `F2Z_DIS_v865_rescue.bin` 兼容救砖包和 v342 TFT 临时固件。

选择 `F2z 110 Max` 后，“仅写入速度解锁”使用
`F2Z_110MAX_DIS_2401_speed.bin`；“恢复原厂固件”使用
`F2Z_110MAX_DIS_2401_stock.bin`。当前没有该型号的 TFT 和救砖资产，
对应按钮会显示“暂无固件”。

### F90M 氮气紫闪补丁

在固件页选择 **F90M / 老款 FZMix → 表显解锁 · 可选氮气紫闪**。开关仅决定本次内置固件的内容，每次打开配置页都默认关闭。它无法读取仪表当前的补丁状态。完成两次确认并成功刷写后，设置才会生效。

| 氮气补丁 | 本次写入内容 |
|---|---|
| 关闭（原厂控制器建议） | 原样写入内置第三方表显解锁包，沿用该包的灯效逻辑。已刷过强制紫闪的用户可用此方式移除补丁。表显解锁仍保留。 |
| 开启 | 在同一基础包上按控制器上报的母线电流强制触发两侧紫闪。即使第三方控制器没有氮气功能，只要仪表能读到兼容的电流和挡位数据，也可触发。补丁只改变显示，不增加动力。 |

触发值可选 **10–80 A**，每次调整 **1 A**。退出值固定为触发值的 **80%**，按原始电流单位计算。默认 2/3 挡高于 **35 A** 触发，低于 **28 A** 退出。设为 28 A 时，退出值为 22.4 A。在有效挡位内，等于边界或处于两者之间时保持之前状态。切到 1 挡或通信超时清零时退出。瞬时峰值可能短于灯带的首次点亮时间。

补丁保留动态续航、ODO 和 `SIDE` / `SIT` 文字，不强制显示 `P 100`。EBS 回收绿灯沿用原逻辑。紫闪不能表示动力状态或安全联锁状态。

已收到一台 F90M 配第三方控制器的 30 A / 24 A 版本触发反馈。其他控制器可能缺少电流上报或采用不同倍率。原厂控制器、老款 FZMix、内置 V2.5.11 原厂恢复及新 App 的实车写入流程仍待验证。

自选 DIS 文件直接发送所选文件，不叠加补丁。选择 F90M 方案或通过车辆序列号识别出 F90M 时，内置与自选 DIS 均使用 128 B 分包。该机型的 224 B 离线回放在第 481 包返回 `status=8`。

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
