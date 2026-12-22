"""Applica i movimenti alla persona, li controlla e ne disegna le anteprime.

Uso: FULCRO_TEX=cartella_texture FULCRO_SEDIA=sedia.gltf blender --background persona.blend --python animate.py -- cartella [--clip a,b] [--save file.blend] [--no-render]
"""
import math
import os
import sys

import bpy
from mathutils.bvhtree import BVHTree
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from clips import CLIPS  # noqa: E402
import props  # noqa: E402
from props import PROPS  # noqa: E402
from solver import Rig, flow, mix  # noqa: E402

FPS = 15

def add_support(body, rig, tex, chair):
    """Un osso per la pancia che respira e uno per ogni oggetto: cosi' ogni clip descrive tutta la scena."""
    bpy.context.view_layer.objects.active = rig
    bpy.ops.object.mode_set(mode="EDIT")
    eb = rig.data.edit_bones
    b = eb.new("respiro")
    b.head, b.tail, b.parent = (0, -0.03, 1.07), (0, -0.10, 1.07), eb["spine_01"]
    for n in PROPS:
        b = eb.new(n)
        b.head, b.tail = (0, 0, 0), (0, 0, 0.1)
    bpy.ops.object.mode_set(mode="OBJECT")

    vg = body.vertex_groups.new(name="respiro")
    for v in body.data.vertices:
        x, y, z = v.co
        w = 0.95 * math.exp(-((z - 1.07) / 0.075) ** 2 - (x / 0.10) ** 2) if y < -0.02 and abs(x) < 0.2 else 0
        if w > 0.02:
            for g in v.groups:
                g.weight *= 1 - w
            vg.add([v.index], w, "REPLACE")

    return props.build(rig, tex, chair)


def segment(a, b, r=0.006):
    d = b - a
    return Matrix.Translation(a) @ d.to_track_quat("Z", "Y").to_matrix().to_4x4() @ Matrix.Diagonal((r, r, max(d.length, 0.001), 1))


HIDDEN = Matrix.Translation((0, 0, -0.5)) @ Matrix.Diagonal((0.0001, 0.0001, 0.0001, 1))


def props_at(c, solver, X):
    out = {n: HIDDEN for n in PROPS}
    out["stanza"] = Matrix.Identity(4)
    for name, pos, yaw in c["props"]:
        M = Matrix.Translation(pos) @ Matrix.Rotation(math.radians(yaw), 4, "Z")
        if name == "muro":
            # Il muro dell'esercizio e' una parete vera: si sposta tutta la stanza.
            out["stanza"] = M @ Matrix.Translation((0, -props.HALF, 0))
        else:
            out[name] = M
    if c["band"] == "mani":
        out["elastico_a"] = segment(solver.palm["r"], solver.palm["l"])
    elif c["band"] == "piedi":
        for n, s in (("elastico_a", "l"), ("elastico_b", "r")):
            sole = X["foot_" + s] @ (solver.head["ball_" + s] + Vector((0, 0.02, -0.012)))
            out[n] = segment(sole, solver.palm[s])
    return out


TRACKED = ("head", "hand_l", "hand_r", "foot_l", "foot_r", "calf_l", "calf_r")


def bake(solver, name, c):
    rig, keys = solver.rig, c["keys"]
    count = round(c["seconds"] * FPS)
    sh = {s: solver.head["upperarm_" + s] for s in "lr"}
    data = {b: [] for b in solver.order}
    track = []
    worst, last = {"miss": 0.0, "elbow": 0.0, "knee": 0.0, "wrist": 0.0}, {}
    for f in range(count + 1):
        t = f / FPS
        i = max(k for k in range(len(keys) - 1) if keys[k][0] <= t + 1e-6)
        (t0, a), (t1, b) = keys[i], keys[i + 1]
        p = flow(keys, t) if c["flow"] else mix(a, b, min(1.0, (t - t0) / (t1 - t0)), c["space"], sh)
        X, info = solver.solve(p, c["space"])
        X.update(props_at(c, solver, X))
        track.append({b: X[b] @ solver.head[b] for b in TRACKED})
        for k, v in info.items():
            worst[k] = max(worst[k], v)
        for bone, M in solver.basis(X).items():
            loc, q, sc = M.decompose()
            if bone in last and last[bone].dot(q) < 0:
                q.negate()
            last[bone] = q
            data[bone].append((loc, q, sc))
    act = bpy.data.actions.new(name)
    act.use_fake_user = True
    rig.animation_data_create().action = act
    frames = [float(f) for f in range(count + 1)]
    for bone, rows in data.items():
        rig.pose.bones[bone].rotation_mode = "QUATERNION"
        path = f'pose.bones["{bone}"].'
        for prop, col, n in (("location", 0, 3), ("rotation_quaternion", 1, 4), ("scale", 2, 3)):
            for i in range(n):
                fc = act.fcurve_ensure_for_datablock(rig, path + prop, index=i)
                fc.keyframe_points.add(len(rows))
                fc.keyframe_points.foreach_set("co", [x for f, row in zip(frames, rows) for x in (f, row[col][i])])
                for k in fc.keyframe_points:
                    k.interpolation = "LINEAR"
                fc.update()
    # Senza lo slot l'azione esiste ma non muove nulla.
    rig.animation_data.action_slot = act.slots[0]
    return act, count, worst, track


