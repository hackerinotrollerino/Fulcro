"""Crea il manichino di Fulcro: corpo MPFB (CC0) con scheletro e una regione di colore per gruppo muscolare.

Uso: blender --background --python mannequin.py -- uscita.blend [anteprima.png]
"""
import sys

import bpy
from mathutils import Vector
from bl_ext.blender_org.mpfb.services.humanservice import HumanService
from bl_ext.blender_org.mpfb.services.targetservice import TargetService

# Stessi nomi dell'enum Muscle in :core, piu' le parti neutre.
REGIONS = {
    "PELLE": (0.78, 0.66, 0.58), "SCARPE": (0.12, 0.13, 0.16),
    "COLLO": (0.78, 0.66, 0.58), "BRACCIA": (0.78, 0.66, 0.58), "POLPACCI": (0.78, 0.66, 0.58),
    "PETTO": (0.20, 0.36, 0.44), "SPALLE": (0.20, 0.36, 0.44), "DORSO_ALTO": (0.20, 0.36, 0.44),
    "DORSALI": (0.20, 0.36, 0.44), "ADDOME": (0.20, 0.36, 0.44), "OBLIQUI": (0.20, 0.36, 0.44),
    "LOMBARI": (0.20, 0.36, 0.44),
    "GLUTEI": (0.15, 0.17, 0.21), "FLESSORI_ANCA": (0.15, 0.17, 0.21),
    "QUADRICIPITI": (0.15, 0.17, 0.21), "FEMORALI": (0.15, 0.17, 0.21),
}


def build():
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    macro = TargetService.get_default_macro_info_dict()
    macro.update(gender=1.0, muscle=0.62, weight=0.45, height=0.55)
    body = HumanService.create_human(macro_detail_dict=macro)
    rig = HumanService.add_builtin_rig(body, "game_engine")
    bpy.context.view_layer.objects.active = body

    # Le forme parametriche vanno fissate prima di togliere la geometria di servizio.
    if body.data.shape_keys:
        body.shape_key_add(name="finale", from_mix=True)
        for k in list(body.data.shape_keys.key_blocks):
            if k.name != "finale":
                body.shape_key_remove(k)
        body.shape_key_remove(body.data.shape_keys.key_blocks["finale"])
    for m in list(body.modifiers):
        if m.type != "ARMATURE":
            body.modifiers.remove(m)
    group = body.vertex_groups["body"].index
    drop = [v.index for v in body.data.vertices if group not in {g.group for g in v.groups}]
    import bmesh
    bm = bmesh.new()
    bm.from_mesh(body.data)
    bm.verts.ensure_lookup_table()
    bmesh.ops.delete(bm, geom=[bm.verts[i] for i in drop], context="VERTS")
    bm.to_mesh(body.data)
    bm.free()
    bones = {b.name for b in rig.data.bones}
    for g in list(body.vertex_groups):
        if g.name not in bones:
            body.vertex_groups.remove(g)
    body.name, rig.name = "Corpo", "Scheletro"
    paint(body, rig)
    smooth_borders(body)
    for p in body.data.polygons:
        p.use_smooth = True
    return body, rig


