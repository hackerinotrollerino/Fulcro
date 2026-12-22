"""Disegna la luce da studio che circonda il robot: un pannello grande davanti a sinistra, uno di riempimento, due strisce dietro
che staccano le parti nere dallo sfondo. Uso: blender --background --python light.py -- luce.hdr

La colonna centrale dell'immagine e' davanti al robot; l'app gira la luce insieme all'inquadratura di partenza.
"""
import sys

import bpy
import numpy as np

W, H = 512, 256
az = (np.arange(W) + 0.5) / W * 360 - 180           # 0 davanti, positivo verso la sinistra del robot
el = 90 - (np.arange(H) + 0.5) / H * 180            # 90 in alto
A, E = np.meshgrid(az, el)


def panel(a, e, wide, tall, power, edge=5.0):
    """Pannello morbido: centro, mezza larghezza e mezza altezza in gradi."""
    d = np.abs((A - a + 180) % 360 - 180) * np.cos(np.radians(E.clip(-75, 75)))
    x = np.clip((wide - d) / edge + 0.5, 0, 1) * np.clip((tall - np.abs(E - e)) / edge + 0.5, 0, 1)
    return (x * x * (3 - 2 * x) * power)[..., None]


sky = np.interp(E, [-90, -12, 6, 90], [0.30, 0.42, 0.55, 0.78])[..., None] * np.array((0.97, 0.99, 1.04))
light = sky + panel(-38, 42, 26, 17, 7.0) * np.array((1.0, 0.985, 0.96)) + panel(52, 16, 15, 36, 1.7) * np.array((0.95, 0.98, 1.05))
light = light + panel(-138, 22, 7, 44, 9.0) + panel(138, 22, 7, 44, 9.0) + panel(0, 84, 40, 9, 2.2)
print("LUCE media", light.mean((0, 1)).round(3), "massimo", light.max().round(2))

img = bpy.data.images.new("luce", W, H, float_buffer=True)
img.colorspace_settings.name = "Linear Rec.709"
px = np.ones((H, W, 4), np.float32)
px[..., :3] = light[::-1]
img.pixels.foreach_set(px.ravel())
img.filepath_raw, img.file_format = sys.argv[sys.argv.index("--") + 1], "HDR"
img.save()
