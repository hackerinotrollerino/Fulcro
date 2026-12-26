#!/usr/bin/env bash
# Rifà le miniature degli esercizi con il palco 3D dell'app, su un emulatore acceso con la versione debug installata.
# Uso: tools/miniature.sh numero_di_serie [id,id]
set -euo pipefail
adb="${ADB:-adb}"; app=io.github.hackerinotrollerino.fulcro
out="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/miniature"
export MSYS_NO_PATHCONV=1
"$adb" -s "$1" logcat -c
"$adb" -s "$1" shell am start -n "$app/.PhotoActivity" ${2:+--es solo "$2"} > /dev/null
until "$adb" -s "$1" logcat -d -s Fulcro:I | grep -q "MINIATURE pronte"; do sleep 1; done
"$adb" -s "$1" exec-out run-as "$app" tar c -C files miniature | tar x -C "$(dirname "$out")"
"$adb" -s "$1" shell run-as "$app" rm -r files/miniature
echo "$(ls "$out" | wc -l) miniature"
