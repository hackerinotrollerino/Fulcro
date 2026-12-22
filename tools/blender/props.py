"""Stanza e oggetti di scena. Ogni oggetto segue un osso proprio, cosi' le clip decidono dove sta."""
import math
import os

import bmesh
import bpy
from mathutils import Matrix, Vector

PROPS = ("stanza", "sedia", "tavolo", "tappetino", "cuscino", "elastico_a", "elastico_b")
HALF, HEIGHT = 2.4, 2.6  # mezza larghezza e altezza della stanza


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


def room(rig, tex):
    look("PARQUET", tex, "laminate_floor_02_diff.jpg", "laminate_floor_02_nor.jpg", "laminate_floor_02_rough.jpg", single=True, nstrength=0.5)
    look("PARETE", tex, color=(0.74, 0.70, 0.63), roughness=0.95, single=True)
    look("PARETE_ACCENTO", tex, color=(0.40, 0.47, 0.45), roughness=0.95, single=True)
    look("LEGNO_BIANCO", tex, color=(0.86, 0.85, 0.82), roughness=0.45, single=True)
    look("CIELO", tex, color=(0.05, 0.05, 0.05), emit=(0.80, 0.90, 1.0), single=True)
    look("QUADRO", tex, color=(0.62, 0.40, 0.22), roughness=0.9, single=True)
    b = Builder("Stanza", ["PARQUET", "PARETE", "PARETE_ACCENTO", "LEGNO_BIANCO", "CIELO", "QUADRO"])
    h, t, z = HALF, HEIGHT, -0.010
    b.quad("stanza", "PARQUET", ((-h, -h, z), (h, -h, z), (h, h, z), (-h, h, z)), 1.9)
    b.quad("stanza", "PARETE", ((-h, h, z), (h, h, z), (h, h, t), (-h, h, t)))       # parete per gli esercizi al muro
    b.quad("stanza", "PARETE", ((h, h, z), (h, -h, z), (h, -h, t), (h, h, t)))
    b.quad("stanza", "PARETE", ((h, -h, z), (-h, -h, z), (-h, -h, t), (h, -h, t)))
    y0, y1, z0, z1 = -0.85, 0.75, 0.85, 2.15                                         # finestra
    for c in (((-h, -h, z), (-h, y0, z), (-h, y0, t), (-h, -h, t)), ((-h, y1, z), (-h, h, z), (-h, h, t), (-h, y1, t)),
              ((-h, y0, z), (-h, y1, z), (-h, y1, z0), (-h, y0, z0)), ((-h, y0, z1), (-h, y1, z1), (-h, y1, t), (-h, y0, t))):
        b.quad("stanza", "PARETE_ACCENTO", c)
    b.quad("stanza", "CIELO", ((-h - 0.10, y0, z0), (-h - 0.10, y1, z0), (-h - 0.10, y1, z1), (-h - 0.10, y0, z1)))

    def panel(a, c, n, height, thick, base=0.0):
        """Listello sottile visibile solo dall'interno."""
        a, c, n = Vector(a), Vector(c), Vector(n)
        up = Vector((0, 0, height))
        p, q = a + n * thick + Vector((0, 0, base)), c + n * thick + Vector((0, 0, base))
        b.quad("stanza", "ZOCCOLO", (p, q, q + up, p + up))
        b.quad("stanza", "ZOCCOLO", (p + up, q + up, q + up - n * thick, p + up - n * thick))

    look("ZOCCOLO", tex, color=(0.86, 0.85, 0.82), roughness=0.45, single=True)
    b.mats.append("ZOCCOLO")
    panel((-h, h, z), (h, h, z), (0, -1, 0), 0.09, 0.015)
    panel((h, h, z), (h, -h, z), (-1, 0, 0), 0.09, 0.015)
    panel((h, -h, z), (-h, -h, z), (0, 1, 0), 0.09, 0.015)
    panel((-h, -h, z), (-h, h, z), (1, 0, 0), 0.09, 0.015)
    f = 0.055
    for c, s in (((y0, (z0 + z1) / 2), (f, z1 - z0 + f)), ((y1, (z0 + z1) / 2), (f, z1 - z0 + f)), (((y0 + y1) / 2, (z0 + z1) / 2), (f, z1 - z0)),
                 (((y0 + y1) / 2, z0), (y1 - y0, f)), (((y0 + y1) / 2, z1), (y1 - y0, f))):
        b.box("stanza", "LEGNO_BIANCO", (-h - 0.04, c[0], c[1]), (0.09, s[0], s[1]), 0.006, 1, only=(1, 0, 0))
    b.box("stanza", "LEGNO_BIANCO", (-h + 0.05, (y0 + y1) / 2, z0 - 0.03), (0.18, y1 - y0 + 0.16, 0.035), 0.006, 1, only=(1, 0, 0))
    # Un quadro semplice, lontano dalla zona degli esercizi.
    b.box("stanza", "LEGNO_BIANCO", (1.55, h - 0.012, 1.62), (0.52, 0.024, 0.70), 0.004, 1, only=(0, -1, 0))
    b.quad("stanza", "QUADRO", ((1.34, h - 0.026, 1.32), (1.76, h - 0.026, 1.32), (1.76, h - 0.026, 1.92), (1.34, h - 0.026, 1.92)))
    return b.done(rig)


