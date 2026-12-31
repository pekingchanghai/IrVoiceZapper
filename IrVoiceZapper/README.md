# IrVoiceZapper（工程目录）

语音 + 红外遥控机顶盒的 Android 工程：Kotlin + Jetpack Compose + Material 3，单 Activity + MVVM。完整说明见仓库根目录 [README.md](../README.md)。

## 模块一览

| 文件 | 职责 |
| --- | --- |
| `ir/NecProtocolEncoder.kt` | 标准 NEC 编码：`encode(customCode, commandCode): IntArray`（67 个微秒级脉冲，38kHz 载波）；`customCode > 0xFF` 自动用扩展 NEC；`hexBytes()` / `pulseSummary()` 供调试面板展示 |
| `ir/IrCodes.kt` | 解析 `assets/ir_codes_hisense_ip911n.json` → `IrCodeSet(device, carrierHz, customCode, candidates, keys)` |
| `ir/IrController.kt` | `ConsumerIrManager` 封装：`hasIrEmitter`、`carrierRanges`、`transmit(carrierHz, pattern)`；无红外/异常返回 false 不崩溃 |
| `command/CommandMatcher.kt` | `parse(text): ParsedCommand?`（指令名 + 按键 id 序列）；`normalize()` 全角/标点/大小写规范化；`chineseToInt()` 中文数字解析 |
| `voice/VoiceManager.kt` | `SpeechRecognizer` 封装：zh-CN、`EXTRA_PREFER_OFFLINE`、partial results、错误码 → 中文文案 |
| `MainViewModel.kt` | `UiState` StateFlow；语音流程（离线优先失败自动在线重试一次）；`dispatch()` 多键连发（300ms 间隔）；`sendKeyInternal()` 真实/模拟发送；地址码覆盖；面板开关 |
| `ui/Theme.kt` | 色板与 `darkColorScheme` |
| `ui/MainScreen.kt` | 顶层 `MainScreen()`、`FeedbackCard`、`VoiceButton`（点击/按住 + 呼吸脉冲）、`RemotePad`、`NumberPadSheet`、`DebugSheet`、`NoIrDialog` |
| `MainActivity.kt` | 入口，`setContent { IrZapperTheme { MainScreen() } }` |

## 码库 JSON 结构

```json
{
  "device": "海信 IP911N（北京联通 IPTV）",
  "protocol": "NEC",
  "carrierHz": 38000,
  "customCode": "0x3A",
  "customCodeCandidates": ["0x3A", "0x3C"],
  "keys": [
    { "id": "POWER", "label": "电源", "command": "0x66" },
    { "id": "NUM_1", "label": "1",    "command": "0x1E" }
  ]
}
```

- 键 `id` 约定：`POWER/HOME/BACK/MENU/OK/UP/DOWN/LEFT/RIGHT/VOL_UP/VOL_DOWN/MUTE/CH_UP/CH_DOWN/LIVE`，数字键 `NUM_0`…`NUM_9`（`CommandMatcher` 生成的 id 与之一致）
- 单个键可加 `"customCode"` 覆盖顶层值
- 值按十六进制解析（`0x3A` 或 `3A`）；`> 0xFF` 的用户码按扩展 NEC 发送

## 常用命令

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew :app:testDebugUnitTest      # 13 个单测：NEC 编码 + 指令匹配
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
adb logcat -s IrZapper VoiceManager IrController
```
