"""Esporta manichino, oggetti e tutte le clip in un solo GLB. Uso: blender --background clip.blend --python export.py -- fulcro.glb"""
import sys

import bpy

out = sys.argv[sys.argv.index("--") + 1]
for o in bpy.data.objects:
    o.select_set(o.name in ("Corpo", "Oggetti", "Scheletro"))
bpy.data.objects["Scheletro"].animation_data.action = None
bpy.ops.export_scene.gltf(
    filepath=out, export_format="GLB", use_selection=True, export_yup=True, export_apply=False,
    export_animations=True, export_animation_mode="ACTIONS", export_force_sampling=False,
    export_optimize_animation_size=True, export_optimize_animation_keep_anim_armature=True,
    export_texcoords=False, export_normals=True, export_morph=False, export_cameras=False, export_lights=False,
    export_def_bones=False, export_all_influences=False, export_anim_single_armature=True,
)
