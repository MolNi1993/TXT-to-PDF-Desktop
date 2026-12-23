<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l'application TXT to PDF Desktop">
</p>

<h1 align="center">TXT to PDF Desktop</h1>

<p align="center">
  <b>Convertit des fichiers texte en PDF, entièrement hors ligne</b><br>
  Windows et Linux · Fichiers individuels ou dossiers entiers · 11 langues · Sans internet
</p>

<p align="center">
  <a href="LICENSE"><img alt="Licence : Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Windows 10 et 11" src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D4">
  <img alt="Linux 64 bits" src="https://img.shields.io/badge/Linux-x64-FCC624">
  <a href="../../releases/latest"><img alt="Version 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="Internet non requis" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

TXT to PDF Desktop transforme de simples fichiers texte en PDF A4 soignés : un fichier, plusieurs fichiers ou un dossier entier en une fois. Tout se passe sur votre ordinateur. Le texte des PDF reste consultable par recherche et peut être copié, et tous les systèmes d'écriture fonctionnent, des accents français à l'arabe, au hindi et au chinois.

**Téléchargement :** les fichiers se trouvent sur la [page des versions](../../releases/latest). Il faut Windows 10 ou 11 en 64 bits, ou une distribution Linux 64 bits. Java est inclus et n'a pas besoin d'être installé.

<p align="center">
  <img src="docs/screenshots/1-files.png" width="24%" alt="Dossier sélectionné avec cinq fichiers texte">
  <img src="docs/screenshots/2-progress.png" width="24%" alt="Conversion avec barre de progression et temps restant">
  <img src="docs/screenshots/3-result-dark.png" width="24%" alt="Résultat en mode sombre">
  <img src="docs/screenshots/4-settings.png" width="24%" alt="Paramètres avec langue et journal de débogage">
</p>

## Fonctions

- **Fichiers individuels ou dossier entier :** choisissez-les dans la boîte de dialogue habituelle de votre système ou glissez-les dans la fenêtre.
- **Destination au choix :** à côté des fichiers texte par défaut, ou dans le dossier que vous indiquez.
- **Progression** avec pourcentage, temps écoulé et temps restant, également dans la barre des tâches de Windows. Une conversion peut être annulée à tout moment.
- **Rapide :** un fichier texte de 30 Mo (plus de 9 000 pages) ne prend que quelques secondes.
- **Tous les systèmes d'écriture,** y compris de droite à gauche, les caractères combinés et les émojis.
- **Lit aussi les anciens fichiers :** UTF-8, UTF-16 et les pages de codes classiques de Windows sont reconnus automatiquement.
- **Prudent avec vos fichiers :** un PDF existant n'est remplacé qu'une fois le nouveau terminé. Des fichiers de même nom ne s'écrasent jamais entre eux lors d'une même conversion.
- **11 langues d'interface :** allemand, anglais, mandarin, hindi, espagnol, français, arabe, bengali, portugais, russe et ourdou.
- **Mode clair ou sombre** selon le réglage du système.

## Installation

| Fichier | Pour |
|---|---|
| `TXT-to-PDF-Desktop-v1.0-windows-x64-setup.exe` | Windows, programme d'installation (sans droits d'administrateur) |
| `TXT-to-PDF-Desktop-v1.0-windows-x64-portable.zip` | Windows, décompresser puis lancer `TXT-to-PDF-Desktop.exe` |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.deb` | Debian, Ubuntu, Linux Mint et distributions apparentées |
| `TXT-to-PDF-Desktop-v1.0-linux-x64.tar.xz` | Toutes les autres distributions Linux |

**Windows.** Lancez le programme d'installation, ou décompressez le ZIP portable et lancez `TXT-to-PDF-Desktop.exe`. Les fichiers ne sont pas signés avec un certificat payant. Windows peut donc afficher « Windows a protégé votre ordinateur » la première fois. Choisissez **Informations complémentaires → Exécuter quand même** pour continuer.

**Debian, Ubuntu, Linux Mint :**

```
sudo apt install ./TXT-to-PDF-Desktop-v1.0-linux-x64.deb
```

**Autres distributions Linux :** décompressez le `.tar.xz` et lancez `bin/txt-to-pdf-desktop`. Le script `./add-to-menu.sh` ajoute le programme au menu des applications.

Les caractères autres que latins, grecs ou cyrilliques proviennent des polices de votre ordinateur. Windows contient tout le nécessaire. Sous Linux, installez les polices Noto si des cases vides apparaissent, par exemple avec `sudo apt install fonts-noto-core fonts-noto-cjk`.

## Les PDF

Pages A4 avec une marge de 1,5 cm, une police à chasse fixe de 11 pt et jusqu'à 77 caractères par ligne. Les lignes plus longues sont coupées entre les mots, les tabulations deviennent quatre espaces, les lignes vides et les retraits sont conservés.

## Confidentialité

Le programme ne se connecte jamais à internet. Ses paramètres et un journal de débogage facultatif restent sur votre ordinateur :

| | Windows | Linux |
|---|---|---|
| Paramètres | `%APPDATA%\TXT to PDF Desktop` | `~/.config/txt-to-pdf-desktop` |
| Journal | `%LOCALAPPDATA%\TXT to PDF Desktop\logs` | `~/.local/state/txt-to-pdf-desktop/logs` |

Le journal est actif pendant 24 heures après le premier démarrage, puis seulement pendant la première minute de chaque démarrage. Cette durée se règle dans les paramètres. Votre nom d'utilisateur est retiré des chemins du journal.

## Compiler soi-même

Il faut JDK 21. Le programme est écrit en Kotlin avec Compose Multiplatform.

```
./gradlew run                    # lancer (Windows : gradlew.bat run)
./gradlew test                   # tests automatiques
./gradlew createDistributable    # dossier du programme dans build/compose/binaries
```

`packaging/build-release.sh` crée les quatre fichiers de version pour Windows et Linux sur un ordinateur Linux.

## Licence

[Apache License 2.0](LICENSE). Les logiciels et polices d'autres auteurs sont énumérés dans [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
