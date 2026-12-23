<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von TXT to PDF Desktop">
</p>

<h1 align="center">TXT to PDF Desktop</h1>

<p align="center">
  <b>Wandelt Textdateien vollständig offline in PDF um</b><br>
  Windows und Linux · Einzelne Dateien oder ganze Ordner · 11 Sprachen · Kein Internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="Lizenz: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Windows 10 und 11" src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4">
  <img alt="Linux 64 Bit" src="https://img.shields.io/badge/Linux-x64-FCC624">
  <a href="../../releases/latest"><img alt="Version 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="Kein Internet nötig" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TXT to PDF Desktop macht aus einfachen Textdateien ordentliche A4-PDFs: aus einer Datei, aus vielen oder gleich aus einem ganzen Ordner. Alles geschieht auf dem eigenen Computer. Der Text in den PDFs bleibt durchsuchbar und kopierbar, und jedes Schriftsystem funktioniert, von deutschen Umlauten bis zu Arabisch, Hindi und Chinesisch.

**Download:** Die Dateien liegen auf der [Release-Seite](../../releases/latest). Benötigt werden Windows 10 oder 11 (64 Bit) oder eine 64-Bit-Linux-Distribution. Java ist enthalten und muss nicht installiert werden.

<p align="center">
  <img src="docs/screenshots/1-files.png" width="24%" alt="Ausgewählter Ordner mit fünf Textdateien">
  <img src="docs/screenshots/2-progress.png" width="24%" alt="Umwandlung mit Fortschrittsleiste und Restzeit">
  <img src="docs/screenshots/3-result-dark.png" width="24%" alt="Ergebnis im Dunkelmodus">
  <img src="docs/screenshots/4-settings.png" width="24%" alt="Einstellungen mit Sprache und Debug-Protokoll">
</p>

## Funktionen

- **Einzelne Dateien oder ein ganzer Ordner:** im gewohnten Dateidialog des Systems auswählen oder in das Fenster ziehen.
- **Ausgabe am gewünschten Ort:** standardmäßig neben den Textdateien, sonst in einem frei gewählten Ordner.
- **Fortschritt** mit Prozent, vergangener Zeit und Restzeit, auch in der Windows-Taskleiste. Eine Umwandlung lässt sich jederzeit abbrechen.
- **Schnell:** Eine Textdatei mit 30 MB (über 9.000 Seiten) dauert wenige Sekunden.
- **Alle Schriftsysteme,** auch von rechts nach links geschriebene, zusammengesetzte Zeichen und Emojis.
- **Liest auch ältere Dateien:** UTF-8, UTF-16 und die klassischen Windows-Zeichensätze werden automatisch erkannt.
- **Vorsichtig mit den Dateien:** Eine vorhandene PDF wird erst ersetzt, wenn die neue fertig ist. Gleichnamige Dateien eines Durchgangs überschreiben sich nie gegenseitig.
- **11 Oberflächensprachen:** Deutsch, Englisch, Mandarin, Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch und Urdu.
- **Heller und dunkler Modus** nach der Einstellung des Systems.

## Installation

| Datei | Für |
|---|---|
| `TXT-to-PDF-Desktop-v1.0-windows-x64-setup.exe` | Windows, Installationsprogramm (keine Administratorrechte nötig) |
| `TXT-to-PDF-Desktop-v1.0-windows-x64-portable.zip` | Windows, entpacken und `TXT-to-PDF-Desktop.exe` starten |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.deb` | Debian, Ubuntu, Linux Mint und verwandte Distributionen |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.tar.xz` | Alle anderen Linux-Distributionen |

**Windows.** Das Installationsprogramm starten oder die portable ZIP entpacken und `TXT-to-PDF-Desktop.exe` starten. Die Dateien sind nicht mit einem kostenpflichtigen Zertifikat signiert. Deshalb kann Windows beim ersten Mal „Der Computer wurde durch Windows geschützt“ anzeigen. Weiter geht es mit **Weitere Informationen → Trotzdem ausführen**.

**Debian, Ubuntu, Linux Mint:**

```
sudo apt install ./TXT-to-PDF-Desktop-v1.0-linux-x64.deb
```

**Andere Linux-Distributionen:** die `.tar.xz` entpacken und `bin/txt-to-pdf-desktop` starten. Das Skript `./add-to-menu.sh` fügt das Programm dem Anwendungsmenü hinzu.

Zeichen, die nicht lateinisch, griechisch oder kyrillisch sind, stammen aus den Schriften des Computers. Windows bringt alles Nötige mit. Erscheinen unter Linux leere Kästchen, fehlen die Noto-Schriften. Sie lassen sich zum Beispiel mit `sudo apt install fonts-noto-core fonts-noto-cjk` installieren.

## Die PDFs

A4-Seiten mit 1,5 cm Rand, eine Festbreitenschrift in 11 pt und bis zu 77 Zeichen pro Zeile. Längere Zeilen werden zwischen den Wörtern umbrochen, Tabulatoren werden zu vier Leerzeichen, Leerzeilen und Einrückungen bleiben erhalten.

## Datenschutz

Das Programm verbindet sich nie mit dem Internet. Einstellungen und ein optionales Debug-Protokoll liegen nur auf dem eigenen Computer:

| | Windows | Linux |
|---|---|---|
| Einstellungen | `%APPDATA%\TXT to PDF Desktop` | `~/.config/txt-to-pdf-desktop` |
| Debug-Protokoll | `%LOCALAPPDATA%\TXT to PDF Desktop\logs` | `~/.local/state/txt-to-pdf-desktop/logs` |

Das Protokoll ist nach dem ersten Start 24 Stunden lang aktiv, danach nur in der ersten Minute nach jedem Start. Die Dauer lässt sich in den Einstellungen ändern. Der Benutzername wird aus den Pfaden im Protokoll entfernt.

## Selbst bauen

Benötigt wird JDK 21. Das Programm ist in Kotlin mit Compose Multiplatform geschrieben.

```
./gradlew run                    # starten (Windows: gradlew.bat run)
./gradlew test                   # automatische Tests
./gradlew createDistributable    # Programmordner in build/compose/binaries
```

`packaging/build-release.sh` baut auf einem Linux-Computer alle vier Release-Dateien für Windows und Linux.

## Lizenz

[Apache License 2.0](LICENSE). Enthaltene Software und Schriften anderer Urheber stehen in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
