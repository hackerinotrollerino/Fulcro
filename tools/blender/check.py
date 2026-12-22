"""Controlla le pose chiave con i criteri da manuale (criteria.py) e, se richiesto, le fotografa da piu' lati.

Uso: blender --background robot.blend --python check.py -- [--clip a,b] [--card] [--foto cartella] [--lato 360] [--viste 3|mani]
"""
import math
import os
import sys

import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import animate  # noqa: E402
from clips import CLIPS  # noqa: E402
from criteria import CRITERIA, LIMITS  # noqa: E402
from measure import Pose, Skin, card  # noqa: E402
from solver import Rig  # noqa: E402

args = sys.argv[sys.argv.index("--") + 1:]
opt = lambda k, d=None: args[args.index(k) + 1] if k in args else d  # noqa: E731


def studio(side):
    sc = bpy.context.scene
    for e in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
        try:
            sc.render.engine = e
            break
        except TypeError:
            pass
    w = sc.world or bpy.data.worlds.new("Mondo")
    sc.world, w.use_nodes = w, True
    bg = next(n for n in w.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs[0].default_value, bg.inputs[1].default_value = (0.75, 0.78, 0.84, 1), 0.75
    for d, e, s in (((0.5, 0.65, -0.85), 2.4, 0.1), ((-0.8, 0.2, -0.3), 0.8, 0.5), ((0.2, -1, -0.3), 0.9, 0.3)):
        light = bpy.data.objects.new("Luce", bpy.data.lights.new("Luce", "SUN"))
        light.data.energy, light.data.angle = e, s
        light.rotation_euler = Vector(d).to_track_quat("-Z", "Y").to_euler()
        sc.collection.objects.link(light)
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    sc.collection.objects.link(cam)
    sc.camera, cam.data.type, cam.data.clip_start = cam, "ORTHO", 0.01
    sc.render.resolution_x = sc.render.resolution_y = side
    sc.render.image_settings.file_format, sc.view_settings.view_transform = "PNG", "Standard"
    sc.eevee.taa_render_samples = 8
    return cam


def shot(cam, center, d, size, path):
    d = Vector(d).normalized()
    cam.location, cam.rotation_euler = Vector(center) + d * 5, d.to_track_quat("Z", "Y").to_euler()
    cam.data.ortho_scale = size
    bpy.context.scene.render.filepath = path
    bpy.ops.render.render(write_still=True)


body, rig = bpy.data.objects["Corpo"], bpy.data.objects["Scheletro"]
folder, wanted = opt("--foto"), opt("--viste", "3")
names = opt("--clip").split(",") if opt("--clip") else list(CLIPS)
animate.add_support(body, rig, os.environ["FULCRO_TEX"])
if folder:
    for o in rig.pose.bones:
        o.rotation_mode = "QUATERNION"
    cam = studio(int(opt("--lato", "360")))
    os.makedirs(folder, exist_ok=True)
skin, solver = Skin(body), Rig(rig)
bad = 0
for name in names:
    c = CLIPS[name]
    seen, issues = [], []
    for k, (t, p) in enumerate(c["keys"][i] for i in c["main"]):
        if any(p == q for q in seen):
            continue
        seen.append(p)
        X, info = solver.solve(p, c["space"])
        pose = Pose(solver, skin, X, c["props"])
        if info["miss"] > 0.002:
            issues.append(f"[{k}] appoggio mancato di {info['miss'] * 1000:.0f} mm")
        for what, value, low, high in LIMITS(pose) + CRITERIA[name](k, pose):
            if not low <= value <= high:
                issues.append(f"[{k}] {what}: {value:.0f} (giusto {low}..{high})")
        if "--card" in args:
            print("MISURE", name, f"[{k}] {t}s", card(pose))
        if folder:
            X.update(animate.props_at(c, solver, X))
            for bone, M in solver.basis(X).items():
                rig.pose.bones[bone].matrix_basis = M
            bpy.context.view_layer.update()
            for n in ("Parete",):  # nelle foto di lato il muro coprirebbe il corpo
                bpy.data.objects[n].hide_render = False
            lo, hi = Vector(pose.V.min(0)), Vector(pose.V.max(0))
            i = f"{list(CLIPS).index(name):02d}{k:02d}"
            if wanted == "mani":
                for j, s in enumerate("lr"):
                    w = X["hand_" + s] @ solver.head["middle_01_" + s]
                    for n, d in enumerate((((1 if s == "l" else -1), -0.7, 0.5), (0.0, -1, 0.35))):
                        shot(cam, w, d, 0.34, f"{folder}/{i}_{j * 2 + n}.png")
            else:
                a = math.radians(c["view"])
                size = max(hi.z - lo.z, math.hypot(hi.x - lo.x, hi.y - lo.y), 0.9) * 1.06
                for j, d in enumerate(((math.sin(a), -math.cos(a), 0.22), (0, -1, 0.05), (1, 0, 0.05))):
                    shot(cam, (lo + hi) / 2, d, size, f"{folder}/{i}_{j}.png")
    bad += bool(issues)
    print("CONTROLLO", name.ljust(22), "ok" if not issues else "; ".join(issues))
print("CONTROLLO TOTALE", len(names), "con problemi", bad)
