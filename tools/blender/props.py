"""Palco e oggetti di scena. Ogni oggetto segue un osso proprio, cosi' le clip decidono dove sta."""
import math
import os

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector

PROPS = ("muro", "sedia", "tavolo", "tappetino", "cuscino", "elastico_a", "elastico_b")
FLOOR = 1.9  # raggio del pavimento, che svanisce verso il bordo


def look(name, tex, base=None, normal=None, rough=None, color=(0.8, 0.8, 0.8), roughness=0.7, emit=None, single=False, nstrength=0.8):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = roughness
    mat.diffuse_color = (*color, 1)

    def image(path, data=False):
        t = nt.nodes.new("ShaderNodeTexImage")
        t.image = bpy.data.images.load(path if os.path.isabs(path) else os.path.join(tex, path), check_existing=True)
        if data:
            t.image.colorspace_settings.name = "Non-Color"
        return t

    if base:
        nt.links.new(image(base).outputs["Color"], b.inputs["Base Color"])
    if rough:
        # glTF legge la ruvidita' dal canale verde.
        s = nt.nodes.new("ShaderNodeSeparateColor")
        nt.links.new(image(rough, True).outputs["Color"], s.inputs[0])
        nt.links.new(s.outputs["Green"], b.inputs["Roughness"])
    if normal:
        n = nt.nodes.new("ShaderNodeNormalMap")
        n.inputs["Strength"].default_value = nstrength
        nt.links.new(image(normal, True).outputs["Color"], n.inputs["Color"])
        nt.links.new(n.outputs["Normal"], b.inputs["Normal"])
    if emit:
        b.inputs["Emission Color"].default_value = (*emit, 1)
        b.inputs["Emission Strength"].default_value = 1.0
    mat.use_backface_culling = single
    return mat


class Builder:
    def __init__(self, name, mats):
        self.bm, self.name, self.mats = bmesh.new(), name, mats
        self.uv, self.dl = self.bm.loops.layers.uv.new("UVMap"), self.bm.verts.layers.deform.verify()

    def finish(self, verts, prop, mat, scale=1.0, smooth=False):
        """Peso sull'osso, materiale e UV in metri sulla faccia piu' vicina agli assi."""
        verts = [v for v in verts if v.is_valid]
        for v in verts:
            v[self.dl][PROPS.index(prop)] = 1.0
        for f in {f for v in verts for f in v.link_faces}:
            f.material_index, f.smooth = self.mats.index(mat), smooth
            f.normal_update()
            n = [abs(c) for c in f.normal]
            ax = n.index(max(n))
            for l in f.loops:
                c = l.vert.co
                u, w = ((c.y, c.z), (c.x, c.z), (c.x, c.y))[ax]
                l[self.uv].uv = (u / scale, w / scale)

    def box(self, prop, mat, center, size, bevel=0.0, segments=2, scale=1.0, smooth=False, only=None):
        r = bmesh.ops.create_cube(self.bm, size=1, matrix=Matrix.Translation(center) @ Matrix.Diagonal((*size, 1)))
        verts = set(r["verts"])
        if bevel:
            edges = {e for v in verts for e in v.link_edges}
            b = bmesh.ops.bevel(self.bm, geom=list(edges), offset=bevel, segments=segments, profile=0.6, affect="EDGES")
            verts = {v for v in verts if v.is_valid} | set(b["verts"])
        self.finish(verts, prop, mat, scale, smooth or bool(bevel))
        if only:
            faces = {f for v in verts for f in v.link_faces}
            hidden = [f for f in faces if f.normal.dot(Vector(only)) < 0.3]
            bmesh.ops.delete(self.bm, geom=hidden, context="FACES")

    def quad(self, prop, mat, corners, scale=1.0):
        vs = [self.bm.verts.new(c) for c in corners]
        self.bm.faces.new(vs)
        self.finish(vs, prop, mat, scale)

    def done(self, rig):
        me = bpy.data.meshes.new(self.name)
        self.bm.to_mesh(me)
        self.bm.free()
        for m in self.mats:
            me.materials.append(bpy.data.materials[m])
        o = bpy.data.objects.new(self.name, me)
        bpy.context.scene.collection.objects.link(o)
        return dress(o, rig)


def dress(o, rig):
    for n in PROPS:
        if n not in o.vertex_groups:
            o.vertex_groups.new(name=n)
    o.parent = rig
    o.modifiers.new("Armatura", "ARMATURE").object = rig
    return o


