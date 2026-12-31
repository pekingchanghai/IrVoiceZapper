# 语音换台 · IrVoiceZapper

对着手机说一句「换到中央五」「声音大点」，App 解析成遥控指令后调用手机红外发射器（IR Blaster）给机顶盒发 **NEC 红外码**，直接控制机顶盒。目标设备：**海信 IP911N**（北京联通 IPTV 机顶盒），兼容同系列海信/联通 IPTV 常见 NEC 协议。

- **开盒即用**：打开就是遥控器主界面，无登录、无广告、无引导；深色高对比大字体，单手/老人/暗光环境友好
- **语音 + 按键双通道**：120dp 语音大按钮（点击说话 / 按住说话）+ 全套物理按键兜底（电源、静音、主页、返回、音量±、频道±、五向方向盘含 OK、数字键 0-9）
- **系统原生语音识别**：`SpeechRecognizer`，`zh-CN`，优先离线（`EXTRA_PREFER_OFFLINE`），离线不可用时自动用在线模式重试一次
- **本地规则指令匹配**：纯 Kotlin 字符串/正则，毫秒级，不依赖云端大模型；支持同义词、口语、中文数字频道号（「切到十二台」→ 连发 1、2，间隔 300ms）
- **码库完全解耦**：所有 `customCode`（用户码）+ `commandCode`（命令码）都在 `assets/ir_codes_hisense_ip911n.json`，改 JSON 即换码
- **调试面板**：红外硬件状态、载波频率范围、最近一次 NEC 十六进制码与脉冲数组、地址码覆盖（批量试用户码）、全部按键单键测试网格
- **模拟模式**：无红外硬件的设备/模拟器也能安装运行，发送只在界面和 Logcat 打印载波与脉冲序列

- 版本：**v2.0.0**（versionCode 2，debug 签名）
- 安装包：`IrVoiceZapper-v2.0.0.apk`（约 8.5 MB，Android 8.0 / API 26 及以上）
- 下载地址（GitHub Releases）：<https://github.com/pekingchanghai/IrVoiceZapper/releases/latest>
- 源代码：`IrVoiceZapper/`（Kotlin + Jetpack Compose + Material 3，MVVM，minSdk 26 / targetSdk 34，AGP 8.3.2 / Kotlin 2.0.21 / Gradle 8.6）
- 应用名：语音换台　包名：`com.eric.irzapper`
- 开源许可：[MIT License](LICENSE)

