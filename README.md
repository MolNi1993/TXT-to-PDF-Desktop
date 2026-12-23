<p align="center">
  <img src="docs/icon.png" width="112" alt="TXT to PDF Desktop app icon">
</p>

<h1 align="center">TXT to PDF Desktop</h1>

<p align="center">
  <b>Converts text files to PDF completely offline</b><br>
  Windows and Linux · Single files or whole folders · 11 languages · No internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Windows 10 and 11" src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4">
  <img alt="Linux 64-bit" src="https://img.shields.io/badge/Linux-x64-FCC624">
  <a href="../../releases/latest"><img alt="Version 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="No internet required" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TXT to PDF Desktop turns plain text files into neat A4 PDFs – one file, many files or a whole folder at once. Everything happens on your own computer. The text in the PDFs stays searchable and can be copied, and every writing system works, from German umlauts to Arabic, Hindi and Chinese.

**Download:** the files are on the [Releases page](../../releases/latest). Requires 64-bit Windows 10 or 11, or a 64-bit Linux distribution. Java is included and does not have to be installed.

<p align="center">
  <img src="docs/screenshots/1-files.png" width="24%" alt="Selected folder with five text files">
  <img src="docs/screenshots/2-progress.png" width="24%" alt="Conversion with progress bar and remaining time">
  <img src="docs/screenshots/3-result-dark.png" width="24%" alt="Result in dark mode">
  <img src="docs/screenshots/4-settings.png" width="24%" alt="Settings with language and debug log">
</p>

## Features

- **Single files or a whole folder:** pick them in the usual file dialog of your system, or drag them into the window.
- **Output where you want it:** next to the text files by default, or in a folder of your choice.
- **Progress** with percentage, elapsed and remaining time, also in the Windows taskbar. A conversion can be cancelled at any time.
- **Fast:** a text file of 30 MB (more than 9,000 pages) takes a few seconds.
- **All writing systems,** including right-to-left scripts, combined characters and emoji.
- **Reads older files too:** UTF-8, UTF-16 and the classic Windows code pages are recognised automatically.
- **Careful with your files:** an existing PDF is only replaced once the new one is complete. Files with the same name in one run never overwrite each other.
- **11 interface languages:** German, English, Mandarin, Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian and Urdu.
- **Light and dark mode** following your system.

## Installation

| File | For |
|---|---|
| `TXT-to-PDF-Desktop-v1.0-windows-x64-setup.exe` | Windows, installer (no administrator rights needed) |
| `TXT-to-PDF-Desktop-v1.0-windows-x64-portable.zip` | Windows, unpack and start `TXT-to-PDF-Desktop.exe` |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.deb` | Debian, Ubuntu, Linux Mint and related distributions |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.tar.xz` | All other Linux distributions |

**Windows.** Run the installer, or unpack the portable ZIP and start `TXT-to-PDF-Desktop.exe`. The files are not signed with a paid certificate, so Windows may show “Windows protected your PC” the first time. Choose **More info → Run anyway** to continue.

**Debian, Ubuntu, Linux Mint:**

```
sudo apt install ./TXT-to-PDF-Desktop-v1.0-linux-x64.deb
```

**Other Linux distributions:** unpack the `.tar.xz` and start `bin/txt-to-pdf-desktop`. The script `./add-to-menu.sh` adds the program to the application menu.

Characters that are not Latin, Greek or Cyrillic are taken from the fonts of your computer. Windows brings everything needed. On Linux, install the Noto fonts if some characters appear as empty boxes, for example with `sudo apt install fonts-noto-core fonts-noto-cjk`.

## The PDFs

A4 pages with a margin of 1.5 cm, a monospace font in 11 pt and up to 77 characters per line. Longer lines are wrapped between words, tabs become four spaces, and empty lines and indentation are kept.

## Privacy

The program never connects to the internet. It stores its settings and an optional debug log only on your computer:

| | Windows | Linux |
|---|---|---|
| Settings | `%APPDATA%\TXT to PDF Desktop` | `~/.config/txt-to-pdf-desktop` |
| Debug log | `%LOCALAPPDATA%\TXT to PDF Desktop\logs` | `~/.local/state/txt-to-pdf-desktop/logs` |

The log is active for 24 hours after the first start and after that only for the first minute of every start. The time can be changed in the settings. Your user name is removed from paths in the log.

## Build it yourself

You need JDK 21. The program is written in Kotlin with Compose Multiplatform.

```
./gradlew run                    # start (Windows: gradlew.bat run)
./gradlew test                   # automated tests
./gradlew createDistributable    # program folder in build/compose/binaries
```

`packaging/build-release.sh` builds all four release files for Windows and Linux on a Linux computer.

## License

[Apache License 2.0](LICENSE). Bundled software and fonts of other authors are listed in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
