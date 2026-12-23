#!/bin/sh
# Adds the program to the application menu of the current user.
# Run it again after moving the folder. "./add-to-menu.sh --remove" takes the entry out again.
set -eu
folder=$(cd "$(dirname "$0")" && pwd)
entry=${XDG_DATA_HOME:-$HOME/.local/share}/applications/txt-to-pdf-desktop.desktop

if [ "${1:-}" = "--remove" ]; then
    rm -f "$entry"
    echo "Removed: $entry"
    exit 0
fi

mkdir -p "$(dirname "$entry")"
sed "s|@EXEC@|\"$folder/bin/txt-to-pdf-desktop\"|; s|@ICON@|$folder/lib/txt-to-pdf-desktop.png|" \
    "$folder/txt-to-pdf-desktop.desktop.in" > "$entry"
echo "Added: $entry"
