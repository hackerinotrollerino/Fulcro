"""Prepara le texture a partire dai materiali CC0 di MakeHuman. Uso: python textures.py cartella_makehuman cartella_uscita"""
import os
import sys

import numpy as np
from PIL import Image, ImageFilter

src, out = sys.argv[1:3]
os.makedirs(out, exist_ok=True)
rng = np.random.default_rng(7)


def load(path, size, mode="RGB"):
    return np.asarray(Image.open(os.path.join(src, path)).convert(mode).resize((size, size), Image.LANCZOS), np.float32) / 255


def save(a, name, **k):
    Image.fromarray((np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8)).save(os.path.join(out, name), **k)


def blur(a, r):
    im = Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8))
    return np.asarray(im.filter(ImageFilter.GaussianBlur(r)), np.float32) / 255


def normal_from(height, strength):
    dx = (np.roll(height, -1, 1) - np.roll(height, 1, 1)) * strength
    dy = (np.roll(height, -1, 0) - np.roll(height, 1, 0)) * strength
    n = np.dstack((-dx, dy, np.ones_like(height)))
    return n / np.linalg.norm(n, axis=2, keepdims=True)


def combine(a, b):
    n = np.dstack((a[..., 0] + b[..., 0], a[..., 1] + b[..., 1], a[..., 2] * b[..., 2]))
    return n / np.linalg.norm(n, axis=2, keepdims=True)


# Tessuto: niente jeans ne' logo, solo le pieghe vere (occlusione e rilievo) su un colore pieno.
S = 2048
suit = "clothes/male_casualsuit06/male_casualsuit06"
ao = load(suit + "_ao.png", S, "L")
folds = load(suit + "_normal.png", S) * 2 - 1
y, x = np.mgrid[0:S, 0:S]
knit = 0.5 + 0.25 * np.sin(x * 2 * np.pi / 5) * np.sin(y * 2 * np.pi / 5) + rng.normal(0, 0.06, (S, S))
cloth = combine(folds / np.linalg.norm(folds, axis=2, keepdims=True).clip(1e-3), normal_from(knit.astype(np.float32), 0.35))
save(cloth * 0.5 + 0.5, "stoffa_nor.jpg", quality=88)
heather = 1 + 0.10 * (blur(rng.random((S, S)), 1.2) - 0.5) * 4 + (knit - 0.5) * 0.12
for name, color in (("maglia", (0.255, 0.435, 0.470)), ("pantaloni", (0.205, 0.215, 0.240))):
    save(np.dstack([c * (0.35 + 0.65 * ao) * heather for c in color]), name + "_base.jpg", quality=88)

# Pelle: il rilievo dei pori viene dai dettagli fini della fotografia.
skin = load("skins/young_caucasian_male/young_lightskinned_male_diffuse.png", S)
lum = skin @ np.array([0.3, 0.6, 0.1], np.float32)
fine = np.clip((lum - blur(lum, 5)) * 3 + 0.5, 0, 1)
pores = blur(rng.random((S, S)), 0.8)
save(normal_from(fine * 0.7 + pores * 0.35, 1.1) * 0.5 + 0.5, "pelle_nor.jpg", quality=86)
save(skin * np.array([0.93, 0.90, 0.88], np.float32), "pelle_base.jpg", quality=90)

hair = Image.open(os.path.join(src, "hair/short02/short02_diffuse.png")).convert("RGBA").resize((1024, 1024), Image.LANCZOS)
hair.save(os.path.join(out, "capelli.png"), optimize=True)
for a, b, n in (("eyes/materials/brown_eye.png", "occhi.png", 512), ("eyebrows/eyebrow001/eyebrow001.png", "sopracciglia.png", 256), ("eyelashes/eyelashes01/eyelashes01.png", "ciglia.png", 256)):
    im = Image.open(os.path.join(src, a))
    im.convert("RGBA").resize((n, max(1, n * im.height // im.width)), Image.LANCZOS).save(os.path.join(out, b), optimize=True)
print("TEXTURE", {f: os.path.getsize(os.path.join(out, f)) // 1024 for f in sorted(os.listdir(out))})
