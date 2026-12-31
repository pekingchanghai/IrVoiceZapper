# 语音换台 IrVoiceZapper

vivo X200 + 海信 IP911N（联通智家，北京 IPTV）：对着手机说「换到中央五」「切到北京新闻」，
手机红外口直接向机顶盒发送数字键红外码，机顶盒跳到目标频道。**语音识别完全离线（Vosk 中文小模型，本机运行），无任何云端依赖。**

## 架构

```
麦克风 → Vosk 离线识别(本机) → 文本归一化/别名匹配 → 频道号
      → 拆数字键序列 → NEC 编码 → ConsumerIrManager.transmit(38kHz) → 机顶盒跳台
```

- `ir/NecEncoder.kt` NEC/扩展NEC/NEC2 编码，输出微秒级波形
- `ir/IrTransmitter.kt` 红外发射封装 + 码表预设（assets/keymaps.json）
- `voice/VoiceEngine.kt` Vosk 模型下载/加载 + SpeechService 封装
- `data/ChannelMatcher.kt` 口语频道名匹配（中央五/央六/北京新闻/体育频道…）
- `data/ChannelRepository.kt` 频道表（assets/channels.json，181 个频道，来自北京联通 IPTV 官方列表）

## 构建

**已编译好的 APK**：工作区根目录 `IrVoiceZapper-v1.0.0.apk`（debug 签名，直接传到手机安装即可）。

重新编译（本机已验证可用）：
```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew :app:assembleDebug        # 产物 app/build/outputs/apk/debug/app-debug.apk
```
环境要求：JDK 17+（本机 JDK 21 OK）、Android SDK platform 34 + build-tools 34.0.0、Gradle 8.6（wrapper 已配）。

安装到手机：vivo X200 打开「开发者模式 + USB 调试」后 `adb install -r IrVoiceZapper-v1.0.0.apk`，
或直接把 APK 传手机点击安装（需允许安装未知来源）。

3. 首次启动 App 会请求麦克风权限，并下载 Vosk 离线模型（约 40MB，仅一次）。

## 首次真机验证（重要）

### 1. 确认机顶盒是红外遥控
用原装遥控器贴近机顶盒正面按数字键有效，且遥控器上无「蓝牙」标志（有的话此路不通，需换蓝牙方案）。

### 2. 找到有效红外码表（关键步骤）
公开渠道查不到 IP911N 的现成码表，App 内置了 4 组候选（命令码采用广电总局 2024 国标数字键键值 0x1E~0x27）：
进 **码表测试** 页 → 逐个选预设 → 按数字键 → 机顶盒跳台的那个就是有效码表（点它设为当前）。
都不行：用「自定义试码」区换模式/地址逐个试（地址常见 0x00、0x80、0xFE、0xC753、0x527D）；
也可以借一台带红外的手机（小米）用「遥控精灵」学习原装遥控抓码，把抓到的地址/命令填进 keymaps.json。

### 3. 校对频道号
「频道表」页核对几个常用频道（如 CCTV-1=1、北京卫视=21）是否与机顶盒 EPG 一致。
不一致：机顶盒 EPG 里抄出频道号，直接改 `app/src/main/assets/channels.json`（键 no/name）。
若你的机顶盒对个位数频道需要输满三位（001），勾选主页「频道号补零发送」。

### 4. 试语音
按麦克风按钮 → 说「换到中央五」→ 屏幕显示匹配结果 → 自动发码跳台。
多个候选时会列按钮，5 秒不选自动发第一个。

## 已知限制

- 数字键码表未经验证前，切台不生效——第 2 步是全项目成败关键。
- 匹配阈值较宽松（相似度≥0.5），若误匹配率高可在 `ChannelMatcher.match` 调高阈值。
- 未适配机顶盒「输号需确认键」的行为；如有需要可在 keymaps.json 加确认键并在 ZapperLogic 补发。
