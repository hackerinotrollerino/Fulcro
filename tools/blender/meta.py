"""Scrive l'inquadratura di ogni esercizio in viste.json e i colori delle piastre in piastre.json. Le miniature le scatta l'app: tools/miniature.sh.

Uso: blender --background clip.blend --python meta.py -- cartella_assets
"""
import json
import math
import os
import sys

import bpy
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from animate import state  # noqa: E402
from clips import CLIPS  # noqa: E402
from measure import Skin  # noqa: E402
from plates import MUSCLES as HOME_PLATES  # noqa: E402
from solver import Rig  # noqa: E402

# Istante della miniatura, in secondi, dove la seconda posa chiave non e' la piu' riconoscibile.
POSE = {"marcia": 0.6, "gatto_mucca": 1.5, "mountain_climber": 0.05, "burpee": 5.0, "squat_salto": 1.62}

out = sys.argv[sys.argv.index("--") + 1]
body, rig = bpy.data.objects["Corpo"], bpy.data.objects["Scheletro"]
skin, solver = Skin(body), Rig(rig)
views = {}
for name, c in CLIPS.items():
    lo, hi = np.full(3, 9.0), np.full(3, -9.0)
    for i in range(25):  # fitto: il punto piu' alto di un salto dura un attimo
        V = skin.bend(solver.solve(state(solver, c, c["seconds"] * i / 24), c["space"])[0])
        lo, hi = np.minimum(lo, V.min(0)), np.maximum(hi, V.max(0))
    x, y, z = (lo + hi) / 2
    # glTF ha Y in alto: (x, y, z) di Blender diventa (x, z, -y). Largo e' il raggio in pianta, alto la mezza altezza.
    views[name] = {
        "giro": c["view"], "centro": [round(float(v), 3) for v in (x, z, -y)],
        "largo": round(math.hypot(*(hi - lo)[:2]) / 2, 3), "alto": round(float(hi[2] - lo[2]) / 2, 3),
        "posa": POSE.get(name, c["keys"][c["main"][min(2, len(c["main"]) - 2)]][0]),
    }
json.dump(views, open(os.path.join(out, "viste.json"), "w"), indent=1)
print("META", len(views), "viste")

# Il colore a riposo di ogni piastra: l'app ci torna quando il muscolo si spegne.
plates = {}
for m in body.data.materials:
    if m.name in HOME_PLATES:
        b = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
        plates[m.name] = [round(float(x), 4) for x in (*b.inputs["Base Color"].default_value[:3], b.inputs["Roughness"].default_value)]
json.dump(plates, open(os.path.join(out, "piastre.json"), "w"), indent=1)
print("META", len(plates), "piastre")
