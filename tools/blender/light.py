"""Riduce la fotografia panoramica e gira la finestra verso quella della stanza. Uso: blender --background --python light.py -- foto.hdr luce.hdr"""
import sys

import bpy
import numpy as np

a = sys.argv[sys.argv.index("--") + 1:]
img = bpy.data.images.load(a[0])
w, h = img.size
p = np.empty(w * h * 4, np.float32)
img.pixels.foreach_get(p)
p = p.reshape(h, w, 4)[..., :3]
k = w // 512
p = p[:h // k * k, :w // k * k].reshape(h // k, k, w // k, k, 3).mean((1, 3))
l = p.mean(2)
az = l[p.shape[0] // 3: p.shape[0] * 3 // 4].sum(0)
c = np.convolve(np.r_[az, az, az], np.ones(60), "same")[512:1024]
peak = int(c.argmax()); p = np.roll(p, 128 - peak, 1)  # finestra a u = 0.25, cioe' verso -X
p = np.minimum(p, 40)
gray = p.mean((0, 1))
p = p * (1 + 0.6 * (gray.mean() / gray - 1))

print("HDR", p.shape, "picco", peak, "media", p.mean((0, 1)), "max", p.max())
o = bpy.data.images.new("ibl", 512, p.shape[0], float_buffer=True)
o.colorspace_settings.name = img.colorspace_settings.name
px = np.ones((p.shape[0], 512, 4), np.float32)
px[..., :3] = p
o.pixels.foreach_set(px.ravel())
o.filepath_raw = a[1]
o.file_format = "HDR"
o.save()
