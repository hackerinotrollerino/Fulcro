"""Costruisce la persona di Fulcro: corpo, abiti, capelli e occhi MakeHuman (CC0) in un'unica mesh "Corpo".

Uso: blender --background --python human.py -- cartella_makehuman cartella_texture uscita.blend [hdr anteprima.png]
"""
import math
import os
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
from bl_ext.blender_org.mpfb.services.humanservice import HumanService
from bl_ext.blender_org.mpfb.services.targetservice import TargetService

HEM = 0.665  # orlo dei pantaloncini: abbastanza alto da non finire sotto il ginocchio appoggiato


def material(name, tex, base=None, normal=None, rough=0.7, alpha=None, tint=None, nstrength=1.0):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    bsdf.inputs["Roughness"].default_value = rough
    if base:
        t = nt.nodes.new("ShaderNodeTexImage")
        t.image = bpy.data.images.load(os.path.join(tex, base), check_existing=True)
        nt.links.new(t.outputs["Color"], bsdf.inputs["Base Color"])
        if alpha == "sfuma":
            nt.links.new(t.outputs["Alpha"], bsdf.inputs["Alpha"])
        elif alpha == "taglia":
            m = nt.nodes.new("ShaderNodeMath")
            m.operation = "GREATER_THAN"
            m.inputs[1].default_value = 0.35
            nt.links.new(t.outputs["Alpha"], m.inputs[0])
            nt.links.new(m.outputs[0], bsdf.inputs["Alpha"])
    if normal:
        t = nt.nodes.new("ShaderNodeTexImage")
        t.image = bpy.data.images.load(os.path.join(tex, normal), check_existing=True)
        t.image.colorspace_settings.name = "Non-Color"
        n = nt.nodes.new("ShaderNodeNormalMap")
        n.inputs["Strength"].default_value = nstrength
        nt.links.new(t.outputs["Color"], n.inputs["Color"])
        nt.links.new(n.outputs["Normal"], bsdf.inputs["Normal"])
    mat.use_backface_culling = alpha is None and name == "PELLE"
    return mat


def bake(obj, drop=("ARMATURE", "SUBSURF")):
    """Fissa forme e maschere, lasciando pesi e UV."""
    for m in list(obj.modifiers):
        if m.type in drop:
            obj.modifiers.remove(m)
    deps = bpy.context.evaluated_depsgraph_get()
    deps.update()
    me = bpy.data.meshes.new_from_object(obj.evaluated_get(deps), preserve_all_data_layers=True, depsgraph=deps)
    obj.modifiers.clear()
    obj.shape_key_clear()
    obj.data = me
    me.transform(obj.matrix_world)
    obj.parent = None
    obj.matrix_world.identity()
    for i, uv in enumerate(me.uv_layers):
        if i == 0:
            uv.name = "UVMap"


class Regions:
    """Assegna a ogni faccia il muscolo che copre, dai pesi delle ossa e dall'orientamento."""

    def __init__(self, rig):
        self.h = {b.name: b.head_local.copy() for b in rig.data.bones}
        self.t = {b.name: b.tail_local.copy() for b in rig.data.bones}

    def along(self, bone, p):
        d = self.t[bone] - self.h[bone]
        return (p - self.h[bone]).dot(d) / d.length_squared

    def of(self, weights, normal, c):
        # Dita e pollice contano come mano: conta solo la famiglia piu' pesante.
        bone = max(weights, key=weights.get) if weights else "head"
        base = bone[:-2] if bone[-2:] in ("_l", "_r") else bone
        back = normal.y > 0.05
        r = "RESTO"
        if base == "neck_01":
            r = "COLLO"
        elif base == "clavicle":
            r = "DORSO_ALTO" if back else "PETTO"
        elif base == "upperarm":
            r = "SPALLE" if self.along(bone, c) < 0.42 else "BRACCIA"
        elif base == "lowerarm":
            r = "BRACCIA"
        elif base == "spine_03":
            r = "DORSO_ALTO" if back else "PETTO"
        elif base == "spine_02":
            r = "DORSALI" if back else ("PETTO" if c.z > self.h["spine_03"].z - 0.02 else "ADDOME")
        elif base == "spine_01":
            r = "LOMBARI" if back else "ADDOME"
        elif base == "pelvis":
            r = "GLUTEI" if back else "FLESSORI_ANCA"
            if c.z > 1.03:
                r = "LOMBARI" if back else "ADDOME"
        elif base == "thigh":
            t = self.along(bone, c)
            r = ("GLUTEI" if t < 0.2 else "FEMORALI") if back else ("FLESSORI_ANCA" if t < 0.12 else "QUADRICIPITI")
        elif base == "calf":
            r = "POLPACCI" if back else "RESTO"
        if r == "ADDOME" and abs(c.x) > 0.095:
            r = "OBLIQUI"
        return r


