"""Esporta persona, stanza, oggetti e tutte le clip in un solo GLB. Uso: blender --background clip.blend --python export.py -- fulcro.glb"""
import sys

import bpy

out = sys.argv[sys.argv.index("--") + 1]
for o in bpy.data.objects:
    o.select_set(o.name in ("Corpo", "Oggetti", "Stanza", "Sedia", "Scheletro"))
bpy.data.objects["Scheletro"].animation_data.action = None
# Pelle e vestiti li tinge l'app, con i muscoli dell'esercizio: nel modello basta un segnaposto.
for name in ("PELLE", "MAGLIA", "PANTALONI"):
    nt = bpy.data.materials[name].node_tree
    b = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    small = bpy.data.images.new("tinta_" + name.lower(), 4, 4)
    small.pixels = [0.5, 0.5, 0.5, 1.0] * 16
    small.pack()
    b.inputs["Base Color"].links[0].from_node.image = small
bpy.ops.export_scene.gltf(
    filepath=out, export_format="GLB", use_selection=True, export_yup=True, export_apply=False,
    export_animations=True, export_animation_mode="ACTIONS", export_force_sampling=False,
    export_optimize_animation_size=True, export_optimize_animation_keep_anim_armature=True,
    export_texcoords=True, export_image_format="AUTO", export_jpeg_quality=88, export_normals=True, export_morph=False, export_cameras=False, export_lights=False,
    export_def_bones=False, export_all_influences=False, export_anim_single_armature=True,
)
