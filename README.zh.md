<p align="center"><img src="docs/images/logo.png" width="112" alt="Transcriber 图标"></p>

<h1 align="center">Free Transcriber for Android</h1>

<p align="center"><a href="README.md">English</a> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <a href="README.ru.md">Русский</a> · <b>中文</b> · <a href="README.hi.md">हिन्दी</a></p>

<p align="center">将音频和视频文件转写为文字——离线运行，直接在手机上完成，基于 <a href="https://github.com/ggerganov/whisper.cpp">whisper.cpp</a>。<br>免费、无需账号、无广告，录音不会被上传。</p>

<p align="center"><a href="../../releases/latest"><b>⬇ 下载 APK</b></a></p>

## 目录

- [功能](#features)
- [截图](#screenshots)
- [下载与安装](#download)
- [使用方法](#usage)
- [语言](#languages)
- [后台运行与进度](#background)
- [导出](#export)
- [调试日志](#debug-log)
- [隐私](#privacy)
- [从源代码构建](#building)
- [许可证与第三方软件](#license)

<a name="features"></a>
## 功能

**转写**
- 支持音频和视频文件：mp3、aac/m4a、wav、ogg、flac、mp4、webm、mkv 等
- 完全在设备上运行，使用 OpenAI 的 Whisper 模型（Tiny、Base 或 Small）
- 录音语言有 13 个选项，包括自动识别
- 可选时间戳和粗略的说话人区分（停顿后切换说话人 A/B）
- 长录音按 10 分钟分块处理，内存占用较低

**便捷**
- 进度条显示百分比、已用时间和预计剩余时间
- 在后台和关闭屏幕时继续运行（每次最长 6 小时）
- 取消操作会在几秒内停止——已得到的部分结果仍可保存
- 即使 Android 关闭了应用，上次的结果也会保留
- 界面支持 11 种语言，阿拉伯语和乌尔都语为从右到左显示
- 提供重置所有输入和退出应用的按钮

**导出**
- TXT（UTF-8）和带有真实、可搜索文字层的 PDF

<a name="screenshots"></a>
## 截图

| 转写中 | 结果 | 设置 | 首次启动 |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/zh/1-transcribing.png" width="200" alt="正在转写"> | <img src="docs/images/zh/2-result.png" width="200" alt="转写完成"> | <img src="docs/images/zh/3-settings.png" width="200" alt="带语言列表的设置"> | <img src="docs/images/zh/4-first-start.png" width="200" alt="首次启动时选择语言"> |

<a name="download"></a>
## 下载与安装

1. 从[最新版本](../../releases/latest)下载 `Transcriber-5.0.apk`。
2. 在手机上打开该文件。如果 Android 询问，请允许从此来源安装应用。
3. 系统要求：Android 8.0 或更高版本，64 位 ARM 处理器（arm64-v8a——近几年的手机基本都支持）。

首次启动时，应用以英文打开，并让你选择界面语言。之后可以随时更改。

<a name="usage"></a>
## 使用方法

1. **选择模型**——Tiny（约 75 MB，最快）、Base（约 142 MB，默认）或 Small（约 466 MB，最准确）——然后点按“检查 / 下载模型”。模型只需下载一次，之后应用可离线使用。
2. **选择音频或视频文件。**
3. **选择录音语言**，或保留“自动识别”。可以按需开启时间戳和说话人区分。
4. 点按**转写**。文字会显示在下方，可另存为 `.txt` 或 `.pdf`。
5. **重置输入**会清除文件、选项和结果（模型会保留）。**退出应用**会关闭应用——正在进行的转写可以在后台继续，也可以取消。

提示：Small 的效果明显更好，但所需时间是 Base 的数倍。第一次使用时，Base 是不错的选择。

<a name="languages"></a>
## 语言

**录音语言：**自动识别、德语、法语、英语、卢森堡语（实验性，质量较低）、中文（普通话）、印地语、西班牙语、阿拉伯语（现代标准）、孟加拉语、葡萄牙语、俄语和乌尔都语。Whisper 还能自动识别许多其他语言。

**界面语言：**英语、德语、中文（简体）、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语和乌尔都语——在 ⋮ → 设置 → “界面语言”中更改。

<a name="background"></a>
## 后台运行与进度

转写在前台服务中运行，并显示一条通知，其中包含进度、剩余时间和取消按钮。切换到其他应用或关闭屏幕后，转写仍会继续。Android 15 及更高版本将此类工作限制为每次 6 小时；达到上限时，应用会正常停止并保留部分结果。如果手机仍然停止应用，请使用应用中的“排除电池优化”。

<a name="export"></a>
## 导出

- **TXT：**带 BOM 的 UTF-8，任何地方都能读取。
- **PDF（拉丁字母）：**使用标准字体 Helvetica 写入，因此在任何 PDF 阅读器中都能正确搜索、复制和重排文字。
- **PDF（其他文字，如中文、印地语、阿拉伯语、俄语）：**使用手机的系统字体排版，字形组合正确，从右到左的段落也能正确显示。如需进一步处理，TXT 文件是最可靠的格式。

<a name="debug-log"></a>
## 调试日志

为了排查问题，应用可以把详细日志写成 `.txt` 文件：

- 首次启动后的前 24 小时内启用，之后只在每次启动应用后的设定时段内启用（默认 1 分钟，最长可设为“永久”）；
- ⋮ 菜单中的“立即启用日志”会一直开启，直到你将其关闭；
- 在 ⋮ → 调试日志中查看、分享或保存日志；超过 30 天的日志会被自动删除。

日志以英文写入，包含文件名、步骤、时间、设备型号和错误——绝不包含录音内容。除非你分享，否则日志只保存在设备上。

<a name="privacy"></a>
## 隐私

- 录音**只在设备上**处理，不会上传任何内容。
- 只在下载所选模型时使用一次网络，模型来自 Hugging Face（[ggerganov/whisper.cpp](https://huggingface.co/ggerganov/whisper.cpp)）。
- 无账号、无统计分析、无广告。应用数据不会包含在 Android 备份中。

<a name="building"></a>
## 从源代码构建

要求：JDK 17+、Android SDK Platform 35 及 Build-Tools 35.0.0、NDK 26.3.11579264、CMake 3.22.1。

```sh
./gradlew assembleRelease                              # 未签名的 APK
./gradlew assembleRelease -PsigningDir=/path/to/keys   # 已签名的 APK
./gradlew testReleaseUnitTest                          # 测试（Robolectric）
```

进行签名构建时，`-PsigningDir` 指定的文件夹中必须包含 `github-signing.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）以及其中指定的密钥库文件。

界面文字位于 `tools/strings_data.py`；修改后运行 `python3 tools/gen_strings.py`。本 README 中的截图由 `./gradlew testReleaseUnitTest -PreadmeScreenshots=true` 生成。

**校验 APK：**发布说明中列出了 APK 的 SHA-256 校验和以及签名证书的指纹（SHA-256 `96:93:71:19:FC:2E:2C:CF:85:68:DC:B6:89:82:28:0A:84:9C:10:12:A4:E1:BB:84:D1:61:0F:D2:76:A6:02:40`）。

<a name="license"></a>
## 许可证与第三方软件

本应用基于 [MIT 许可证](LICENSE)发布。

应用包含 [whisper.cpp](https://github.com/ggerganov/whisper.cpp) 1.5.4（MIT）。Whisper 模型（MIT，OpenAI）不包含在应用中，由用户自行下载。其他库：AndroidX、Material Components、Kotlin 协程（Apache 2.0）。详情见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
