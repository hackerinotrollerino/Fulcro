#!/usr/bin/env bash
# Rifa' tutta la parte 3D: robot, posizioni controllate, movimenti, modello, luce, inquadrature. Circa cinque minuti.
# Dopo, con l'app debug su un emulatore, tools/miniature.sh rifa' le miniature.
# Uso: build.sh cartella_materiali cartella_lavoro      (materiali: oak_veneer_01_diff.jpg, _nor.jpg e _rough.jpg, per la sedia)
# Serve l'estensione MPFB in Blender. Se una posizione o un movimento non passa i controlli si ferma prima di esportare.
set -eu
here="$(cygpath -m "$(cd "$(dirname "$0")" && pwd)")"; assets="$(cygpath -m "$here/../../app/src/main/assets")"
export FULCRO_TEX="$(cygpath -m "$1")"; tmp="$(cygpath -m "$2")"; mkdir -p "$tmp"
B="${BLENDER:-/d/Blender/blender.exe}"
run() { "$B" --background "$@"; }
run --python "$here/robot.py" -- "$tmp/robot.blend" > "$tmp/robot.log" 2>&1
grep "^ROBOT" "$tmp/robot.log"
# Ogni articolazione contro i valori da manuale (criteria.py), in tre processi.
mapfile -t all < <(cd "$here" && python -c "from clips import CLIPS; print('\n'.join(CLIPS))" | tr -d '\r')
for k in 0 1 2; do
  part=""; for i in "${!all[@]}"; do [ $((i % 3)) -eq $k ] && part="$part,${all[$i]}"; done
  run "$tmp/robot.blend" --python "$here/check.py" -- --clip "${part#,}" > "$tmp/pose_$k.log" 2>&1 &
done
wait
grep -h "^CONTROLLO" "$tmp"/pose_?.log | grep -v " ok$"
[ "$(grep -h "TOTALE" "$tmp"/pose_?.log | grep -c "problemi 0")" = 3 ]
run "$tmp/robot.blend" --python "$here/animate.py" -- "$tmp" --no-render --save "$tmp/clip.blend" > "$tmp/clip.log" 2>&1
grep "^CLIP" "$tmp/clip.log" | grep -v "| ok$"
grep -q "con problemi 0" "$tmp/clip.log"
run --python "$here/light.py" -- "$assets/luce.hdr" > "$tmp/luce.log" 2>&1
run "$tmp/clip.blend" --python "$here/export.py" -- "$assets/fulcro.glb" > "$tmp/export.log" 2>&1 &
run "$tmp/clip.blend" --python "$here/meta.py" -- "$assets" > "$tmp/meta.log" 2>&1 &
wait
! grep -hE "Error|Traceback" "$tmp"/*.log
