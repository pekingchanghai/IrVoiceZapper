# 语音换台 · IrVoiceZapper

对着手机说一句「换到中央五」「切到北京新闻」，手机红外口直接给机顶盒发数字键红外码，**机顶盒自动跳到目标频道**。

- 完全**离线**的语音识别（Vosk 中文小模型，本机运行，无云端、无 API Key）
- 内置**北京联通 IPTV 频道表**（181 个频道，频道号与机顶盒 EPG 一致，数据源自社区持续同步的官方列表）
- 口语化频道名匹配：「中央五」「央视5加」「央六」「北京新闻」「卡酷少儿」都能认
- 红外 NEC 编码器（标准 NEC / 扩展 NEC / NEC2）+ 码表试发测试页

- 版本：**v1.0.0**（versionCode 1，debug 签名）
- 安装包：`IrVoiceZapper-v1.0.0.apk`（约 38 MB，Android 7.0 及以上）
- 下载地址（GitHub Releases）：<https://github.com/pekingchanghai/IrVoiceZapper/releases/latest>
- 源代码：`IrVoiceZapper/`（Kotlin，compileSdk 34，minSdk 24，AGP 8.3.2 / Gradle 8.6）
- 应用名：语音换台　包名：`com.example.irzapper`
- 开源许可：[MIT License](LICENSE)

[![Android CI](https://github.com/pekingchanghai/IrVoiceZapper/actions/workflows/android.yml/badge.svg)](https://github.com/pekingchanghai/IrVoiceZapper/actions/workflows/android.yml)

> ⚠️ **当前状态说明（v1.0.0）**：语音识别、频道匹配、红外编码、频道表均已完成并编译通过；但**红外码表尚未在真机上验证**——公开渠道查不到海信 IP911N 机顶盒的现成码表，App 内置了 4 组候选预设（命令码采用广电总局《机顶盒通用遥控技术要求和测量方法》的数字键键值 0x1E~0x27），需要用户在「码表测试」页逐个试发，找到有效的那组后设为主码表，切台才会生效。

## 功能与流程

```
麦克风 → Vosk 离线识别(本机) → 文本归一化/别名匹配 → 频道号
      → 拆数字键序列(250ms 间隔) → NEC 编码 → ConsumerIrManager.transmit(38kHz) → 机顶盒跳台
```

| 页面 | 说明 |
| --- | --- |
| 主页 | 麦克风开关、识别文本、候选频道按钮（多候选时 5 秒自动发第一个）、手动输频道号/名称、补零发送开关 |
| 码表测试 | 选预设码表 → 按数字键试发 → 有效则设为当前；也可自定义模式（std/ext/nec2）+ 地址逐个试码 |
| 频道表 | 搜索/浏览 181 个频道，点选直接发台 |

## 构建

```bash
cd IrVoiceZapper
export ANDROID_HOME=$HOME/Android/Sdk     # 需 Android SDK platform 34 + build-tools 34.0.0
./gradlew :app:assembleDebug             # 产物 app/build/outputs/apk/debug/app-debug.apk
```

环境：JDK 17+（本机 JDK 21 验证可用）。CI 见 `.github/workflows/android.yml`。

## 源码结构

```
IrVoiceZapper/
├── app/src/main/
│   ├── java/com/example/irzapper/
│   │   ├── MainActivity.kt          主页：语音/手动/候选频道/发码调度
│   │   ├── TestKeyActivity.kt       码表测试页
│   │   ├── ChannelsActivity.kt      频道表搜索页
│   │   ├── ir/NecEncoder.kt         NEC/扩展NEC/NEC2 波形编码
│   │   ├── ir/IrTransmitter.kt      红外发射封装 + 码表预设加载
│   │   ├── data/ChannelRepository.kt 频道表加载
│   │   ├── data/ChannelMatcher.kt   口语频道名匹配（别名 + Levenshtein）
│   │   └── voice/VoiceEngine.kt     Vosk 离线模型下载/加载/识别封装
│   ├── assets/channels.json         内置频道表（181 个频道）
│   ├── assets/keymaps.json          红外码候选预设
│   └── res/...                      布局与主题
├── data/                            数据源：iptv.m3u + 解析后的 channels.json
└── gradle/ gradlew ...              构建脚本
```

## 首次使用（真机验证步骤）

1. **确认机顶盒是红外遥控**：原装遥控器贴近机顶盒按数字键有效且遥控器上无「蓝牙」标志（若是蓝牙遥控器则此方案不适用）。
2. **找有效红外码表**：打开 App →「码表测试」→ 逐个选预设码表 → 按数字键 → 哪个能让机顶盒跳台就点它设为当前。都不行就用下方「自定义试码」（常见地址 0x00、0x80、0xFE、0xC753、0x527D），或借助带红外的手机 +「遥控精灵」学习原装遥控抓码后修改 `assets/keymaps.json`。
3. **校对频道号**：在「频道表」页核对常用频道（CCTV-1=1、北京卫视=21……）与机顶盒 EPG 是否一致；不一致直接改 `assets/channels.json` 的 `no`/`name` 重新编译。个位数频道需要输满三位时，勾选主页「频道号补零发送」。
4. **试语音**：按麦克风 → 说「换到中央五」→ 自动匹配并发码。首次启动会申请麦克风权限，并下载一次 Vosk 中文模型（约 40 MB，来自 alphacephei.com，之后断网可用）。

## 已知限制

- 红外码表未验证前切台不生效（见顶部状态说明）。
- 未适配「输号后需按确认键」的机顶盒行为。
- 匹配阈值较宽松（相似度 ≥ 0.5），误匹配率高时可在 `ChannelMatcher.match` 调高阈值。

## 免责声明

本项目仅供个人学习与自用，与海信、中国联通、北京 IPTV 均无关联。频道表数据来自公开社区维护的 [islercn/BeiJing-Unicom-IPTV-List](https://github.com/islercn/BeiJing-Unicom-IPTV-List)，版权归各自所有者。
