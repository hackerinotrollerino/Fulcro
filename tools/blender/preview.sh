#!/usr/bin/env bash
# Controlla e disegna le clip in tre processi. Uso: preview.sh manichino.blend cartella [clip,clip,...]
set -u
here="$(cygpath -m "$(cd "$(dirname "$0")" && pwd)")"; blend="$1"; out="$2"; mkdir -p "$out"
if [ $# -gt 2 ]; then IFS=, read -ra all <<< "$3"; else mapfile -t all < <(cd "$here" && python -c "from clips import CLIPS; print('\n'.join(CLIPS))" | tr -d '\r'); fi
for k in 0 1 2; do
  part=""; for i in "${!all[@]}"; do [ $((i % 3)) -eq $k ] && part="$part,${all[$i]}"; done
  [ -n "$part" ] && timeout 170 "${BLENDER:-/d/Blender/blender.exe}" --background "$blend" --python "$here/animate.py" -- "$out" --clip "${part#,}" > "$out/log_$k.txt" 2>&1 &
done
wait
grep -hE "^CLIP|Error|Traceback" "$out"/log_?.txt
