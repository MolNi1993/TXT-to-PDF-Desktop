#!/usr/bin/env bash
# Builds all release files for Windows and Linux on a 64-bit Linux computer:
#
#   release/TXT-to-PDF-Desktop-v<version>-windows-x64-setup.exe
#   release/TXT-to-PDF-Desktop-v<version>-windows-x64-portable.zip
#   release/TXT-to-PDF-Desktop-v<version>-linux-x64.deb
#   release/TXT-to-PDF-Desktop-v<version>-linux-x64.tar.xz
#
# Needed: JDK 21 (to run Gradle), curl, unzip, zip, dpkg-deb, makensis (NSIS), Node.js with npm
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT=$PWD
VERSION=$(sed -n 's/^version = "\(.*\)"$/\1/p' build.gradle.kts)
NAME=TXT-to-PDF-Desktop
ID=txt-to-pdf-desktop
WORK=$ROOT/build/release-work
CACHE=$ROOT/build/release-cache
OUT=$ROOT/release

# Java runtime that is shipped with the program (Eclipse Temurin)
JDK=jdk-21.0.13.1+2
JDK_WINDOWS_SHA256=bbebea1469996b276683c9299c227b294f85c847039c82633218186a4ad4fbf2
JDK_LINUX_SHA256=bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e
MODULES=java.base,java.desktop,java.instrument,java.logging,jdk.charsets,jdk.localedata,jdk.net,jdk.security.auth,jdk.unsupported
LOCALES=en,de,zh,hi,es,fr,ar,bn,pt,ru,ur # the languages of the user interface

rm -rf "$WORK" "$OUT"
mkdir -p "$WORK" "$CACHE" "$OUT"

download_jdk() { # system, file, checksum
    local file=$CACHE/$2
    if [ ! -f "$file" ]; then
        curl -fL --retry 3 -o "$file.part" \
            "https://api.adoptium.net/v3/binary/version/${JDK/+/%2B}/$1/x64/jdk/hotspot/normal/eclipse"
        mv "$file.part" "$file"
    fi
    echo "$3  $file" | sha256sum --check --quiet
}

echo "== Java runtimes"
download_jdk windows "$JDK-windows.zip" "$JDK_WINDOWS_SHA256"
download_jdk linux "$JDK-linux.tar.gz" "$JDK_LINUX_SHA256"
mkdir "$WORK/jdk-windows" "$WORK/jdk-linux"
unzip -q "$CACHE/$JDK-windows.zip" -d "$WORK/jdk-windows"
tar -xzf "$CACHE/$JDK-linux.tar.gz" -C "$WORK/jdk-linux"
JDK_WINDOWS=$WORK/jdk-windows/$JDK
JDK_LINUX=$WORK/jdk-linux/$JDK