def muscle_masks(obj, regions, atlas, folder, size=512, rounds=14):
    """Dipinge una maschera morbida per muscolo sull'atlante UV. Si sfuma sulla mesh, non sull'immagine:
    cosi' i bordi restano continui anche dove l'atlante e' tagliato."""
    me = obj.data
    names = {g.index: g.name for g in obj.vertex_groups}
    n = len(me.vertices)
    acc = {}
    count = np.zeros(n)
    for poly in me.polygons:
        w = {}
        for i in poly.vertices:
            for g in me.vertices[i].groups:
                b = names[g.group]
                if b in regions.h:
                    w[b] = w.get(b, 0) + g.weight
        r = regions.of(w, poly.normal, poly.center)
        layer = acc.setdefault(r, np.zeros(n))
        for i in poly.vertices:
            layer[i] += 1
            count[i] += 1
    # I vertici doppi lungo le cuciture sono lo stesso punto: vanno sfumati insieme.
    co = np.array([v.co for v in me.vertices])
    _, same = np.unique(np.round(co, 5), axis=0, return_inverse=True)
    same = same.ravel()
    k = same.max() + 1
    e = np.array([tuple(x.vertices) for x in me.edges])
    e = np.unique(np.sort(same[e], axis=1), axis=0)
    deg = np.bincount(e.ravel(), minlength=k).clip(1)
    me.calc_loop_triangles()
    uv = np.array([d.uv for d in me.uv_layers[0].data])
    tris = [(np.array([uv[l] for l in t.loops]) * size, same[list(t.vertices)]) for t in me.loop_triangles]
    acc.pop("RESTO", None)
    merged = {}
    for r, layer in acc.items():
        v = np.bincount(same, layer, k) / np.bincount(same, count, k).clip(1)
        for _ in range(rounds):
            v = 0.4 * v + 0.6 * (np.bincount(e[:, 0], v[e[:, 1]], k) + np.bincount(e[:, 1], v[e[:, 0]], k)) / deg
        merged[r] = v
    keys = list(merged)
    vals = np.stack([merged[r] for r in keys], 1)
    img = np.zeros((size, size, len(keys)), np.float32)
    done = np.zeros((size, size), bool)
    for q, vi in tris:
        lo, hi = np.floor(q.min(0) - 0.5).astype(int).clip(0, size - 1), np.ceil(q.max(0) + 0.5).astype(int).clip(0, size - 1)
        gx, gy = np.meshgrid(np.arange(lo[0], hi[0] + 1) + 0.5, np.arange(lo[1], hi[1] + 1) + 0.5)
        d = (q[1, 1] - q[2, 1]) * (q[0, 0] - q[2, 0]) + (q[2, 0] - q[1, 0]) * (q[0, 1] - q[2, 1])
        if abs(d) < 1e-9:
            continue
        a = ((q[1, 1] - q[2, 1]) * (gx - q[2, 0]) + (q[2, 0] - q[1, 0]) * (gy - q[2, 1])) / d
        b = ((q[2, 1] - q[0, 1]) * (gx - q[2, 0]) + (q[0, 0] - q[2, 0]) * (gy - q[2, 1])) / d
        c = 1 - a - b
        ok = (a > -0.02) & (b > -0.02) & (c > -0.02)
        yy, xx = (gy[ok] - 0.5).astype(int), (gx[ok] - 0.5).astype(int)
        img[yy, xx] = a[ok, None] * vals[vi[0]] + b[ok, None] * vals[vi[1]] + c[ok, None] * vals[vi[2]]
        done[yy, xx] = True
    for _ in range(6):  # Margine attorno alle isole, contro le righe scure sui tagli.
        for ax, st in ((0, 1), (0, -1), (1, 1), (1, -1)):
            near = np.roll(done, st, ax) & ~done
            img[near] = np.roll(img, st, ax)[near]
            done |= near
    os.makedirs(folder, exist_ok=True)
    out = []
    for i, r in enumerate(keys):
        m = np.clip((img[..., i] - 0.12) / 0.62, 0, 1)
        m = m * m * (3 - 2 * m)
        if m.max() > 0.25:
            np.save(os.path.join(folder, f"{atlas}_{r}.npy"), (m[::-1] * 255).astype(np.uint8))
            out.append(r)
    print("MASCHERE", atlas, out)


