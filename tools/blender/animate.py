"""Applica i movimenti al manichino, li controlla e ne disegna le anteprime.

Uso: blender --background manichino.blend --python animate.py -- cartella [--clip a,b] [--save file.blend] [--no-render]
"""
import math
import os
import sys

import bmesh
import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from clips import CLIPS  # noqa: E402
from solver import Rig, mix  # noqa: E402

FPS = 15
PROPS = ("sedia", "tavolo", "muro", "tappetino", "cuscino", "elastico_a", "elastico_b")
COLORS = {"LEGNO": (0.55, 0.38, 0.24), "PARETE": (0.80, 0.80, 0.78), "TAPPETO": (0.24, 0.42, 0.40), "STOFFA": (0.85, 0.80, 0.70), "GOMMA": (0.90, 0.45, 0.15)}


def add_support(body, rig):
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

    bm = bmesh.new()
    layer = bm.verts.layers.deform.verify()
    mats = {}
    me = bpy.data.meshes.new("Oggetti")
    for name, color in COLORS.items():
        mat = bpy.data.materials.new(name)
        mat.use_nodes = True
        n = next(n for n in mat.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
        n.inputs["Base Color"].default_value = (*color, 1)
        n.inputs["Roughness"].default_value = 0.85
        mat.diffuse_color = (*color, 1)
        mat.use_backface_culling = True
        mats[name] = len(me.materials)
        me.materials.append(mat)

    def tag(verts, prop, mat):
        for v in verts:
            v[layer][PROPS.index(prop)] = 1.0
        for f in {f for v in verts for f in v.link_faces}:
            f.material_index = mats[mat]

    def box(prop, mat, c, s):
        tag(bmesh.ops.create_cube(bm, size=1, matrix=Matrix.Translation(c) @ Matrix.Diagonal((*s, 1)))["verts"], prop, mat)

    # Seduta alta 45 cm, schienale fin sotto le scapole.
    box("sedia", "LEGNO", (0, -0.03, 0.43), (0.42, 0.42, 0.04))
    box("sedia", "LEGNO", (0, 0.155, 0.76), (0.42, 0.03, 0.17))
    for x in (-0.19, 0.19):
        box("sedia", "LEGNO", (x, -0.22, 0.205), (0.035, 0.035, 0.41))
        box("sedia", "LEGNO", (x, 0.155, 0.42), (0.035, 0.035, 0.84))
    box("tavolo", "LEGNO", (0, 0, 0.72), (1.2, 0.70, 0.04))
    for x in (-0.55, 0.55):
        for y in (-0.30, 0.30):
            box("tavolo", "LEGNO", (x, y, 0.35), (0.06, 0.06, 0.70))
    box("tappetino", "TAPPETO", (0, 0, -0.004), (0.70, 1.90, 0.008))
    box("cuscino", "STOFFA", (0, 0, 0.08), (0.42, 0.28, 0.16))
    vs = [bm.verts.new(p) for p in ((-0.9, 0, 0), (0.9, 0, 0), (0.9, 0, 2.1), (-0.9, 0, 2.1))]
    bm.faces.new(vs)
    tag(vs, "muro", "PARETE")
    for n in ("elastico_a", "elastico_b"):
        r = bmesh.ops.create_cone(bm, cap_ends=True, segments=10, radius1=1, radius2=1, depth=1, matrix=Matrix.Translation((0, 0, 0.5)))
        tag(r["verts"], n, "GOMMA")
    bm.to_mesh(me)
    bm.free()
    obj = bpy.data.objects.new("Oggetti", me)
    bpy.context.scene.collection.objects.link(obj)
    for n in PROPS:
        obj.vertex_groups.new(name=n)
    obj.parent = rig
    obj.modifiers.new("Armatura", "ARMATURE").object = rig
    return obj


def segment(a, b, r=0.007):
    d = b - a
    return Matrix.Translation(a) @ d.to_track_quat("Z", "Y").to_matrix().to_4x4() @ Matrix.Diagonal((r, r, max(d.length, 0.001), 1))


HIDDEN = Matrix.Translation((0, 0, -0.5)) @ Matrix.Diagonal((0.0001, 0.0001, 0.0001, 1))


def props_at(c, solver, X):
    out = {n: HIDDEN for n in PROPS}
    for name, pos, yaw in c["props"]:
        out[name] = Matrix.Translation(pos) @ Matrix.Rotation(math.radians(yaw), 4, "Z")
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
        X, info = solver.solve(mix(a, b, min(1.0, (t - t0) / (t1 - t0)), c["space"], sh), c["space"])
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


def measure(body, rig, count, track):
    """Punto piu' basso della mesh deformata e scarto massimo fra articolazioni reali e calcolate."""
    scene, deps = bpy.context.scene, bpy.context.evaluated_depsgraph_get()
    low, at, gap, where = 9.0, 0, 0.0, ""
    groups = {g.index: g.name for g in body.vertex_groups}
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
        ev.to_mesh_clear()
    return low, at, gap, where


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
        sh.light, sh.color_type, sh.show_shadows, sh.show_backface_culling = "STUDIO", "MATERIAL", True, True
        scene.render.resolution_x = scene.render.resolution_y = int(os.environ.get("LATO", 340))
        scene.render.image_settings.file_format = "PNG"
        bpy.ops.mesh.primitive_plane_add(size=6, location=(0, 0, -0.009))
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
    objs = add_support(body, rig)
    bpy.context.scene.render.fps = FPS
    solver = Rig(rig)
    bad = 0
    for name in names:
        c = CLIPS[name]
        act, count, w, track = bake(solver, name, c)
        low, at, gap, where = measure(body, rig, count, track)
        issues = []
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
