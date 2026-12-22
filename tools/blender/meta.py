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
skin.P, skin.I, skin.W = skin.P[::10], skin.I[::10], skin.W[::10]  # per l'ingombro basta un punto ogni dieci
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

# Di ogni piastra: il colore a riposo, a cui l'app torna quando il muscolo si spegne, e i punti dove puo' arrivare la linea dell'etichetta
# (piastra sinistra, corpo in posa di partenza, assi di glTF) con le ossa che li muovono. Il primo e' il centro, gli altri servono quando il centro non si vede.
me = body.data
P, N, area = np.empty(len(me.vertices) * 3), np.empty(len(me.polygons) * 3), np.empty(len(me.polygons))
home, tris = np.empty(len(me.polygons), int), np.empty(len(me.loops), int)
me.vertices.foreach_get("co", P)
me.polygons.foreach_get("normal", N)
me.polygons.foreach_get("area", area)
me.polygons.foreach_get("material_index", home)
me.loops.foreach_get("vertex_index", tris)
P, N, tris = P.reshape(-1, 3), N.reshape(-1, 3), tris.reshape(-1, 3)
center = P[tris].mean(1)
bones = {g.index: g.name for g in body.vertex_groups}


def gltf(v):
    return [round(float(x), 4) for x in (v[0], v[2], -v[1])]


plates = {}
for i, m in enumerate(me.materials):
    if m.name not in HOME_PLATES:
        continue
    b = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    f = np.nonzero((home == i) & (center[:, 0] > 0))[0]
    out_ = (N[f] * area[f, None]).sum(0)
    out_ /= np.linalg.norm(out_)
    f = f[N[f] @ out_ > 0.3]  # solo la faccia in vista, senza i bordi
    middle = (center[f] * area[f, None]).sum(0) / area[f].sum()
    # Lontano dal bordo: gli spigoli usati da un triangolo solo.
    e = np.sort(np.concatenate([tris[f][:, (0, 1)], tris[f][:, (1, 2)], tris[f][:, (2, 0)]]), 1)
    e, times = np.unique(e, axis=0, return_counts=True)
    rim = P[np.unique(e[times == 1])]
    inner = f[::max(1, len(f) // 1500)]
    gap = np.array([np.linalg.norm(rim - c, axis=1).min() for c in center[inner]])
    inner = inner[gap > min(0.010, np.quantile(gap, 0.6))]
    spots = [inner[np.argmin(np.linalg.norm(center[inner] - middle, axis=1))]]
    while len(spots) < 6:
        d = np.min([np.linalg.norm(center[inner] - center[s], axis=1) for s in spots], 0)
        if d.max() < 0.02:
            break
        spots.append(inner[np.argmax(d)])
    points = []
    for k in spots:
        near = f[np.linalg.norm(center[f] - center[k], axis=1) < 0.012]
        n = (N[near] * area[near, None]).sum(0)
        w = sorted(((g.weight, bones[g.group]) for g in me.vertices[tris[k][0]].groups), reverse=True)
        w = [(x, b_) for x, b_ in w if x > 0.05]
        points.append({"punto": gltf(center[k]), "normale": gltf(n / np.linalg.norm(n)), "ossa": {b_: round(x / sum(y for y, _ in w), 3) for x, b_ in w}})
    plates[m.name] = {"colore": [round(float(x), 4) for x in (*b.inputs["Base Color"].default_value[:3], b.inputs["Roughness"].default_value)], "punti": points}
with open(os.path.join(out, "piastre.json"), "w") as file:
    file.write("{\n" + ",\n".join(f'"{k}": {json.dumps(v)}' for k, v in plates.items()) + "\n}\n")
print("META", len(plates), "piastre")