def split_suit(suit):
    """Divide maglietta e pantaloni, poi accorcia i pantaloni e chiude l'orlo."""
    bm = bmesh.new()
    bm.from_mesh(suit.data)
    layer, fold = (bm.faces.layers.int.new(n) for n in ("pantaloni", "risvolto"))
    layer = bm.faces.layers.int["pantaloni"]
    seen = set()
    parts = []
    for v in bm.verts:
        if v in seen:
            continue
        stack, part = [v], []
        seen.add(v)
        while stack:
            a = stack.pop()
            part.append(a)
            for e in a.link_edges:
                b = e.other_vert(a)
                if b not in seen:
                    seen.add(b)
                    stack.append(b)
        parts.append(part)
    info = []
    for part in parts:
        z = [v.co.z for v in part]
        info.append((len(part), round(min(z), 2), round(max(z), 2)))
        if min(z) < 0.75:
            for f in {f for v in part for f in v.link_faces}:
                f[layer] = 1
    print("ABITO parti", info)
    legs = [f for f in bm.faces if f[layer] == 1]
    geom = list({v for f in legs for v in f.verts}) + list({e for f in legs for e in f.edges}) + legs
    cut = bmesh.ops.bisect_plane(bm, geom=geom, plane_co=(0, 0, HEM), plane_no=(0, 0, -1), clear_outer=True)
    # Pantaloncini morbidi: l'orlo si allarga un po' rispetto alla gamba.
    for v in {v for f in bm.faces if f[layer] == 1 for v in f.verts}:
        k = max(0.0, 1 - (v.co.z - HEM) / 0.22)
        if k > 0:
            cx = 0.146 if v.co.x > 0 else -0.146
            v.co.x += (v.co.x - cx) * 0.10 * k
            v.co.y += (v.co.y + 0.02) * 0.10 * k
    rim = [e for e in cut["geom_cut"] if isinstance(e, bmesh.types.BMEdge)]
    outer = set(bm.faces)
    for inset, lift in ((0.05, 0.0), (0.02, 0.035)):
        r = bmesh.ops.extrude_edge_only(bm, edges=rim)
        for v in (g for g in r["geom"] if isinstance(g, bmesh.types.BMVert)):
            cx = 0.15 if v.co.x > 0 else -0.15
            v.co += Vector(((cx - v.co.x) * inset, (-0.02 - v.co.y) * inset, lift))
        rim = [g for g in r["geom"] if isinstance(g, bmesh.types.BMEdge)]
    for f in bm.faces:
        f.material_index = 0
        f[fold] = int(f not in outer)
    bm.normal_update()
    bm.to_mesh(suit.data)
    bm.free()


def soften_weights(obj, bones, rounds=14):
    """Sfuma i pesi lungo la stoffa: senza, l'ascella e il cavallo si strappano a braccia o gambe alzate."""
    me = obj.data
    names = [g.name for g in obj.vertex_groups]
    W = np.zeros((len(me.vertices), len(names)))
    for v in me.vertices:
        for g in v.groups:
            if names[g.group] in bones:
                W[v.index, g.group] = g.weight
    _, same = np.unique(np.round([v.co for v in me.vertices], 5), axis=0, return_inverse=True)
    same = same.ravel()
    k = same.max() + 1
    A = np.zeros((k, W.shape[1]))
    np.add.at(A, same, W)
    A /= A.sum(1, keepdims=True).clip(1e-9)
    e = np.unique(np.sort(same[np.array([tuple(x.vertices) for x in me.edges])], axis=1), axis=0)
    e = e[e[:, 0] != e[:, 1]]
    deg = np.bincount(e.ravel(), minlength=k).clip(1)[:, None]
    for _ in range(rounds):
        B = np.zeros_like(A)
        np.add.at(B, e[:, 0], A[e[:, 1]])
        np.add.at(B, e[:, 1], A[e[:, 0]])
        A = 0.4 * A + 0.6 * B / deg
    cut = np.sort(A, axis=1)[:, -4][:, None]  # quattro ossa per punto, come nel formato finale
    A = np.where(A >= cut, A, 0)
    A = (A / A.sum(1, keepdims=True))[same]
    for i, g in enumerate(obj.vertex_groups):
        g.remove(range(len(me.vertices)))
        for v in np.nonzero(A[:, i] > 1e-3)[0]:
            g.add([int(v)], float(A[v, i]), "REPLACE")


