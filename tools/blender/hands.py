"""Le forme della mano: gradi di ogni articolazione, dito per dito.

Dita (indice, medio, anulare, mignolo): nocca, seconda falange, terza falange, apertura (verso il pollice e' positiva).
Pollice: chiusura verso l'indice, sollevamento davanti al palmo, rotazione su se stesso, seconda e terza falange.
"""

import math

SHAPES = {
    # Appoggio a terra: palmo pieno, dita distese e aperte, polpastrelli che premono.
    "appoggio": ((4, 3, 2, 9), (4, 3, 2, 1), (4, 3, 2, -8), (4, 3, 2, -17), (-12, -8, 0, 4, 2)),
    # Mano tesa in linea con l'avambraccio, dita unite, pollice accostato.
    "tesa": ((3, 4, 3, 1.5), (3, 4, 3, 0), (3, 4, 3, -1.5), (3, 5, 3, -3), (22, 4, 10, 8, 6)),
    # Riposo: le dita si chiudono sempre di piu' dall'indice al mignolo.
    "riposo": ((18, 26, 12, 3), (24, 31, 15, 1), (29, 35, 18, -1), (33, 37, 20, -4), (14, 14, 25, 14, 12)),
    # Pugno sull'elastico: dita avvolte, pollice di traverso su indice e medio.
    "pugno": ((78, 98, 58, 0), (84, 100, 60, 0), (87, 98, 58, 1), (88, 94, 55, 4), (30, 42, 62, 34, 46)),
    # Presa sul bordo della sedia o del tavolo: il palmo spinge, le dita scendono davanti.
    "bordo": ((58, 24, 12, 3), (62, 24, 12, 0), (62, 24, 12, -2), (58, 24, 12, -5), (16, 30, 30, 10, 8)),
    # Polpastrelli alle tempie: il medio, piu' lungo, si piega di piu' e le punte arrivano insieme. Non spingono.
    "tempie": ((17, 16, 8, 2), (26, 24, 12, 0), (19, 18, 9, -2), (12, 13, 6, -3), (18, 10, 20, 10, 8)),
    # Mani dietro la testa: le dita seguono la curva della nuca e la sostengono.
    "nuca": ((24, 18, 10, 5), (20, 16, 9, 1), (16, 15, 8, -3), (18, 16, 9, -7), (4, -5, 0, 6, 4)),
    # Mano sul fianco: dita davanti sulla cresta, pollice dietro.
    "fianco": ((10, 14, 8, 5), (12, 14, 9, 1), (12, 14, 9, -3), (10, 14, 9, -8), (-24, -10, 0, 4, 2)),
    # Mano morbida sulla pancia, sul petto o sulla coscia.
    "posata": ((12, 12, 6, 5), (13, 12, 6, 1), (13, 13, 7, -3), (12, 13, 7, -8), (4, -5, 0, 6, 4)),
}


def flat(name):
    return tuple(float(x) for part in SHAPES[name] for x in part)


# Misure della mano del robot in millimetri (le stesse di robot.py): nocca (lungo le dita, verso il pollice, verso il palmo) e falangi.
FINGERS = {"index": ((93, 26, 0), (45, 27, 22), 7.0), "middle": ((96, 6, -1), (50, 31, 23), 7.2), "ring": ((90, -14, 0), (46, 29, 23), 6.8), "pinky": ((81, -32, 2), (36, 21, 20), 6.0)}
PALM = 0.0165  # dal polso alla superficie del palmo


def _cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def _unit(v):
    n = math.sqrt(sum(x * x for x in v))
    return tuple(x / n for x in v)


def _axes(F, W):
    """Lungo le dita, verso il pollice, verso il palmo: mano sinistra."""
    f = _unit(F)
    d = sum(a * b for a, b in zip(W, f))
    n = _unit(tuple(w - x * d for w, x in zip(W, f)))
    return f, _cross(n, f), n


def _from(point, F, W, along, side, palm):
    f, s, n = _axes(F, W)
    return tuple(p - (a * along + b * side + c * palm) for p, a, b, c in zip(point, f, s, n))


def palm(point, F, W, along=0.062):
    """Dove mettere il polso sinistro perche' il centro del palmo tocchi [point]."""
    return _from(point, F, W, along, 0.0, PALM)


def tip(point, F, W, shape, finger="middle"):
    """Dove mettere il polso sinistro perche' il polpastrello tocchi [point]."""
    (base, across, depth), bones, pad = FINGERS[finger]
    g = flat(shape)
    i = list(FINGERS).index(finger) * 4
    along, down, a = base / 1000, depth / 1000, 0.0
    for length, turn in zip(bones, g[i:i + 3]):
        a += math.radians(turn)
        along, down = along + length / 1000 * math.cos(a), down + length / 1000 * math.sin(a)
    side = across / 1000 + math.sin(math.radians(g[i + 3])) * sum(bones) / 1000
    return _from(point, F, W, along - pad / 1000 * math.sin(a), side, down + pad / 1000 * math.cos(a))
