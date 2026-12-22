#!/usr/bin/env bash
# Rifa' tutta la parte 3D: persona, stanza, 25 movimenti controllati, modello, luce e miniature.
# Uso: build.sh cartella_materiali cartella_lavoro
#   materiali: makehuman/ (materiali di sistema), sedia/sedia.gltf, stanza.hdr, laminate_floor_02_*.jpg, oak_veneer_01_*.jpg
# Serve l'estensione MPFB in Blender. Con problemi in una clip si ferma prima di esportare.
set -eu
here="$(cygpath -m "$(cd "$(dirname "$0")" && pwd)")"; root="$(cygpath -m "$here/../..")"; src="$(cygpath -m "$1")"; tmp="$(cygpath -m "$2")"
B="${BLENDER:-/d/Blender/blender.exe}"; assets="$root/app/src/main/assets"
export FULCRO_TEX="$tmp/tex" FULCRO_SEDIA="$src/sedia/sedia.gltf"
mkdir -p "$tmp/tex" "$assets/miniature" "$assets/muscoli" "$assets/tinte"
python "$here/textures.py" "$src/makehuman" "$tmp/tex"
cp "$src"/laminate_floor_02_*.jpg "$src"/oak_veneer_01_*.jpg "$tmp/tex/"
"$B" --background --python "$here/human.py" -- "$src/makehuman" "$tmp/tex" "$tmp/persona.blend" > "$tmp/persona.log" 2>&1
mapfile -t all < <(cd "$here" && python -c "from clips import CLIPS; print('\n'.join(CLIPS))" | tr -d '\r')
third() { local p=""; for i in "${!all[@]}"; do [ $((i % 3)) -eq "$1" ] && p="$p,${all[$i]}"; done; echo "${p#,}"; }
"$B" --background "$tmp/persona.blend" --python "$here/animate.py" -- "$tmp" --no-render --save "$tmp/clip.blend" > "$tmp/clip.log" 2>&1
grep -E "TOTALE|entra|raggiunto|diversa|fuori" "$tmp/clip.log"
grep -q "con problemi 0" "$tmp/clip.log"
"$B" --background --python "$here/light.py" -- "$src/stanza.hdr" "$assets/luce.hdr" > "$tmp/luce.log" 2>&1
"$B" --background "$tmp/clip.blend" --python "$here/export.py" -- "$assets/fulcro.glb" > "$tmp/export.log" 2>&1 &
for k in 0 1 2; do
  "$B" --background "$tmp/clip.blend" --python "$here/meta.py" -- "$assets" "$root/core/src/main/kotlin/io/github/hackerinotrollerino/fulcro/core/Catalog.kt" "$tmp/tex" "$assets/luce.hdr" "solo=$(third $k)" > "$tmp/meta_$k.log" 2>&1 &
done
wait
python -c "
import glob, os, sys
import numpy as np
from PIL import Image
for f in glob.glob(sys.argv[1] + '/maschere/*.npy'):
    Image.fromarray(np.load(f)).save(os.path.join(sys.argv[2], os.path.basename(f)[:-4] + '.png'), optimize=True)" "$tmp/tex" "$assets/muscoli"
for n in pelle maglia pantaloni; do cp "$tmp/tex/${n}_base.jpg" "$assets/tinte/$n.jpg"; done
grep -hE "META|Error|Traceback" "$tmp"/export.log "$tmp"/meta_?.log
