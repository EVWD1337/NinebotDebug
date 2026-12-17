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
- `F90M / 老款 FZMix` 方案可手动选择，包含 DIS V2.5.11 原厂恢复及第三方速度固件，尚未实车刷写验证。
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
versionCode 85
versionName 2.9.1-氛围灯测试
```

### 2.9.1-氛围灯测试 更新内容与错误修正

> **⚠️ 重要安全提示**：目前仅 **`F2Z 110/90`**（DIS 3.5.5 · `RAW F2ZVCU`）已在实车验证通过；其余 8 套移植底包（`F2z 110 Max`、`Cz90`、`MZ MIX 25 / MZMAX2025`、`Mmax2 110P`、`MMax110MK2`、`MZ3 30`、`FZ330`、`Fz3 110`）**均未经实车测试，请慎用**（仅通过离线 ARM Cortex-M4 仿真与单元测试，不含 `MZMIX2024`）。

- **测试版 APK 下载**：[Releases · `v2.9.1-ambient-test`](https://github.com/jun231123/NinebotDebug/releases/tag/v2.9.1-ambient-test)
- **本分支新增功能**：
  - 为 `F2Z 110/90`（已实车验证）及上述 8 套 Cortex-M4 车型新增**零蓝牙 Hook 全彩 24-bit RGB 氛围灯工坊**（三分区独立配置：P 档/低速、正常行车、高功率/氮气，6 种灯效、5 种氮气触发源、3 种自定义触发方式、夜间大灯降亮联动、30fps 实时模拟预览，并内置同车型可选的 **25 km/h 速度显示上限解除**补丁，除 `MMax110MK2` 外其余 8 套均支持）。
  - 纯静态 Flash 参数架构：**0 字节改动原厂蓝牙/认证/OTA 接收路径**，不修改 TFT、不改动电机限速，保留原厂故障红/充电绿保护。
- **v2.9.1 修正的错误（基于 F2Z 90 实车深度反馈，已同步修复全 9 机型底包）**：
  1. **修复「P 档/低速设置呼吸灯无效、仍保持常亮」**：原厂 `Reset_Handler` 仅清零 `.bss`，不拔主电池做蓝牙 OTA 热重启时 `0x2002FB00` SRAM 会保留上一次刷入的旧配置；现增加 Flash 配置块 FNV-1a 32 位指纹校验（`cfg_fp`）与重启时钟回绕检测（`tick < last_tick`），无需拔电池即可在 OTA 重启后立即加载新配置。同时将呼吸与双色呼吸（含 App 实时预览）升级为 **Gamma-2 平滑呼吸曲线**，取消对 READY 静止态 `color_id=3` 的误拦，并为实车 `color_id=0xFF` 补强基于 `ADDR_RGB_LED` 实色特征的故障红/充电绿保护。
  2. **修复「设固定 2.0 kW + 25 km/h 仅自定义触发，实际超过 0.5 kW 即误触发氮气灯」**：旧版沿用第三方生成器的 `(reg[0xBD] * 1000) / reg[0x26]`（原厂 `GEN_0x0E` 实为 `0.01 Wh/km` 电耗，25 km/h 下 `500 × 1000 / 250 = 2000` 导致 `0.5 kW` 就撞上 `2.0 kW` 阈值）；现全 9 机型统一切换至原厂 `GET_DATA(0x2A)` 有符号 16 位接口直接读取 **1 W 真实瞬时电功率**（与仪表 `POWER` 表显同源，过滤动能回收负功率，0 km/h 同样准确，并顺带消除了 `FZ330`/`Fz3 110` 寄存器号不同的隐患）。
- **离线验证**：全部 9 机型通过 **117/117 项 ARM Cortex-M4 Unicorn 仿真回归测试**（含热重启重载、2.0 kW / 25 km/h 精准阈值、500 W 不误触、反充负功率过滤与 `0xFF` 安全色保护）、183 项 Java 断言及端到端打包校验。

> 上游基线 2.9.0 构建 84 回退了 NZMIX 解速固件。启动时在寻犬公告确认后显示本次更新公告。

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
F90M / 老款 FZMix -> F90M DIS V2.5.11（原厂恢复 / 速度固件）
```

选择 `F2z 110` 后，“仅写入速度解锁”使用实车验证的
`F2Z_DIS_v865_25.bin`；“恢复原厂固件”使用 `F2Z_DIS_v865_stock.bin`。
该型号还保留 `F2Z_DIS_v865_rescue.bin` 兼容救砖包和 v342 TFT 临时固件。

选择 `F2z 110 Max` 后，“仅写入速度解锁”使用
`F2Z_110MAX_DIS_2401_speed.bin`；“恢复原厂固件”使用
`F2Z_110MAX_DIS_2401_stock.bin`。当前没有该型号的 TFT 和救砖资产，
对应按钮会显示“暂无固件”。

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
