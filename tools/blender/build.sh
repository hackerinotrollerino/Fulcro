#!/usr/bin/env bash
# Rifa' tutta la parte 3D: persona, stanza, movimenti controllati, modello, luce e inquadrature.
# Dopo, con l'app debug su un emulatore, tools/miniature.sh rifa' le miniature.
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
"$B" --background "$tmp/persona.blend" --python "$here/animate.py" -- "$tmp" --no-render --save "$tmp/clip.blend" > "$tmp/clip.log" 2>&1
grep -E "TOTALE|entra|raggiunto|diversa|fuori" "$tmp/clip.log"
grep -q "con problemi 0" "$tmp/clip.log"
"$B" --background --python "$here/light.py" -- "$src/stanza.hdr" "$assets/luce.hdr" > "$tmp/luce.log" 2>&1
"$B" --background "$tmp/clip.blend" --python "$here/export.py" -- "$assets/fulcro.glb" > "$tmp/export.log" 2>&1 &
"$B" --background "$tmp/clip.blend" --python "$here/meta.py" -- "$assets" > "$tmp/meta.log" 2>&1 &
wait
python -c "
import glob, os, sys
import numpy as np
from PIL import Image
for f in glob.glob(sys.argv[1] + '/maschere/*.npy'):
    Image.fromarray(np.load(f)).save(os.path.join(sys.argv[2], os.path.basename(f)[:-4] + '.png'), optimize=True)" "$tmp/tex" "$assets/muscoli"
for n in pelle maglia pantaloni; do cp "$tmp/tex/${n}_base.jpg" "$assets/tinte/$n.jpg"; done
grep -hE "META|Error|Traceback" "$tmp"/export.log "$tmp"/meta.log