def hide_covered(body, suit):
    """Toglie la pelle ben coperta dai vestiti: con il movimento non deve spuntare."""
    tree = BVHTree.FromObject(suit, bpy.context.evaluated_depsgraph_get())
    bm = bmesh.new()
    bm.from_mesh(body.data)
    mark = bm.verts.layers.int.new("coperta")  # prima di raccogliere i vertici: li invalida
    covered = set()
    for v in bm.verts:
        hit = tree.ray_cast(v.co - v.normal * 0.004, v.normal, 0.09)
        if hit[0] is not None:
            covered.add(v)
    # Pieghe di ascella e cavallo: il raggio le manca, ma sono isolotti circondati da pelle coperta.
    seen = set(covered)
    for v in bm.verts:
        if v in seen:
            continue
        stack, island = [v], []
        seen.add(v)
        while stack:
            a = stack.pop()
            island.append(a)
            for b in (e.other_vert(a) for e in a.link_edges):
                if b not in seen:
                    seen.add(b)
                    stack.append(b)
        if len(island) < 250:
            print("PELLE isolotto", len(island), [round(c, 2) for c in island[0].co])
            covered |= set(island)
    under = set(covered)
    for _ in range(2):
        covered -= {v for v in covered if any(e.other_vert(v) not in covered for e in v.link_edges)}
    # Il margine rimasto sotto la stoffa serve al controllo: in movimento non deve bucarla.
    for v in under - covered:
        v[mark] = 1
    removed = len(covered)
    bmesh.ops.delete(bm, geom=list(covered), context="VERTS")
    bm.to_mesh(body.data)
    bm.free()
    return removed


def build(mh, tex):
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    macro = TargetService.get_default_macro_info_dict()
    macro.update(gender=1.0, muscle=0.62, weight=0.45, height=0.55)
    # Le altre proporzioni restano quelle predefinite: le pose sono calcolate su questo scheletro.
    body = HumanService.create_human(macro_detail_dict=macro)
    rig = HumanService.add_builtin_rig(body, "game_engine")
    add = lambda path, kind: HumanService.add_mhclo_asset(f"{mh}/{path}.mhclo", body, asset_type=kind, subdiv_levels=0, material_type="NONE")  # noqa: E731
    suit = add("clothes/male_casualsuit06/male_casualsuit06", "Clothes")
    extra = {
        "OCCHI": add("eyes/high-poly/high-poly", "Eyes"), "SOPRACCIGLIA": add("eyebrows/eyebrow001/eyebrow001", "Eyebrows"),
        "CIGLIA": add("eyelashes/eyelashes01/eyelashes01", "Eyelashes"), "CAPELLI": add("hair/short02/short02", "Hair"),
    }
    # Il corpo tiene solo la pelle, senza la geometria di servizio ne' i tagli previsti per i jeans.
    for m in list(body.modifiers):
        body.modifiers.remove(m)
    keep = body.vertex_groups["body"].index
    for o in (body, suit, *extra.values()):
        bake(o)
    bm = bmesh.new()
    bm.from_mesh(body.data)
    dl = bm.verts.layers.deform.active
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if keep not in v[dl]], context="VERTS")
    bm.to_mesh(body.data)
    bm.free()
    split_suit(suit)
    sub = suit.modifiers.new("Morbido", "SUBSURF")
    sub.levels = sub.render_levels = 1
    sub.boundary_smooth = "ALL"
    bake(suit, drop=())
    flags = suit.data.attributes["pantaloni"].data
    kind = lambda poly: "PANTALONI" if flags[poly.index].value else "MAGLIA"  # noqa: E731
    regions = Regions(rig)
    soften_weights(suit, regions.h)
    looks = {
        "PELLE": dict(base="pelle_base.jpg", normal="pelle_nor.jpg", rough=0.52, nstrength=0.6),
        "MAGLIA": dict(base="maglia_base.jpg", normal="stoffa_nor.jpg", rough=0.86),
        "PANTALONI": dict(base="pantaloni_base.jpg", normal="stoffa_nor.jpg", rough=0.80),
    }
    folder = os.path.join(tex, "maschere")
    muscle_masks(suit, regions, "STOFFA", folder)
    muscle_masks(body, regions, "PELLE", folder)
    suit.data.materials.clear()
    for n in ("MAGLIA", "PANTALONI"):
        suit.data.materials.append(material(n, tex, **looks[n]))
    for p in suit.data.polygons:
        p.material_index = int(kind(p) == "PANTALONI")
    body.data.materials.clear()
    body.data.materials.append(material("PELLE", tex, **looks["PELLE"]))
    for p in body.data.polygons:
        p.material_index = 0
    print("PELLE coperta tolta", hide_covered(body, suit))
    small = {
        "OCCHI": dict(base="occhi.png", alpha="taglia", rough=0.12), "SOPRACCIGLIA": dict(base="sopracciglia.png", alpha="sfuma", rough=0.8),
        "CIGLIA": dict(base="ciglia.png", alpha="sfuma", rough=0.8), "CAPELLI": dict(base="capelli.png", alpha="taglia", rough=0.75),
    }
    for n, o in extra.items():
        o.data.materials.clear()
        o.data.materials.append(material(n, tex, **small[n]))
        for p in o.data.polygons:
            p.material_index = 0
    bones = {b.name for b in rig.data.bones}
    parts = [body, suit, *extra.values()]
    for o in parts:
        for g in list(o.vertex_groups):
            if g.name not in bones:
                o.vertex_groups.remove(g)
        for p in o.data.polygons:
            p.use_smooth = True
        o.select_set(True)
        print("PARTE", o.name, len(o.data.vertices), "senza peso", sum(1 for v in o.data.vertices if not v.groups))
    rig.select_set(False)
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.join()
    body.name = body.data.name = "Corpo"
    rig.name = "Scheletro"
    body.parent = rig
    body.modifiers.new("Armatura", "ARMATURE").object = rig
    return body, rig


