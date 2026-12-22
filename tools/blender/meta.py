"""Scrive l'inquadratura di ogni esercizio in viste.json. Le miniature le scatta l'app: tools/miniature.sh.

Uso: blender --background clip.blend --python meta.py -- cartella_assets
"""
import json
import math
import os
import sys

import bpy
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from clips import CLIPS  # noqa: E402

# Istante della miniatura, in secondi, dove la seconda posa chiave non e' la piu' riconoscibile.
POSE = {"mountain_climber": 0.05, "burpee": 5.0, "squat_salto": 1.62}

out = sys.argv[sys.argv.index("--") + 1]
body, rig = bpy.data.objects["Corpo"], bpy.data.objects["Scheletro"]
scene = bpy.context.scene
views = {}
for name, c in CLIPS.items():
    act = bpy.data.actions[name]
    rig.animation_data.action = act
    rig.animation_data.action_slot = act.slots[0]
    count = int(act.frame_range[1])
    lo, hi = Vector((9, 9, 9)), Vector((-9, -9, -9))
    for i in range(25):  # fitto: il punto piu' alto di un salto dura un attimo
        scene.frame_set(round(count * i / 24))
        me = body.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh()
        for v in list(me.vertices)[::15]:
            lo, hi = Vector(map(min, lo, v.co)), Vector(map(max, hi, v.co))
    mid = (lo + hi) / 2
    # glTF ha Y in alto: (x, y, z) di Blender diventa (x, z, -y). Largo e' il raggio in pianta, alto la mezza altezza.
    views[name] = {
        "giro": c["view"], "centro": [round(v, 3) for v in (mid.x, mid.z, -mid.y)],
        "largo": round(math.hypot(hi.x - lo.x, hi.y - lo.y) / 2, 3), "alto": round((hi.z - lo.z) / 2, 3),
        "stanza": next((yaw for n, _, yaw in c["props"] if n == "muro"), 0),
        "posa": POSE.get(name, c["keys"][min(2, len(c["keys"]) - 2)][0]),
    }
json.dump(views, open(os.path.join(out, "viste.json"), "w"), indent=1)
print("META", len(views), "viste")
