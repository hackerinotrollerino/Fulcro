"""Scrive inquadratura e miniatura di ogni esercizio.

Uso: blender --background clip.blend --python meta.py -- cartella_assets Catalog.kt cartella_texture luce.hdr [solo=a,b]
"""
import json
import math
import os
import re
import sys

import bpy
import numpy as np
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from clips import CLIPS  # noqa: E402

import human  # noqa: E402

out, catalog, tex, hdr = sys.argv[sys.argv.index("--") + 1:][:4]
only = sys.argv[-1].split("=")[1].split(",") if sys.argv[-1].startswith("solo=") else list(CLIPS)
body, rig = bpy.data.objects["Corpo"], bpy.data.objects["Scheletro"]
folder = os.path.join(tex, "maschere")
masks = {f[:-4]: np.load(os.path.join(folder, f))[::-1].astype(np.float32) / 255 for f in os.listdir(folder) if f.endswith(".npy")}
MUSCLES = {k.split("_", 1)[1] for k in masks}
muscles = {}
for block in open(catalog, encoding="utf-8").read().split("        Exercise(")[1:]:
    name = re.search(r'"([a-z_]+)"', block).group(1)
    sets = [re.findall(r"[A-Z_]+", s) for s in re.findall(r"setOf\(([A-Z_, ]+)\)", block)]
    known = [s for s in ([m for m in s if m in MUSCLES] for s in sets) if s]
    muscles[name] = (known[0], known[1] if len(known) > 1 else [])

rotate = human.studio(hdr)
scene = bpy.context.scene
scene.render.film_transparent = False
bpy.data.objects["Stanza"].visible_shadow = False
cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
scene.collection.objects.link(cam)
scene.camera, cam.data.lens = cam, 62
scene.render.resolution_x = scene.render.resolution_y = 384
scene.render.image_settings.file_format = "WEBP"
scene.render.image_settings.color_mode = "RGB"
scene.render.image_settings.quality = 84
scene.view_settings.exposure = 0.15

# Gli stessi colori dell'app (Muscles.kt), in sRGB con opacita'.
PRIMARY, SECONDARY = (0.91, 0.36, 0.09, 0.88), (0.94, 0.66, 0.34, 0.72)
tint = {}
for atlas, mats in (("PELLE", ["PELLE"]), ("STOFFA", ["MAGLIA", "PANTALONI"])):
    tint[atlas] = bpy.data.images.new("muscoli_" + atlas, 512, 512, alpha=True)
    tint[atlas].alpha_mode = "CHANNEL_PACKED"
    for m in mats:
        nt = bpy.data.materials[m].node_tree
        bsdf = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
        old = bsdf.inputs["Base Color"].links[0].from_socket
        t, mix = nt.nodes.new("ShaderNodeTexImage"), nt.nodes.new("ShaderNodeMixRGB")
        t.image = tint[atlas]
        nt.links.new(t.outputs["Alpha"], mix.inputs[0])
        nt.links.new(old, mix.inputs[1])
        nt.links.new(t.outputs["Color"], mix.inputs[2])
        nt.links.new(mix.outputs[0], bsdf.inputs["Base Color"])


def highlight(first, second):
    for atlas, img in tint.items():
        px = np.zeros((512, 512, 4), np.float32)
        px[..., :3] = PRIMARY[:3]
        for names, color in ((second, SECONDARY), (first, PRIMARY)):
            for n in names:
                m = masks.get(f"{atlas}_{n}")
                if m is not None:
                    m = m[..., None]
                    px[..., :3] = np.where(m > 0, px[..., :3] * (1 - m) + np.array(color[:3]) * m, px[..., :3])
                    px[..., 3:] = px[..., 3:] * (1 - m) + color[3] * m
        img.pixels.foreach_set(px.ravel())
        img.update()


views = {}
for name, c in CLIPS.items():
    act = bpy.data.actions[name]
    rig.animation_data.action = act
    rig.animation_data.action_slot = act.slots[0]
    count = int(act.frame_range[1])
    lo, hi = Vector((9, 9, 9)), Vector((-9, -9, -9))
    deps = bpy.context.evaluated_depsgraph_get()
    for i in range(7):
        scene.frame_set(round(count * i / 6))
        me = body.evaluated_get(deps).to_mesh()
        for v in list(me.vertices)[::15]:
            lo, hi = Vector(map(min, lo, v.co)), Vector(map(max, hi, v.co))
    mid, size = (lo + hi) / 2, (hi - lo).length
    # glTF ha Y in alto: (x, y, z) di Blender diventa (x, z, -y).
    views[name] = {"giro": c["view"], "centro": [round(v, 3) for v in (mid.x, mid.z, -mid.y)], "raggio": round(size / 2, 3),
                   "stanza": next((yaw for n, _, yaw in c["props"] if n == "muro"), 0)}
    if name not in only:
        continue
    highlight(*muscles[name])
    rotate(views[name]["stanza"])
    # Il fotogramma piu' riconoscibile e' quello della seconda posa chiave.
    scene.frame_set(round(c["keys"][min(2, len(c["keys"]) - 2)][0] * 15))
    yaw = math.radians(c["view"])
    d = Vector((math.sin(yaw), -math.cos(yaw), 0.25)).normalized()
    cam.location, cam.rotation_euler = mid + d * size * 1.66, d.to_track_quat("Z", "Y").to_euler()
    scene.render.filepath = os.path.join(out, "miniature", name + ".webp")
    bpy.ops.render.render(write_still=True)
if len(only) == len(CLIPS) or "mento_indietro" in only:
    json.dump(views, open(os.path.join(out, "viste.json"), "w"), indent=1)
print("META", len(views), "viste", {k: v for k, v in muscles.items() if not v[0]} or "muscoli ok")