def paint(body, rig):
    me = body.data
    me.materials.clear()
    slot = {}
    for name, color in REGIONS.items():
        mat = bpy.data.materials.new(name)
        mat.use_nodes = True
        bsdf = next(n for n in mat.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
        bsdf.inputs["Base Color"].default_value = (*color, 1)
        bsdf.inputs["Roughness"].default_value = 0.75
        mat.diffuse_color = (*color, 1)
        slot[name] = len(me.materials)
        me.materials.append(mat)
    names = {g.index: g.name for g in body.vertex_groups}
    head = {b.name: body.matrix_world.inverted() @ rig.matrix_world @ b.head_local for b in rig.data.bones}
    tail = {b.name: body.matrix_world.inverted() @ rig.matrix_world @ b.tail_local for b in rig.data.bones}

    def along(bone, p):
        d = tail[bone] - head[bone]
        return (p - head[bone]).dot(d) / d.length_squared

    chest_z = head["spine_03"].z
    for poly in me.polygons:
        w = {}
        for i in poly.vertices:
            for g in me.vertices[i].groups:
                w[names[g.group]] = w.get(names[g.group], 0) + g.weight
        bone = max(w, key=w.get) if w else "head"
        base, c = bone.rsplit("_", 1)[0] if bone[-2:] in ("_l", "_r") else bone, poly.center
        # Il manichino guarda verso -Y.
        back = poly.normal.y > 0.05
        if base == "head":
            r = "PELLE"
        elif base == "neck_01":
            r = "COLLO"
        elif base == "clavicle":
            r = "DORSO_ALTO" if back else "PETTO"
        elif base == "upperarm":
            r = "SPALLE" if along(bone, c) < 0.42 else "BRACCIA"
        elif base == "lowerarm":
            r = "BRACCIA"
        elif base == "spine_03":
            r = "DORSO_ALTO" if back else "PETTO"
        elif base == "spine_02":
            r = "DORSALI" if back else ("PETTO" if c.z > chest_z - 0.02 else "ADDOME")
        elif base == "spine_01":
            r = "LOMBARI" if back else "ADDOME"
        elif base == "pelvis":
            r = "GLUTEI" if back else "FLESSORI_ANCA"
        elif base == "thigh":
            t = along(bone, c)
            r = ("GLUTEI" if t < 0.2 else "FEMORALI") if back else ("FLESSORI_ANCA" if t < 0.12 else "QUADRICIPITI")
        elif base == "calf":
            r = "POLPACCI" if back else "PELLE"
        elif base in ("foot", "ball"):
            r = "SCARPE"
        else:
            r = "PELLE"
        if r == "ADDOME" and abs(c.x) > 0.095:
            r = "OBLIQUI"
        poly.material_index = slot[r]


def smooth_borders(body, rounds=25):
    """I confini fra regioni seguono le facce e verrebbero a scalini: li si liscia restando sulla superficie."""
    import bmesh
    from mathutils.bvhtree import BVHTree
    bm = bmesh.new()
    bm.from_mesh(body.data)
    # Prima le facce isolate prendono la regione dei vicini.
    for _ in range(3):
        for f in bm.faces:
            near = [g.material_index for e in f.edges for g in e.link_faces if g is not f]
            top = max(set(near), key=near.count) if near else f.material_index
            if near.count(top) >= 3:
                f.material_index = top
    tree = BVHTree.FromBMesh(bm)
    links = {}
    for e in bm.edges:
        if len(e.link_faces) == 2 and e.link_faces[0].material_index != e.link_faces[1].material_index:
            a, b = e.verts
            links.setdefault(a, []).append(b)
            links.setdefault(b, []).append(a)
    for _ in range(rounds):
        moved = {v: v.co.lerp((n[0].co + n[1].co) / 2, 0.5) for v, n in links.items() if len(n) == 2}
        for v, co in moved.items():
            v.co = tree.find_nearest(co)[0]
    bm.to_mesh(body.data)
    bm.free()


def preview(path, targets):
    scene = bpy.context.scene
    scene.render.engine = "BLENDER_WORKBENCH"
    scene.display.shading.light = "STUDIO"
    scene.display.shading.color_type = "MATERIAL"
    scene.display.shading.show_shadows = True
    scene.render.resolution_x, scene.render.resolution_y = 1500, 900
    scene.render.filepath = path
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    scene.collection.objects.link(cam)
    scene.camera = cam
    cam.data.type = "ORTHO"
    cam.data.ortho_scale = 3.3
    # Tre copie affiancate: davanti, tre quarti, dietro.
    for i, angle in enumerate((0.0, 0.8, 3.14159)):
        for o in targets:
            c = o.copy()
            c.modifiers.clear()
            c.parent = None
            c.matrix_world = o.matrix_world
            c.rotation_euler = (0, 0, angle)
            c.location = Vector((-1.1 + 1.1 * i, 0, 0))
            scene.collection.objects.link(c)
    for o in targets:
        o.hide_render = True
    cam.location, cam.rotation_euler = (0, -6, 0.88), (1.5708, 0, 0)
    bpy.ops.render.render(write_still=True)


if __name__ == "__main__":
    args = sys.argv[sys.argv.index("--") + 1:]
    body, rig = build()
    counts = {m.name: 0 for m in body.data.materials}
    for p in body.data.polygons:
        counts[body.data.materials[p.material_index].name] += 1
    unweighted = sum(1 for v in body.data.vertices if not v.groups)
    print("MANICHINO", len(body.data.vertices), "vertici, alto", round(body.dimensions.z, 3), "senza peso", unweighted, counts)
    bpy.ops.wm.save_as_mainfile(filepath=args[0])
    if len(args) > 1:
        preview(args[1], [body])