def poking(me, skin, cloth):
    """Quanti punti di pelle coperta spuntano fuori dalla stoffa nella posa corrente."""
    tree = BVHTree.FromPolygons([v.co for v in me.vertices], cloth)
    n, far = 0, 0.0
    for i in skin:
        p = me.vertices[i].co
        q, normal, _, d = tree.find_nearest(p)
        out = (p - q).dot(normal)
        if out > 0.004 and d < 0.05:
            n, far = n + 1, max(far, out)
    return n, far


def measure(body, rig, count, track):
    """Punto piu' basso della mesh deformata e scarto massimo fra articolazioni reali e calcolate."""
    scene, deps = bpy.context.scene, bpy.context.evaluated_depsgraph_get()
    low, at, gap, where = 9.0, 0, 0.0, ""
    groups = {g.index: g.name for g in body.vertex_groups}
    skin = [i for i, a in enumerate(body.data.attributes["coperta"].data) if a.value]
    fabric = {i for i, m in enumerate(body.data.materials) if m.name in ("MAGLIA", "PANTALONI")}
    fold = body.data.attributes["risvolto"].data
    cloth = [tuple(q.vertices) for q in body.data.polygons if q.material_index in fabric and not fold[q.index].value]
    holes = (0, 0.0, 0)
    for f in sorted({round(count * i / 8) for i in range(9)}):
        scene.frame_set(f)
        deps.update()
        ev = body.evaluated_get(deps)
        me = ev.to_mesh()
        gap = max(gap, *((rig.pose.bones[b].head - p).length for b, p in track[f].items()))
        v = min(me.vertices, key=lambda v: v.co.z)
        if v.co.z < low:
            low, at = v.co.z, f
            where = groups[max(v.groups, key=lambda g: g.weight).group]
        holes = max(holes, (*poking(me, skin, cloth), f))
        ev.to_mesh_clear()
    return low, at, gap, where, holes


def render(body, objs, name, c, count, folder, index):
    scene = bpy.context.scene
    cam = scene.camera
    if cam is None:
        cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
        scene.collection.objects.link(cam)
        scene.camera = cam
        cam.data.type = "ORTHO"
        scene.render.engine = "BLENDER_WORKBENCH"
        sh = scene.display.shading
        sh.light, sh.color_type, sh.show_shadows, sh.show_backface_culling = "STUDIO", "TEXTURE", True, True
        scene.render.resolution_x = scene.render.resolution_y = int(os.environ.get("LATO", 340))
        scene.render.image_settings.file_format = "PNG"
    deps = bpy.context.evaluated_depsgraph_get()
    lo, hi = Vector((9, 9, 0)), Vector((-9, -9, 0))
    times = [round(count * i / 10) for i in (0, 2, 4, 6, 8)] if len(c["keys"]) > 4 else [round(count * i / 8) for i in (0, 1, 2, 4, 6)]
    for f in times:
        scene.frame_set(f)
        me = body.evaluated_get(deps).to_mesh()
        for v in list(me.vertices)[::20]:
            lo = Vector(map(min, lo, v.co))
            hi = Vector(map(max, hi, v.co))
    mid = (lo + hi) / 2
    yaw = math.radians(c["view"])
    d = Vector((math.sin(yaw), -math.cos(yaw), 0.28)).normalized()
    cam.location = mid + d * 6
    cam.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    cam.data.ortho_scale = max((hi - lo).length * 0.92, 1.2)
    for i, f in enumerate(times):
        scene.frame_set(f)
        scene.render.filepath = os.path.join(folder, f"{index:02d}_{i}.png")
        bpy.ops.render.render(write_still=True)


if __name__ == "__main__":
    args = sys.argv[sys.argv.index("--") + 1:]
    folder = args[0]
    opt = lambda k: args[args.index(k) + 1] if k in args else None  # noqa: E731
    names = opt("--clip").split(",") if opt("--clip") else list(CLIPS)
    body, rig = bpy.data.objects["Corpo"], bpy.data.objects["Scheletro"]
    objs = add_support(body, rig, os.environ["FULCRO_TEX"], os.environ["FULCRO_SEDIA"])
    bpy.context.scene.render.fps = FPS
    solver = Rig(rig)
    bad = 0
    for name in names:
        c = CLIPS[name]
        act, count, w, track = bake(solver, name, c)
        low, at, gap, where, holes = measure(body, rig, count, track)
        issues = []
        if holes[0] > 12:
            issues.append(f"pelle fuori dai vestiti: {holes[0]} punti, fino a {holes[1] * 100:.1f} cm (fotogramma {holes[2]})")
        if gap > 0.003:
            issues.append(f"posa diversa dal calcolo di {gap * 100:.1f} cm")
        if w["miss"] > 0.01:
            issues.append(f"appoggio non raggiunto di {w['miss'] * 100:.1f} cm")
        if low < -0.02:
            issues.append(f"entra nel pavimento di {-low * 100:.1f} cm: {where} (fotogramma {at})")
        for k, lim in (("elbow", 150), ("knee", 150), ("wrist", 88)):
            if w[k] > lim:
                issues.append(f"{k} a {w[k]:.0f} gradi")
        bad += bool(issues)
        print("CLIP", name.ljust(22), f"gomito {w['elbow']:.0f} ginocchio {w['knee']:.0f} polso {w['wrist']:.0f} minimo {low * 100:+.1f} cm", "|", "; ".join(issues) or "ok")
        if "--no-render" not in args:
            render(body, objs, name, c, count, folder, list(CLIPS).index(name))
    print("CLIP TOTALE", len(names), "con problemi", bad)
    if opt("--save"):
        bpy.ops.wm.save_as_mainfile(filepath=opt("--save"))