def studio(hdr):
    """Luce ambientale della stanza vera, per anteprime e miniature. Restituisce la funzione che la fa ruotare con la stanza."""
    scene = bpy.context.scene
    for e in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
        try:
            scene.render.engine = e
            break
        except TypeError:
            pass
    world = scene.world or bpy.data.worlds.new("Mondo")
    scene.world = world
    world.use_nodes = True
    nt = world.node_tree
    env, turn, pos = (nt.nodes.new("ShaderNode" + n) for n in ("TexEnvironment", "Mapping", "TexCoord"))
    env.image = bpy.data.images.load(hdr)
    nt.links.new(pos.outputs["Generated"], turn.inputs["Vector"])
    nt.links.new(turn.outputs["Vector"], env.inputs["Vector"])
    back = next(n for n in nt.nodes if n.type == "BACKGROUND")
    back.inputs["Strength"].default_value = 1.0
    nt.links.new(env.outputs["Color"], back.inputs["Color"])
    sun = bpy.data.objects.new("Sole", bpy.data.lights.new("Sole", "SUN"))
    sun.data.energy, sun.data.angle, sun.data.color = 2.6, 0.10, (1.0, 0.93, 0.84)
    scene.collection.objects.link(sun)
    scene.render.film_transparent = True

    def rotate(degrees):
        # La finestra della fotografia sta a un quarto dell'immagine; quella della stanza verso -X.
        turn.inputs["Rotation"].default_value = (0, 0, math.radians(-90 - degrees))
        d = Matrix.Rotation(math.radians(degrees), 3, "Z") @ Vector((0.62, 0.32, -0.72))
        sun.rotation_euler = d.to_track_quat("-Z", "Y").to_euler()

    rotate(0)
    return rotate


if __name__ == "__main__":
    args = sys.argv[sys.argv.index("--") + 1:]
    body, rig = build(args[0], args[1])
    lo = min(v.co.z for v in body.data.vertices)
    print("PERSONA", len(body.data.vertices), "vertici", len(body.data.polygons), "facce, minimo", round(lo, 3), [m.name for m in body.data.materials])
    bpy.ops.file.pack_all()
    bpy.ops.wm.save_as_mainfile(filepath=args[2])
    if len(args) > 4:
        studio(args[3])
        scene = bpy.context.scene
        cam = bpy.data.objects.new("C", bpy.data.cameras.new("C"))
        scene.collection.objects.link(cam)
        scene.camera, cam.data.lens = cam, 60
        for i, (yaw, target, dist, w, h) in enumerate(((25, 0.92, 4.6, 700, 1000), (155, 0.92, 4.6, 700, 1000), (30, 1.62, 1.1, 700, 1000))):
            a = math.radians(yaw)
            d = Vector((math.sin(a), -math.cos(a), 0.08)).normalized()
            cam.location, cam.rotation_euler = Vector((0, 0, target)) + d * dist, d.to_track_quat("Z", "Y").to_euler()
            scene.render.resolution_x, scene.render.resolution_y = w, h
            scene.render.filepath = args[4].replace(".png", f"_{i}.png")
            bpy.ops.render.render(write_still=True)