link_runtime() { # jmods, modules, target, further options
    local jmods=$1 modules=$2 target=$3
    shift 3
    "$JDK_LINUX/bin/jlink" --module-path "$jmods" --add-modules "$modules" --output "$target" \
        --strip-java-debug-attributes --no-header-files --no-man-pages --compress zip-0 \
        --include-locales "$LOCALES" "$@"
    rm -f "$target"/lib/*.lib # only needed by compilers
}
link_runtime "$JDK_WINDOWS/jmods" "$MODULES,jdk.accessibility" "$WORK/runtime-windows" --strip-native-commands
link_runtime "$JDK_LINUX/jmods" "$MODULES" "$WORK/runtime-linux" --generate-cds-archive
rm -r "$WORK/runtime-linux/bin" # java, keytool ... are not needed

echo "== Program"
./gradlew --console=plain ${GRADLE_OPTIONS:-} test releaseLibs
LIBS=$ROOT/build/release-libs
mkdir "$WORK/natives"
unzip -q "$LIBS"/org.jetbrains.skiko-skiko-awt-runtime-all-*.jar -d "$WORK/natives"
unzip -q -j "$LIBS"/net.java.dev.jna-jna-[0-9]*.jar com/sun/jna/win32-x86-64/jnidispatch.dll -d "$WORK/natives"

copy_libs() { # target: everything except the native libraries of all systems
    mkdir -p "$1"
    cp "$LIBS"/*.jar "$1"
    rm "$1"/org.jetbrains.skiko-skiko-awt-runtime-all-*.jar
}

add_documents() { # target
    cp LICENSE NOTICE THIRD-PARTY-NOTICES.md "$1"
}

echo "== Windows"
WIN=$WORK/windows/$NAME
mkdir -p "$WIN"
copy_libs "$WIN/app"
cp "$WORK/natives/skiko-windows-x64.dll" "$WORK/natives/icudtl.dat" "$WORK/natives/jnidispatch.dll" "$WIN/app"
cp -rL "$WORK/runtime-windows" "$WIN/runtime"
add_documents "$WIN"
{
    echo "[Application]"
    (cd "$WIN/app" && printf 'app.classpath=$APPDIR\\%s\n' app.jar $(ls ./*.jar | sed 's|^\./||' | grep -v '^app\.jar$'))
    echo "app.mainclass=app.txttopdf.MainKt"
    echo
    echo "[JavaOptions]"
    echo 'java-options=-Dskiko.library.path=$APPDIR'
    echo 'java-options=-Djna.boot.library.path=$APPDIR'
    echo 'java-options=-Djna.nounpack=true'
} | sed 's/$/\r/' > "$WIN/app/$NAME.cfg"
# The start program comes from the JDK (jpackage) and gets our icon and version
"$JDK_LINUX/bin/jmod" extract --dir "$WORK/jpackage-windows" "$JDK_WINDOWS/jmods/jdk.jpackage.jmod"
(cd packaging/windows && npm ci --silent --no-audit --no-fund)
node packaging/windows/set-resources.mjs \
    "$WORK/jpackage-windows/classes/jdk/jpackage/internal/resources/jpackageapplauncherw.exe" \
    "$WIN/$NAME.exe" packaging/windows/icon.ico "$VERSION"

(cd "$WORK/windows" && zip -q -r -9 "$OUT/$NAME-v$VERSION-windows-x64-portable.zip" "$NAME")
makensis -V2 -INPUTCHARSET UTF8 -DVERSION="$VERSION" -DSOURCE="$WIN" -DICON="$ROOT/packaging/windows/icon.ico" \
    -DSIDEIMAGE="$ROOT/packaging/windows/installer-side.bmp" \
    -DOUTPUT="$OUT/$NAME-v$VERSION-windows-x64-setup.exe" packaging/windows/installer.nsi

echo "== Linux"
copy_libs "$WORK/linux-input"
cp "$WORK/natives/libskiko-linux-x64.so" "$WORK/linux-input"
"$JDK_LINUX/bin/jpackage" --type app-image --name "$ID" --app-version "$VERSION" --dest "$WORK/linux" \
    --runtime-image "$WORK/runtime-linux" --input "$WORK/linux-input" --main-jar app.jar \
    --main-class app.txttopdf.MainKt --icon packaging/linux/icon.png \
    --java-options '-Dskiko.library.path=$APPDIR' \
    --java-options '--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED'
LINUX=$WORK/linux/$ID
add_documents "$LINUX"

DEB=$WORK/deb
mkdir -p "$DEB/DEBIAN" "$DEB/opt" "$DEB/usr/bin" "$DEB/usr/share/applications" "$DEB/usr/share/doc/$ID" \
    "$DEB/usr/share/icons/hicolor/512x512/apps" "$DEB/usr/share/icons/hicolor/scalable/apps"
cp -r "$LINUX" "$DEB/opt/$ID"
ln -s "/opt/$ID/bin/$ID" "$DEB/usr/bin/$ID"
sed "s|@EXEC@|$ID|; s|@ICON@|$ID|" packaging/linux/$ID.desktop.in > "$DEB/usr/share/applications/$ID.desktop"
cp packaging/linux/icon.png "$DEB/usr/share/icons/hicolor/512x512/apps/$ID.png"
cp packaging/linux/icon.svg "$DEB/usr/share/icons/hicolor/scalable/apps/$ID.svg"
cp NOTICE "$DEB/usr/share/doc/$ID/copyright"
sed "s|@VERSION@|$VERSION|; s|@SIZE@|$(du -sk "$DEB" | cut -f1)|" packaging/linux/control.in > "$DEB/DEBIAN/control"
find "$DEB" -type d -exec chmod 755 {} +
find "$DEB" -type f -exec chmod u+rw,go+r,go-w {} +
dpkg-deb --root-owner-group -Zxz --build "$DEB" "$OUT/$NAME-v$VERSION-linux-x64.deb"

mv "$LINUX" "$WORK/linux/$NAME"
cp packaging/linux/$ID.desktop.in packaging/linux/add-to-menu.sh "$WORK/linux/$NAME"
chmod 755 "$WORK/linux/$NAME/add-to-menu.sh"
tar --owner=0 --group=0 --sort=name -C "$WORK/linux" -cJf "$OUT/$NAME-v$VERSION-linux-x64.tar.xz" "$NAME"

ls -l "$OUT"