[![Android CI](https://github.com/pekingchanghai/IrVoiceZapper/actions/workflows/android.yml/badge.svg)](https://github.com/pekingchanghai/IrVoiceZapper/actions/workflows/android.yml)

> 架构：单个 `MainActivity` + Compose，`MainViewModel` 管理单一 `UiState`；`IrController` 封装 `ConsumerIrManager`，`VoiceManager` 封装 `SpeechRecognizer`，`CommandMatcher` 做指令匹配，`NecProtocolEncoder` 把 (用户码, 命令码) 转成 NEC 脉冲数组。
>
> v2.0.0 为彻底重写：旧版（v1.0，Vosk 离线模型 + WebView 风格界面）已废弃。

## 界面与交互

```
TopAppBar：海信 IP911N + 状态徽章（● 绿=红外就绪 / ● 橙=模拟模式）   [调试⚙]
┌──────────────────────────────────────────────┐
│ 反馈卡片：实时语音文本 / 当前指令 / 发送状态   │
│         （点击说话）120dp 圆形大按钮 🎤        │
│         Listening 时带呼吸脉冲动画             │
│  [电源(红)] [静音] [主页] [返回]               │
│  [音量+][ 五向方向盘 ][频道+]                  │
│  [音量-][   ↑ ← OK → ↓ ][频道-]               │
│  [       展开数字键 0-9        ]              │
└──────────────────────────────────────────────┘
```

- 色彩规范：背景 `#0F1115`，卡片 `#1B1F27`，主色 `#3B82F6`，电源键 `#EF4444`，成功 `#22C55E`，主文字 `#F8FAFC`，次要文字 `#94A3B8`
- 所有按键与语音命中发码时触发 `LocalHapticFeedback` 轻震动
- 数字键 0-9 在底部 `ModalBottomSheet`；调试面板在另一个 `ModalBottomSheet`

## 语音指令速查

| 指令 | 说法示例 | 说明 |
| --- | --- | --- |
| 电源 | 关机 / 开机 / 电源 / 打开电视 / 关电视 / 闭屏 | 发 `POWER` |
| 音量+ | 大声点 / 声音大点 / 音量加 / 调高音量 / 声音大一点 | 发 `VOL_UP` |
| 音量− | 小声点 / 声音小点 / 音量减 / 调低音量 | 发 `VOL_DOWN` |
| 静音 | 静音 / 关闭声音 / 关声音 | 发 `MUTE` |
| 频道 | 换台 / 下一台 / 频道加 → `CH_UP`；上一个台 / 频道减 → `CH_DOWN` | |
| 数字切台 | 切到12台 / 换到十二台 / 切到五台 / 频道85 / 2台 | 依次发 `NUM_1` `NUM_2` …，间隔 300ms |
| 导航 | 上 / 下 / 左 / 右 / 确定 / 好的 / 返回 / 回退 / 主页 / 首页 / 菜单 | 单字方向键要求整句精确匹配，避免子串误伤 |
| 直播 | 直播 / 看电视 | 发 `LIVE` |

连续重复（如「声音大一点大一点」）会按单条指令处理，不会重复发码。

## 默认码库（可改 JSON）

`app/src/main/assets/ir_codes_hisense_ip911n.json` 的默认值取自广电总局《机顶盒通用遥控技术要求和测量方法》的 NEC 机顶盒键值表：

- 协议：标准 NEC，载波 38000 Hz；帧 = 9ms/4.5ms 引导码 + 8bit 用户码 + 8bit 用户反码 + 8bit 命令码 + 8bit 命令反码（低位先发）
- 机顶盒默认用户码 `0x3A`，备用 `0x3C`
- 键值：电源 `0x66`、主页 `0x4A`、确定 `0x28`、返回 `0x29`、菜单 `0x65`、上 `0x52`、下 `0x51`、左 `0x50`、右 `0x4F`、音量+ `0xE9`、音量− `0xEA`、静音 `0xE2`、频道+ `0x4B`、频道− `0x4E`、直播 `0x3D`、数字 1–9 `0x1E`–`0x26`、数字 0 `0x27`

> ⚠️ 不同批次/地区的海信 IP911N 遥控器可能不是国标码。默认码发出去没反应时，按下面「测试指南」用调试面板定位真实码。

## 测试指南（真机验证）

### 1. 安装与开启调试

```bash
# 方式 A：直接安装（vivo 等手机需打开「开发者选项 → USB 调试」）
adb install -r IrVoiceZapper-v2.0.0.apk

# 方式 B：把 APK 传到手机点击安装（允许安装未知来源）
```

打开 App：
- 有红外的手机（如 vivo X200）顶部徽章显示绿点 **红外就绪**；没有红外的设备显示橙点 **模拟模式** 并弹窗说明
- 首次点语音按钮会申请 `RECORD_AUDIO` 麦克风权限
- 开 Logcat 看详细日志（模拟/真实发射都会打印）：

```bash
adb logcat -s IrZapper VoiceManager IrController
# 例：SIMULATED key=VOL_UP custom=0x3A command=0xE9 carrier=38000Hz pulses=67 pattern=9000,4500,560,...
```

### 2. 测试语音指令

1. 点麦克风大按钮（或按住说话后松手），对手机说「换到五台」「声音大点」「返回」
2. 反馈卡片依次显示：识别原始文本 → 匹配到的指令名（如「指令：频道 5」）→ 发送状态（✓ 红外已发送 / ◐ 模拟发送 / ✗ 错误）
3. 若识别服务不可用或离线包缺失，会自动用在线模式重试一次；仍失败则卡片提示原因，改用下方按键兜底
4. 调试面板里能看到「最近识别文本」「命中指令」「NEC 十六进制字节」「脉冲数组摘要」

### 3. 默认码不灵？三步找到有效码

**第 1 步：换用户码批量试**
打开右上角 ⚙ 调试面板 → 「地址码覆盖测试」→ 点候选 `0x3A` / `0x3C`（或在输入框填任意十六进制如 `0x80` 点「应用」）→ 再点「单键测试」里的 `电源`、`音量+` 等看机顶盒是否有反应。点「清除覆盖」恢复 JSON 默认。

**第 2 步：逐键遍历确认**
调试面板「单键测试」网格列出 JSON 中全部按键（键名 + 命令码十六进制），逐个点击直接发送，记下哪些有效、哪些无效。

**第 3 步：改 JSON 换真实抓包码**
用带红外接收的抓码器 / 逻辑分析仪（或带学习功能的万能遥控 App）对着原装遥控器按键，读出用户码和每个键的命令码，然后直接编辑 `app/src/main/assets/ir_codes_hisense_ip911n.json`：

```json
{ "id": "POWER", "label": "电源", "command": "0x66" }
```

- 改 `command` → 只换该键的命令码
- 改顶层 `"customCode": "0x3A"` → 整批换用户码；`customCodeCandidates` 是调试面板里的快捷候选
- 某个键要单独用别的用户码：给该键加 `"customCode": "0x80"` 字段
- 用户码写 `0x100`–`0xFFFF` 自动按**扩展 NEC**（16bit 地址、无用户反码）发送
- 改完重新编译安装即可，**无需改任何 Kotlin 代码**

### 4. 模拟模式（无红外设备 / 模拟器）

没有任何限制：语音、匹配、发码流程照常走，只是不调用 `ConsumerIrManager.transmit()`，改为界面显示「◐ 模拟发送」并在 Logcat 打印载波频率 + 完整脉冲数组；调试面板同样能看到 NEC 字节与脉冲摘要。

## 构建

```bash
cd IrVoiceZapper
export ANDROID_HOME=$HOME/Android/Sdk     # 需 Android SDK platform 34 + build-tools 34.0.0
./gradlew :app:testDebugUnitTest :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

环境：JDK 17+（本机 JDK 21 验证）、AGP 8.3.2、Kotlin 2.0.21、Gradle 8.6。CI 见 `.github/workflows/android.yml`（单测 + 构建）。

单元测试（13 个，全部离线）：
- `NecProtocolEncoderTest`：NEC 帧 67 个脉冲、引导码时序、LSB 先发与反码校验、扩展 NEC 16 位地址、十六进制字节串
- `CommandMatcherTest`：电源/音量/频道/导航同义词、中文数字与阿拉伯数字切台、重复口语去重、无关文本返回 null

## 源码结构

```
IrVoiceZapper/
├── app/src/main/
│   ├── AndroidManifest.xml                      权限(TRANSMIT_IR/RECORD_AUDIO)、consumerir required=false、<queries> 语音服务
│   ├── assets/ir_codes_hisense_ip911n.json      ★ 红外码库（用户码 + 每键命令码，可改）
│   └── java/com/eric/irzapper/
│       ├── MainActivity.kt                      单 Activity，setContent { IrZapperTheme { MainScreen() } }
│       ├── MainViewModel.kt                     UiState 单一状态源：语音、发码调度(300ms 连发)、模拟模式、地址覆盖
│       ├── ir/NecProtocolEncoder.kt             (customCode, commandCode) → 脉冲 IntArray + 十六进制/摘要
│       ├── ir/IrCodes.kt                        JSON 码库模型 + 加载器
│       ├── ir/IrController.kt                   ConsumerIrManager 封装（hasIrEmitter / carrierFrequencies / transmit）
│       ├── command/CommandMatcher.kt            本地规则指令匹配（同义词 / 中文数字 / 多键序列）
│       ├── voice/VoiceManager.kt                SpeechRecognizer 封装（zh-CN、离线优先、错误码中文文案）
│       └── ui/Theme.kt, ui/MainScreen.kt        Material3 深色主题、主界面、数字键盘、调试面板、无红外弹窗
└── app/src/test/java/com/eric/irzapper/         单元测试
```

## 已知限制

- 默认码为国标候选值，未在实物 IP911N 上验证；需按「测试指南」实测确认或抓包后改 JSON
- 语音识别依赖手机系统自带的语音识别服务（`SpeechRecognizer`）：多数国产 ROM 自带中文识别；若系统服务被精简，请装 Google/厂商语音服务，或直接用按键
- 「电源」键是单键切换式（同一键开/关）

## 免责声明

本项目仅供个人学习与自用，与海信、中国联通、北京 IPTV 均无关联。
