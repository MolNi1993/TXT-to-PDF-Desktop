<p align="center">
  <img src="docs/icon.png" width="112" alt="TXT to PDF Desktop 应用图标">
</p>

<h1 align="center">TXT to PDF Desktop</h1>

<p align="center">
  <b>完全离线地将文本文件转换为 PDF</b><br>
  Windows 和 Linux · 单个文件或整个文件夹 · 11 种语言 · 无需联网
</p>

<p align="center">
  <a href="LICENSE"><img alt="许可证：Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Windows 10 和 11" src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4">
  <img alt="64 位 Linux" src="https://img.shields.io/badge/Linux-x64-FCC624">
  <a href="../../releases/latest"><img alt="版本 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="无需联网" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TXT to PDF Desktop 将普通文本文件转换为整洁的 A4 PDF，可以一次处理一个文件、多个文件或整个文件夹。所有操作都在您自己的电脑上完成。PDF 中的文字可以搜索和复制，并支持所有文字系统，包括中文、阿拉伯文和印地文。

**下载：** 文件位于[发布页面](../../releases/latest)。需要 64 位的 Windows 10 或 11，或 64 位的 Linux 发行版。已内置 Java，无需另行安装。

<p align="center">
  <img src="docs/screenshots/1-files.png" width="24%" alt="已选择包含五个文本文件的文件夹">
  <img src="docs/screenshots/2-progress.png" width="24%" alt="带进度条和剩余时间的转换过程">
  <img src="docs/screenshots/3-result-dark.png" width="24%" alt="深色模式下的结果">
  <img src="docs/screenshots/4-settings.png" width="24%" alt="包含语言和调试日志的设置">
</p>

## 功能

- **单个文件或整个文件夹：** 在系统常用的文件对话框中选择，或直接拖入窗口。
- **自由选择保存位置：** 默认保存在文本文件旁边，也可以选择其他文件夹。
- **进度显示：** 百分比、已用时间和剩余时间，Windows 任务栏中也会显示。转换可以随时取消。
- **速度快：** 30 MB 的文本文件（超过 9000 页）只需几秒钟。
- **支持所有文字系统，** 包括从右到左的文字、组合字符和表情符号。
- **也能读取旧文件：** 自动识别 UTF-8、UTF-16 和传统的 Windows 编码。
- **谨慎处理您的文件：** 只有在新 PDF 完成后才会替换已有的 PDF。同一次转换中的同名文件不会互相覆盖。
- **11 种界面语言：** 德语、英语、中文、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语和乌尔都语。
- **浅色和深色模式** 跟随系统设置。

## 安装

| 文件 | 适用于 |
|---|---|
| `TXT-to-PDF-Desktop-v1.0-windows-x64-setup.exe` | Windows，安装程序（不需要管理员权限） |
| `TXT-to-PDF-Desktop-v1.0-windows-x64-portable.zip` | Windows，解压后启动 `TXT-to-PDF-Desktop.exe` |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.deb` | Debian、Ubuntu、Linux Mint 及相关发行版 |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.tar.xz` | 所有其他 Linux 发行版 |

**Windows。** 运行安装程序，或解压便携版 ZIP 并启动 `TXT-to-PDF-Desktop.exe`。这些文件没有使用付费证书签名，因此 Windows 第一次可能会显示“Windows 已保护你的电脑”。选择 **更多信息 → 仍要运行** 即可继续。

**Debian、Ubuntu、Linux Mint：**

```
sudo apt install ./TXT-to-PDF-Desktop-v1.0-linux-x64.deb
```

**其他 Linux 发行版：** 解压 `.tar.xz` 并启动 `bin/txt-to-pdf-desktop`。脚本 `./add-to-menu.sh` 会将程序添加到应用菜单。

拉丁文、希腊文和西里尔文以外的字符使用您电脑上的字体。Windows 已包含所需的全部字体。如果在 Linux 上出现空白方框，请安装 Noto 字体，例如 `sudo apt install fonts-noto-core fonts-noto-cjk`。

## 生成的 PDF

A4 页面，页边距 1.5 厘米，11 磅等宽字体，每行最多 77 个字符（汉字约占两个字符的宽度）。较长的行会自动换行，制表符变为四个空格，空行和缩进保持不变。

## 隐私

本程序从不连接互联网。设置和可选的调试日志只保存在您的电脑上：

| | Windows | Linux |
|---|---|---|
| 设置 | `%APPDATA%\TXT to PDF Desktop` | `~/.config/txt-to-pdf-desktop` |
| 调试日志 | `%LOCALAPPDATA%\TXT to PDF Desktop\logs` | `~/.local/state/txt-to-pdf-desktop/logs` |

首次启动后的 24 小时内会记录日志，之后只在每次启动后的第一分钟内记录。时长可以在设置中更改。日志中的路径不包含您的用户名。

## 自行构建

需要 JDK 21。本程序使用 Kotlin 和 Compose Multiplatform 编写。

```
./gradlew run                    # 启动（Windows：gradlew.bat run）
./gradlew test                   # 自动测试
./gradlew createDistributable    # 程序文件夹位于 build/compose/binaries
```

`packaging/build-release.sh` 可在 Linux 电脑上构建适用于 Windows 和 Linux 的全部四个发布文件。

## 许可证

[Apache License 2.0](LICENSE)。其他作者的软件和字体列在 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) 中。