def chair(rig, path):
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=path)
    new = [o for o in bpy.data.objects if o not in before]
    mesh = [o for o in new if o.type == "MESH"]
    bpy.ops.object.select_all(action="DESELECT")
    for o in mesh:
        o.select_set(True)
    bpy.context.view_layer.objects.active = mesh[0]
    if len(mesh) > 1:
        bpy.ops.object.join()
    o = mesh[0]
    me = o.data
    me.transform(o.matrix_world)
    o.parent = None
    o.matrix_world.identity()
    for x in new:
        if x is not o and x.name in bpy.data.objects:
            bpy.data.objects.remove(x)
    top = max(v.co.z for v in me.vertices)
    back = sum((v.co for v in me.vertices if v.co.z > top * 0.8), Vector()) / max(1, sum(1 for v in me.vertices if v.co.z > top * 0.8))
    yaw = math.atan2(back.x, back.y)  # lo schienale deve stare verso +Y
    me.transform(Matrix.Rotation(yaw, 4, "Z"))
    hit = o.ray_cast(Vector((0, 0, 3)), Vector((0, 0, -1)))
    seat = hit[1].z
    me.transform(Matrix.Scale(0.45 / seat, 4))
    top = max(v.co.z for v in me.vertices)
    for v in me.vertices:  # schienale basso: deve finire sotto le scapole
        if v.co.z > 0.46:
            v.co.z = 0.46 + (v.co.z - 0.46) * (0.865 - 0.46) / (top - 0.46)
    face = o.ray_cast(Vector((0, -0.05, 0.74)), Vector((0, 1, 0)))
    y = face[1].y if face[0] else max(v.co.y for v in me.vertices) - 0.04
    me.transform(Matrix.Translation((0, 0.085 - y, 0)))
    xs, ys = [v.co.x for v in me.vertices], [v.co.y for v in me.vertices]
    print("SEDIA seduta", round(seat, 3), "schienale colpito", face[0], "ingombro", round(max(xs) - min(xs), 2), round(min(ys), 2), round(max(ys), 2))
    o.name = me.name = "Sedia"
    me.materials[0].name = "SEDIA"
    o.vertex_groups.clear()
    dress(o, rig)
    o.vertex_groups["sedia"].add(range(len(me.vertices)), 1.0, "REPLACE")
    return o


def objects(rig, tex):
    look("ROVERE", tex, "oak_veneer_01_diff.jpg", "oak_veneer_01_nor.jpg", "oak_veneer_01_rough.jpg", nstrength=0.4)
    look("METALLO", tex, color=(0.05, 0.05, 0.055), roughness=0.45)
    look("TAPPETO", tex, color=(0.16, 0.24, 0.29), roughness=0.95)
    look("FODERA", tex, color=(0.72, 0.67, 0.58), roughness=0.95)
    look("GOMMA", tex, color=(0.80, 0.62, 0.10), roughness=0.6)
    b = Builder("Oggetti", ["ROVERE", "METALLO", "TAPPETO", "FODERA", "GOMMA"])
    b.box("tavolo", "ROVERE", (0, 0, 0.722), (1.35, 0.72, 0.036), 0.007, 3)
    for x in (-0.60, 0.60):
        for y in (-0.29, 0.29):
            b.box("tavolo", "METALLO", (x, y, 0.352), (0.045, 0.045, 0.704), 0.005, 2)
        b.box("tavolo", "METALLO", (x, 0, 0.685), (0.035, 0.56, 0.035), 0.004, 1)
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
        b.finish(r["verts"], n, "GOMMA", smooth=True)
    return b.done(rig)


def build(rig, tex, chair_path):
    return [room(rig, tex), objects(rig, tex), chair(rig, chair_path)]