def studio(rig, tex):
    """Un pavimento che sfuma nel colore della schermata e una parete liscia per gli esercizi al muro. I colori li mette l'app."""
    look("PAVIMENTO", tex, color=(0.80, 0.80, 0.80), roughness=0.85)
    look("PARETE", tex, color=(0.80, 0.80, 0.80), roughness=0.9, single=True)
    nt = bpy.data.materials["PAVIMENTO"].node_tree
    n = 256
    x, y = np.meshgrid((np.arange(n) + 0.5) / n * 2 - 1, (np.arange(n) + 0.5) / n * 2 - 1)
    r = np.clip((np.hypot(x, y) - 0.30) / 0.68, 0, 1)
    px = np.ones((n, n, 4))
    px[..., 3] = 1 - r * r * (3 - 2 * r)
    img = bpy.data.images.new("sfumatura", n, n, alpha=True)
    img.pixels = px.ravel().tolist()
    img.pack()
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image = img
    bsdf = next(k for k in nt.nodes if k.type == "BSDF_PRINCIPLED")
    nt.links.new(t.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(t.outputs["Alpha"], bsdf.inputs["Alpha"])
    bpy.data.materials["PAVIMENTO"].surface_render_method = "BLENDED"

    me = bpy.data.meshes.new("Pavimento")
    f, z = FLOOR, -0.010
    me.from_pydata([(-f, -f, z), (f, -f, z), (f, f, z), (-f, f, z)], [], [(0, 1, 2, 3)])
    me.uv_layers.new().data.foreach_set("uv", [0, 0, 1, 0, 1, 1, 0, 1])
    me.materials.append(bpy.data.materials["PAVIMENTO"])
    floor = bpy.data.objects.new("Pavimento", me)
    bpy.context.scene.collection.objects.link(floor)

    # Parete: guarda verso -Y, angoli tondi in alto, si vede solo da davanti.
    b = Builder("Parete", ["PARETE"])
    w, h, k = 1.15, 2.25, 0.16
    ring = [(-w, 0, -0.010), (w, 0, -0.010)]
    for cx, a0 in ((w - k, 0), (k - w, 90)):
        ring += [(cx + k * math.cos(math.radians(a0 + t)), 0, h - k + k * math.sin(math.radians(a0 + t))) for t in range(0, 91, 6)]
    b.quad("muro", "PARETE", ring)
    return [floor, b.done(rig)]


def chair(b):
    """Sedia semplice e stabile: seduta a 45 cm, schienale curvo che finisce a meta' schiena."""
    def tube(p, q, r0, r1):
        d = Vector(q) - Vector(p)
        M = Matrix.Translation((Vector(p) + Vector(q)) / 2) @ d.to_track_quat("Z", "Y").to_matrix().to_4x4()
        c = bmesh.ops.create_cone(b.bm, cap_ends=True, segments=24, radius1=r0, radius2=r1, depth=d.length, matrix=M)
        b.finish(c["verts"], "sedia", "METALLO", smooth=True)

    b.box("sedia", "ROVERE", (0, -0.015, 0.439), (0.43, 0.41, 0.022), 0.010, 4)
    for x in (-1, 1):
        tube((x * 0.175, -0.175, 0.430), (x * 0.205, -0.205, -0.008), 0.015, 0.011)
        tube((x * 0.170, 0.150, 0.430), (x * 0.200, 0.215, -0.008), 0.015, 0.011)
        tube((x * 0.170, 0.150, 0.430), (x * 0.172, 0.118, 0.800), 0.013, 0.011)
        tube((x * 0.171, -0.160, 0.418), (x * 0.171, 0.150, 0.418), 0.010, 0.010)
    # Schienale: una tavola piegata a vapore.
    n, w, z0, z1, t = 28, 0.205, 0.650, 0.852, 0.013
    verts = []
    for side in (0, 1):
        for z in np.linspace(z0, z1, 13):
            row = []
            for u in np.linspace(-1, 1, n + 1):
                k = (z - z0) / (z1 - z0) * 2 - 1
                edge = max(0.0, 1 - max(0.0, (abs(u) ** 6 + abs(k) ** 6) - 0.55) / 0.9)
                y = 0.093 + 0.055 * (k + 1) * 0.12 - 0.030 * u * u + (t if side else 0) + (0.5 - side) * t * (1 - edge)
                row.append(b.bm.verts.new((u * w * (1 - 0.03 * abs(k) ** 6), y, z0 + (z - z0) * (1 - 0.0) + 0.0 * u)))
            verts.append(row)
    m = 13
    for g in (0, m):
        for i in range(m - 1):
            for j in range(n):
                q = (verts[g + i][j], verts[g + i][j + 1], verts[g + i + 1][j + 1], verts[g + i + 1][j])
                b.bm.faces.new(q if g == 0 else q[::-1])
    for i in range(m - 1):
        for j in (0, n):
            q = (verts[i][j], verts[i + 1][j], verts[m + i + 1][j], verts[m + i][j])
            b.bm.faces.new(q if j == 0 else q[::-1])
    for j in range(n):
        for i in (0, m - 1):
            q = (verts[i][j], verts[m + i][j], verts[m + i][j + 1], verts[i][j + 1])
            b.bm.faces.new(q if i == 0 else q[::-1])
    b.finish([v for r in verts for v in r], "sedia", "ROVERE", smooth=True)


def objects(rig, tex):
    look("ROVERE", tex, "oak_veneer_01_diff.jpg", "oak_veneer_01_nor.jpg", "oak_veneer_01_rough.jpg", nstrength=0.4)
    look("METALLO", tex, color=(0.05, 0.05, 0.055), roughness=0.45)
    look("TAPPETO", tex, color=(0.16, 0.24, 0.29), roughness=0.95)
    look("FODERA", tex, color=(0.72, 0.67, 0.58), roughness=0.95)
    look("ELASTICO", tex, color=(0.02, 0.33, 0.36), roughness=0.5)
    b = Builder("Oggetti", ["ROVERE", "METALLO", "TAPPETO", "FODERA", "ELASTICO"])
    b.box("tavolo", "ROVERE", (0, 0, 0.722), (1.35, 0.72, 0.036), 0.007, 3)
    for x in (-0.60, 0.60):
        for y in (-0.29, 0.29):
            b.box("tavolo", "METALLO", (x, y, 0.352), (0.045, 0.045, 0.704), 0.005, 2)
        b.box("tavolo", "METALLO", (x, 0, 0.685), (0.035, 0.56, 0.035), 0.004, 1)
    chair(b)
    # Tappetino con angoli arrotondati: la superficie e' a quota zero.
    r = bmesh.ops.create_circle(b.bm, cap_ends=True, segments=48, radius=0.06)
    for v in r["verts"]:
        v.co = Vector((v.co.x + math.copysign(0.27, v.co.x if abs(v.co.x) > 1e-6 else 1), v.co.y + math.copysign(0.87, v.co.y if abs(v.co.y) > 1e-6 else 1), 0))
    face = next(f for f in r["verts"][0].link_faces)
    ext = bmesh.ops.extrude_face_region(b.bm, geom=[face])
    low = [g for g in ext["geom"] if isinstance(g, bmesh.types.BMVert)]
    for v in low:
        v.co.z = -0.009
    bmesh.ops.recalc_face_normals(b.bm, faces=list({f for v in list(r["verts"]) + low for f in v.link_faces}))
    b.finish(list(r["verts"]) + low, "tappetino", "TAPPETO")
    # Cuscino: un cubo suddiviso e gonfiato, piu' basso al centro dove poggia la testa.
    first = len(b.bm.verts)
    c = bmesh.ops.create_cube(b.bm, size=1)
    bmesh.ops.subdivide_edges(b.bm, edges=list({e for v in c["verts"] for e in v.link_edges}), cuts=12, use_grid_fill=True)
    b.bm.verts.ensure_lookup_table()
    vs = [b.bm.verts[i] for i in range(first, len(b.bm.verts))]
    for v in vs:
        x, y, z = v.co * 2
        edge = max(0.0, (1 - abs(x) ** 4) * (1 - abs(y) ** 4)) ** 0.42
        v.co = Vector((x * 0.24 * (0.96 + 0.04 * edge), y * 0.165 * (0.95 + 0.05 * edge), 0.082 + z * (0.010 + 0.070 * edge)))
    bmesh.ops.recalc_face_normals(b.bm, faces=list({f for v in vs for f in v.link_faces}))
    b.finish(vs, "cuscino", "FODERA", smooth=True)
    for n in ("elastico_a", "elastico_b"):
        r = bmesh.ops.create_cone(b.bm, cap_ends=True, segments=14, radius1=1, radius2=1, depth=1, matrix=Matrix.Translation((0, 0, 0.5)))
        b.finish(r["verts"], n, "ELASTICO", smooth=True)
    return b.done(rig)


def build(rig, tex):
    return [*studio(rig, tex), objects(rig, tex)]
