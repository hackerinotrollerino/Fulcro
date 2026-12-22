"""I movimenti. Ogni clip: durata, spazio delle mani, oggetti in scena, pose chiave (secondi, posa)."""
import math

CLIPS = {}
Z = (0, 0, 0)


def m(v):
    return (-v[0], v[1], v[2])


def pose(base=None, **k):
    """Le chiavi senza lato (H, E, F, W, A, K, R, V) valgono per entrambi, specchiate."""
    p = dict(base or {})
    for key, v in k.items():
        if key in ("H", "E", "F", "W", "A", "K"):
            p[key + "l"], p[key + "r"] = v, (m(v) if v is not None else None)
        elif key == "R":
            p["Rl"], p["Rr"] = v, (v[0], -v[1], -v[2])
        elif key == "V":
            p["Vl"] = p["Vr"] = (v, 0, 0)
        elif key in ("Vl", "Vr", "B", "G"):
            p[key] = (v, 0, 0)
        else:
            p[key] = v
    return p


STAND = pose(
    P=(0, 0, 0.945), PR=Z, L=Z, T=Z, N=Z, D=Z, C=Z, B=0, G=0.25,
    H=(0.27, -0.05, 0.915), E=(0.35, 1, 0), F=(0, -0.12, -1), W=(-1, 0, 0),
    A=(0.11, 0, 0.074), K=(0.08, -1, 0), R=Z, V=0,
)
SUPINE = pose(
    STAND, P=(0, 0, 0.105), PR=(-90, 0, 0), D=(4, 0, 0), H=(0.33, 0.06, 0.93), F=(0, 0, -1), W=(0, 1, 0), E=(1, 0.3, 0), G=0.1,
    A=(0.12, -0.42, 0.074), K=(0, -0.2, 1),
)
SEATED = pose(
    STAND, P=(0, 0, 0.55), H=(0.14, -0.30, 0.655), E=(0.7, 1, 0), F=(-0.1, -1, -0.1), W=(0, 0, -1), G=0.15,
    A=(0.12, -0.42, 0.074), K=(0.05, -1, 0.6),
)
QUAD = pose(
    STAND, P=(0, 0.25, 0.50), PR=(84, 0, 0), N=(-6, 0, 0), D=(-4, 0, 0), H=(0.19, -0.235, 0.035), E=(0.5, 1, 0), F=(0, -1, 0), W=(0, 0, -1), G=0,
    A=(0.11, 0.69, 0.055), K=(0, -1, -1), R=(168, 0, 0), V=0,
)
HIPS = dict(H=(0.225, 0.0, 1.065), E=(1, 0.6, 0), F=(-0.30, -0.95, -0.12), W=(-1, 0.3, 0), G=0.12)

CHAIR = ("sedia", (0, 0.03, 0), 0)


def clip(name, seconds, keys, hands="chest", props=(), band=None, view=35, left=None, right=None, flow=False):
    CLIPS[name] = dict(seconds=seconds, keys=keys, space={"l": left or hands, "r": right or hands}, props=props, band=band, view=view, flow=flow)


# ---- Respiro e postura
a = pose(SUPINE, Hl=(0.15, -0.150, 1.07), Hr=(-0.12, -0.175, 1.33), El=(1, 0.25, -0.2), Er=(-1, 0.25, -0.2),
         Fl=(-1, -0.05, 0.05), Fr=(1, 0.05, 0.1), W=(0, 1, 0))
a = pose(a, W=(0, 1, 0))
b = pose(a, B=0.030, Hl=(0.15, -0.178, 1.07))
clip("respirazione", 8, [(0, a), (3, b), (8, a)], props=[("tappetino", (0, 0.05, 0), 0)], view=60)

a = pose(SEATED, N=(16, 0, 0), D=(-14, 0, 0), T=(3, 0, 0))
b = pose(SEATED, N=(-7, 0, 0), D=(9, 0, 0), T=(-2, 0, 0))
clip("mento_indietro", 5, [(0, a), (1.4, b), (3.4, b), (5, a)], "world", [CHAIR], view=75)

W0 = pose(STAND, P=(0, -0.02, 0.90), A=(0.12, -0.24, 0.074), H=(0.45, 0.045, 1.60), E=(0.6, 0.05, -1), F=(0.05, 0, 1), W=(0, -1, 0), G=0, D=(2, 0, 0))
W1 = pose(W0, H=(0.36, 0.035, 1.87), E=(1, 0.05, -0.2), F=(-0.05, 0, 1))
clip("angeli_muro", 6, [(0, W0), (3, W1), (6, W0)], props=[("muro", (0, 0.105, 0), 0)], view=25)

HEADH = dict(H=(0.135, 0.045, 1.625), E=(1, -0.45, 0.0), F=(-1, 0.22, 0.10), W=(0, -1, 0), G=0.12)
a = pose(SEATED, T=(8, 0, 0), **HEADH)
b = pose(SEATED, T=(-24, 0, 0), L=(-3, 0, 0), N=(-3, 0, 0), **HEADH)
clip("estensione_dorsale", 6, [(0, a), (2.6, b), (3.2, b), (6, a)], props=[CHAIR], view=75)

a = pose(STAND, Hl=(0.445, 0.02, 1.60), El=(0.5, 0.35, -1), Fl=(0, 0, 1), Wl=(1, 0, 0), G=0)
b = pose(a, P=(0, -0.09, 0.935), PR=(0, 0, -24), T=(-3, 0, -8), Al=(0.11, -0.22, 0.074), D=(0, 0, -8))
c = pose(b, P=(0, -0.10, 0.935), T=(-5, 0, -9))
clip("apertura_petto", 8, [(0, a), (2, b), (4, c), (6, b), (8, a)], props=[("muro", (0.475, 0, 0), -90)], left="world", view=-30)

BAND0 = pose(STAND, H=(0.13, -0.525, 1.38), E=(1, 0.2, -0.5), F=(0.05, -1, 0), W=(0, 0, -1), G=0.95, C=(0, 6, 0))
BAND1 = pose(BAND0, H=(0.66, -0.12, 1.38), E=(0.3, 1, -0.5), F=(1, -0.25, 0), C=(-2, -14, 0), T=(-5, 0, 0))
clip("apertura_elastico", 4, [(0, BAND0), (1.6, BAND1), (2.0, BAND1), (4, BAND0)], band="mani", view=30)

# ---- Mobilita'
SIDE = pose(STAND, P=(0, 0, 0.185), PR=(0, -90, 0), L=(0, 9, 0), T=(0, 8, 0), N=(8, -20, 0),
            Al=(0.40, -0.40, 0.215), Ar=(0.40, -0.40, 0.075), Kl=(-0.6, -1, 0), Kr=(-0.6, -1, 0), Rl=(10, -90, 0), Rr=(10, -90, 0),
            Hl=(-0.02, -0.51, 1.40), Hr=(-0.45, -0.52, 0.045), El=(1, 0, -0.3), Er=(-1, 0, 0), Fl=(0, -1, 0), Fr=(0, -1, 0), Wl=(-1, 0, 0), Wr=(0, 0, 1), G=0)
c = pose(SIDE, L=(0, 6, 8), T=(-4, 5, 22), N=(4, -12, 22), D=(0, 0, 12), Hl=(0.62, -0.30, 1.44), El=(0.2, 0.4, -1), Fl=(0.8, -0.6, 0), Wl=(-0.6, -0.8, 0))
d = pose(SIDE, L=(0, 8, 13), T=(-8, 4, 36), N=(0, -8, 38), D=(0, 0, 18), Hl=(0.66, 0.16, 1.47), El=(-0.1, 0.4, -1), Fl=(1, 0.3, 0), Wl=(0.3, -1, 0))
clip("libro_aperto", 6, [(0, SIDE), (1.5, c), (3, d), (3.6, d), (4.7, c), (6, SIDE)], right="world",
     props=[("tappetino", (0, -0.1, 0), 90), ("cuscino", (-0.72, -0.05, 0), 90)], view=20)

cat = pose(QUAD, P=(0, 0.25, 0.505), PR=(50, 0, 0), L=(26, 0, 0), T=(28, 0, 0), N=(22, 0, 0), D=(12, 0, 0), C=(0, 10, 0))
cow = pose(QUAD, P=(0, 0.25, 0.495), PR=(105, 0, 0), L=(-17, 0, 0), T=(-11, 0, 0), N=(-24, 0, 0), D=(-14, 0, 0), C=(0, -8, 0))
clip("gatto_mucca", 6, [(0, QUAD), (1.5, cat), (3, QUAD), (4.5, cow), (6, QUAD)], "world", [("tappetino", (0, 0.2, 0), 0)], view=80)

a = pose(STAND, P=(0, 0.06, 0.505), Al=(0.11, -0.42, 0.074), Ar=(-0.11, 0.50, 0.055), Kl=(0.05, -1, 0.5), Kr=(0, -1, -0.6), Rr=(168, 0, 0), **HIPS)
b = pose(a, P=(0, -0.07, 0.475), PR=(-6, 0, 0))
c = pose(b, P=(0, -0.085, 0.472))
clip("flessori_anca", 8, [(0, a), (2, b), (4, c), (6, b), (8, a)], props=[("tappetino", (0, 0.1, 0), 0)], view=75)

# ---- Addome e zona lombare
a = pose(SUPINE, H=(0.18, -0.53, 1.40), E=(1, 0, -0.4), F=(0, -1, 0), W=(-1, 0, 0), G=0, A=(0.11, -0.44, 0.53), K=(0, 1, 1), R=(-88, 0, 0))
l = pose(a, Hl=(0.21, -0.13, 1.91), Fl=(0, -0.2, 1), Ar=(-0.11, -0.84, 0.20), Kr=(0, 0.1, 1))
r = pose(a, Hr=(-0.21, -0.13, 1.91), Fr=(0, -0.2, 1), Al=(0.11, -0.84, 0.20), Kl=(0, 0.1, 1))
clip("dead_bug", 8, [(0, a), (1.8, l), (2.2, l), (4, a), (5.8, r), (6.2, r), (8, a)], props=[("tappetino", (0, 0.05, 0), 0)], view=70)

l = pose(QUAD, P=(0.02, 0.25, 0.50), Hl=(0.18, -0.70, 0.56), Fl=(0, -1, 0.05), Wl=(-1, 0, 0), El=(1, 0, -0.3), Ar=(-0.11, 1.10, 0.50), Kr=(0, -0.2, -1), Rr=(92, 0, 0))
r = pose(QUAD, P=(-0.02, 0.25, 0.50), Hr=(-0.18, -0.70, 0.56), Fr=(0, -1, 0.05), Wr=(1, 0, 0), Er=(-1, 0, -0.3), Al=(0.11, 1.10, 0.50), Kl=(0, -0.2, -1), Rl=(92, 0, 0))
clip("bird_dog", 10, [(0, QUAD), (2, l), (3, l), (5, QUAD), (7, r), (8, r), (10, QUAD)], "world", [("tappetino", (0, 0.25, 0), 0)], view=75)

a = pose(STAND, P=(0, 0.124, 0.204), PR=(77.0, 0, 0), N=(-6, 0, 0), H=(0.16, -0.59, 0.045), E=(0.15, 0.3, -1), F=(0, -1, 0), W=(0, 0, -1), G=0.1,
         A=(0.10, 0.975, 0.075), K=(0, -0.4, -1), R=(168, 0, 0))
b = pose(a, B=0.012)
clip("plank_ginocchia", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], "world", [("tappetino", (0, 0.2, 0), 0)], view=75)

# ---- Gambe e glutei
a = pose(SUPINE, H=(0.30, 0.03, 0.045), F=(0, -1, 0), W=(0, 0, -1), E=(1, 0.3, 0.3))
q = math.radians(32)
b = pose(a, P=(0, 0.467 * (1 - math.cos(q)), 0.105 + 0.467 * math.sin(q)), PR=(-122, 0, 0), T=(6, 0, 0), N=(18, 0, 0), D=(10, 0, 0))
clip("ponte", 5, [(0, a), (2, b), (2.8, b), (5, a)], "world", [("tappetino", (0, 0.05, 0), 0)], view=75)

REACH = dict(H=(0.17, -0.47, 1.33), E=(1, 0.2, -0.6), F=(0, -1, 0), W=(-0.6, 0, -1), G=0.1)
a = pose(SEATED, **REACH)
b = pose(a, P=(0, -0.06, 0.565), PR=(36, 0, 0), N=(-14, 0, 0))
c = pose(a, P=(0, -0.24, 0.76), PR=(28, 0, 0), N=(-10, 0, 0))
d = pose(a, P=(0, -0.40, 0.945))
clip("alzata_sedia", 5.6, [(0, a), (0.9, b), (1.6, c), (2.4, d), (3.0, d), (4.0, c), (4.9, b), (5.6, a)], props=[CHAIR], view=60)


def heel(x, y, angle):
    """Caviglia quando il tallone sale e la punta resta ferma a terra."""
    s, c = math.sin(math.radians(angle)), math.cos(math.radians(angle))
    vy, vz = -0.129 * c + 0.066 * s, -0.129 * s - 0.066 * c
    return (x, y - 0.129 - vy, 0.008 - vz)


a = pose(STAND, H=(0.21, -0.42, 1.27), E=(0.5, 0.5, -1), F=(0, 0, 1), W=(0, -1, 0), G=0)
b = pose(a, P=(0, -0.055, 1.002), A=heel(0.11, 0, 32), R=(32, 0, 0), V=32)
clip("polpacci", 3.4, [(0, a), (1.2, b), (1.7, b), (3.4, a)], "world", [("muro", (0, -0.45, 0), 180)], view=115)

a = pose(STAND, **HIPS)
b = pose(a, P=(0, 0.17, 0.895), PR=(58, 0, 0), N=(-10, 0, 0))
clip("cerniera_anca", 4.4, [(0, a), (2, b), (2.4, b), (4.4, a)], hands="pelvis", view=80)

a = pose(STAND, A=(0.17, 0, 0.074), K=(0.22, -1, 0), R=(0, 0, 10))
b = pose(a, P=(0, 0.24, 0.56), PR=(38, 0, 0), N=(-16, 0, 0), K=(0.32, -1, 0.3), H=(0.17, -0.40, 1.72), E=(1, 0.2, -0.6), F=(0, -0.79, 0.61), W=(-0.6, -0.5, -0.8))
clip("squat", 4.6, [(0, a), (2.2, b), (2.6, b), (4.6, a)], view=60)

s0 = pose(STAND, **HIPS)
r1 = pose(s0, P=(0.03, 0.10, 0.90), Ar=(-0.11, 0.42, 0.20), Rr=(30, 0, 0))
r2 = pose(s0, P=(0.01, 0.27, 0.53), PR=(6, 0, 0), Ar=(-0.11, 0.73, 0.155), Rr=(52, 0, 0), Vr=52, Kl=(0.05, -1, 0.3), Kr=(0, -0.7, -1))


def swap(p):
    out = dict(p)
    for k in "HEFWAK":
        l, r = p[k + "l"], p[k + "r"]
        out[k + "l"], out[k + "r"] = (m(r) if r else None), (m(l) if l else None)
    out["Rl"], out["Rr"] = tuple(x * y for x, y in zip(p["Rr"], (1, -1, -1))), tuple(x * y for x, y in zip(p["Rl"], (1, -1, -1)))
    out["Vl"], out["Vr"] = p["Vr"], p["Vl"]
    out["P"] = m(p["P"])
    for k in ("PR", "L", "T", "N", "D"):
        out[k] = (p[k][0], -p[k][1], -p[k][2])
    return out


clip("affondo_indietro", 9, [(0, s0), (0.8, r1), (2.1, r2), (2.4, r2), (3.6, r1), (4.5, s0), (5.3, swap(r1)), (6.6, swap(r2)), (6.9, swap(r2)), (8.1, swap(r1)), (9, s0)],
     hands="pelvis", view=65)


# ---- Petto e spalle: il corpo ruota come un blocco solo attorno all'appoggio
def lean(px, pz, angle, length):
    s, c = math.sin(math.radians(angle)), math.cos(math.radians(angle))
    return (0, px - length * s, pz + length * c)


def wall(angle):
    return pose(STAND, P=lean(0.10, 0.074, angle, 0.872), PR=(angle, 0, 0), A=(0.11, 0.10, 0.074),
                H=(0.23, -0.555, 1.30), E=(0.7, 0.4, -1), F=(0, 0, 1), W=(0, -1, 0), G=0)


clip("piegamenti_muro", 4, [(0, wall(8)), (1.9, wall(20)), (2.2, wall(20)), (4, wall(8))], "world", [("muro", (0, -0.60, 0), 180)], view=115)


def table(angle):
    A = heel(0.10, 0.80, 40)
    return pose(STAND, P=lean(A[1], A[2], angle, 0.872), PR=(angle, 0, 0), A=A, R=(40, 0, 0), V=40,
                H=(0.23, -0.545, 0.775), E=(0.7, 0.7, -0.4), F=(0, -1, -0.15), W=(0, 0.1, -1), G=0.1)


clip("piegamenti_tavolo", 4, [(0, table(45)), (1.9, table(55)), (2.2, table(55)), (4, table(45))], "world", [("tavolo", (0, -0.90, 0), 0)], view=70)


def knees(angle):
    return pose(STAND, P=lean(0.55, 0.108, angle, 0.437), PR=(angle, 0, 0), N=(-4, 0, 0), A=(0.10, 0.955, 0.19), K=(0, -0.4, -1), R=(150, 0, 0),
                H=(0.25, -0.475, 0.035), E=(0.75, 1, 0), F=(0, -1, 0), W=(0, 0, -1), G=0)


clip("piegamenti_ginocchia", 4, [(0, knees(64)), (1.9, knees(79)), (2.2, knees(79)), (4, knees(64))], "world", [("tappetino", (0, 0.2, 0), 0)], view=70)

# ---- Schiena
a = pose(STAND, P=(0, 0.25, 0.108), PR=(-4, 0, 0), A=(0.09, -0.555, 0.075), K=(0.1, 0, 1), R=(-78, 0, 0), T=(5, 0, 0), C=(0, 12, 0),
         H=(0.12, -0.47, 1.17), E=(0.5, 0.6, -1), F=(0, -1, 0), W=(-1, 0, 0), G=0.95)
b = pose(a, H=(0.215, -0.10, 1.16), E=(0.25, 1, -0.1), T=(-4, 0, 0), C=(-2, -16, 0))
clip("rematore_elastico", 4, [(0, a), (1.5, b), (2, b), (4, a)], band="piedi", props=[("tappetino", (0, 0, 0), 0)], view=60)

# ---- Equilibrio e resistenza
a = pose(STAND, Hl=(0.50, -0.20, 1.24), El=(0.3, 0.6, -1), Fl=(0, -0.5, 1), Wl=(1, 0, 0), P=(0, 0, 0.945))
b = pose(a, P=(0.085, 0, 0.945), PR=(0, 1.5, 0), Ar=(-0.10, 0.06, 0.34), Rr=(22, 0, 0))
c = pose(b, P=(0.09, 0.004, 0.945))
clip("equilibrio", 8, [(0, a), (1.5, b), (3.2, c), (4.8, b), (6.5, c), (8, a)], left="world", props=[("muro", (0.53, 0, 0), -90)], view=-20)

u = pose(STAND, G=0.4, P=(0.035, 0, 0.945), Ar=(-0.11, -0.20, 0.44), Rr=(14, 0, 0), Hl=(0.24, -0.30, 1.14), Fl=(0, -0.8, 0.6), El=(0.3, 1, -0.4), Hr=(-0.27, 0.14, 0.96))
s0 = pose(STAND, G=0.4)
clip("marcia", 2.4, [(0, s0), (0.6, u), (1.2, s0), (1.8, swap(u)), (2.4, s0)], view=45)

g = pose(STAND, P=(0, 0, 0.92), H=(0.20, -0.24, 1.14), E=(0.5, 1, -0.4), F=(0, -0.9, 0.4), G=0.5)
s1 = pose(g, P=(0.12, 0, 0.90), Al=(0.30, 0, 0.13))
s2 = pose(g, P=(0.21, 0, 0.88), Al=(0.44, 0, 0.074))
s3 = pose(s2, P=(0.31, 0, 0.90), Ar=(0.04, 0, 0.13))
s4 = pose(s2, P=(0.33, 0, 0.92), Ar=(0.22, 0, 0.074))


def back(p):
    """Stesso passo verso destra: specchia e trasla in modo da tornare al punto di partenza."""
    q = swap(p)
    for k in ("P", "Al", "Ar"):
        q[k] = (q[k][0] + 0.33, q[k][1], q[k][2])
    return q


clip("passo_laterale", 3.2, [(0, g), (0.4, s1), (0.8, s2), (1.2, s3), (1.6, s4), (2.0, back(s1)), (2.4, back(s2)), (2.8, back(s3)), (3.2, g)], view=15)


# ---- Flessioni e plank: punte a terra, corpo dritto come un'asse
MAT = ("tappetino", (0, 0.36, 0), 0)
HANDS = -0.19  # polsi sotto le spalle


def toes(angle, foot=66, y=1.25):
    """Corpo in linea dalle caviglie alla testa, inclinato di [angle] gradi dalla verticale."""
    A = heel(0.10, y, foot)
    return pose(STAND, P=lean(A[1], A[2], angle, 0.882), PR=(angle, 0, 0), N=(-6, 0, 0), A=A, K=(0, -0.3, -1), R=(foot, 0, 0), V=foot, G=0)


def push(angle, x, elbow):
    return pose(toes(angle), H=(x, HANDS, 0.035), E=elbow, F=(0, -1, 0), W=(0, 0, -1))


WIDE, NARROW = (0.75, 1, 0), (0.25, 1, 0)
clip("piegamenti", 3.6, [(0, push(73.5, 0.25, WIDE)), (1.7, push(86, 0.25, WIDE)), (1.9, push(86, 0.25, WIDE)), (3.6, push(73.5, 0.25, WIDE))], "world", [MAT], view=70)
clip("piegamenti_stretti", 3.8, [(0, push(73.5, 0.15, NARROW)), (1.8, push(86, 0.15, NARROW)), (2.0, push(86, 0.15, NARROW)), (3.8, push(73.5, 0.15, NARROW))],
     "world", [MAT], view=60)

a = pose(toes(83.4), H=(0.16, -0.49, 0.045), E=(0.15, 0.3, -1), F=(0, -1, 0), W=(0, 0, -1), G=0.1)
b = pose(a, B=0.012)
clip("plank", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], "world", [MAT], view=72)

a = pose(STAND, P=(0, 0, 0.349), PR=(0, -72.7, 0), N=(0, 4, 0), Al=(0.835, 0, 0.140), Ar=(0.835, 0, 0.052), K=(0, -1, 0), Rl=(0, -73, 0), Rr=(0, -80, 0),
         Hl=(0.225, 0.0, 1.065), El=(1, 0.6, 0), Fl=(-0.30, -0.95, -0.12), Wl=(-1, 0.3, 0),
         Hr=(-0.507, -0.25, 0.045), Er=(0, 0.6, -1), Fr=(0, -1, 0), Wr=(0, 0, -1), G=0.1)
b = pose(a, B=0.012)
clip("plank_laterale", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], left="pelvis", right="world", props=[("tappetino", (0.12, -0.05, 0), 90)], view=12)

# ---- Addominali
TEMPLE = dict(H=(0.135, 0.045, 1.625), E=(1, -0.30, 0.0), F=(-1, 0.22, 0.10), W=(0, -1, 0), G=0.12)
a = pose(SUPINE, **TEMPLE)
b = pose(a, L=(4, 0, 0), T=(27, 0, 0), N=(12, 0, 0), D=(4, 0, 0), H=(0.135, 0.010, 1.620))
clip("crunch", 3.6, [(0, a), (1.5, b), (1.9, b), (3.6, a)], props=[("tappetino", (0, 0.05, 0), 0)], view=75)


def lying(angle, y=0.0, reach=0.880):
    """Gambe quasi tese da sdraiati: 0 gradi parallele a terra, 90 verso il soffitto."""
    s, c = math.sin(math.radians(angle)), math.cos(math.radians(angle))
    return dict(A=(0.09, y - reach * c, 0.105 + reach * s), K=(0, 0.6 * s + 0.05, 1), R=(-(72 + angle), 0, 0))


base = pose(SUPINE, H=(0.30, 0.03, 0.045), F=(0, -1, 0), W=(0, 0, -1), E=(1, 0.3, 0.3))
keys = [(0, 7), (0.8, 30), (1.5, 60), (2.1, 84), (2.3, 84), (3.0, 60), (3.8, 30), (4.8, 7)]
clip("sollevamento_gambe", 4.8, [(t, pose(base, **lying(g))) for t, g in keys], "world", [("tappetino", (0, 0.05, 0), 0)], view=70, flow=True)

a = pose(SUPINE, L=(4, 0, 0), T=(24, 0, 0), N=(12, 0, 0), D=(4, 0, 0), **dict(TEMPLE, H=(0.135, 0.010, 1.620)))
legs = lying(14)
l = pose(a, L=(4, 0, -6), T=(24, 0, -24), Al=(0.10, -0.36, 0.46), Kl=(0, 0.6, 1), Rl=(-96, 0, 0), Ar=m(legs["A"]), Kr=legs["K"], Rr=legs["R"])
clip("crunch_bicicletta", 4, [(0, l), (0.35, l), (2, swap(l)), (2.35, swap(l)), (4, l)], props=[("tappetino", (0, 0.05, 0), 0)], view=55)

# ---- Schiena: pancia a terra
a = pose(STAND, P=(0, 0, 0.140), PR=(85.5, 0, 0), N=(-8, 0, 0), H=(0.20, -0.96, 0.05), E=(1, 0.2, 0.2), F=(0, -1, 0), W=(-0.2, 0, -1), G=0,
         A=(0.10, 0.892, 0.085), K=(0, 0, -1), R=(172, 0, 0))
b = pose(a, P=(0, 0, 0.156), L=(-16, 0, 0), T=(-14, 0, 0), N=(-8, 0, 0), H=(0.21, -0.90, 0.32), A=(0.11, 0.884, 0.245))
clip("superman", 5, [(0, a), (1.6, b), (3.0, b), (5, a)], "world", [("tappetino", (0, -0.05, 0), 0)], view=72)

# ---- Sedia
a = pose(STAND, P=(0, -0.37, 0.53), PR=(-6, 0, 0), H=(0.21, -0.19, 0.485), E=(0.15, 1, 0), F=(0, -1, -0.4), W=(0, 0, -1), G=0.12, A=(0.12, -0.80, 0.074), K=(0.05, -1, 0.6))
b = pose(a, P=(0, -0.385, 0.355), PR=(-2, 0, 0))
clip("dip_sedia", 4, [(0, a), (1.8, b), (2.0, b), (4, a)], "world", [CHAIR], view=60)

a = pose(SEATED, P=(0, -0.02, 0.50), A=(0.13, -0.47, 0.074), K=(0.05, -1, 0.3), T=(2, 0, 0), H=(0.15, -0.31, 0.605))
b = pose(a, B=0.014)
clip("sedia_muro", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], "world", [("muro", (0, 0.105, 0), 0)], view=50)

# ---- Fiato: gesti continui
top = push(73.5, 0.22, WIDE)
l = pose(top, Al=(0.11, 0.43, 0.165), Kl=(0.12, -1, -0.5), Rl=(64, 0, 0), Vl=40)
mid = pose(top, P=(0, top["P"][1], top["P"][2] + 0.06), PR=(78, 0, 0), A=(0.11, 0.80, 0.31), K=(0.1, -1, -0.9), R=(58, 0, 0), V=5)
clip("mountain_climber", 1.5, [(0, l), (0.12, l), (0.42, mid), (0.75, swap(l)), (0.87, swap(l)), (1.17, mid), (1.5, l)], "world", [MAT], view=68, flow=True)

UP = dict(E=(0.4, 1, 0), F=(0, 0, 1), W=(-1, 0, 0))
j0 = pose(STAND, A=(0.09, 0, 0.074), H=(0.26, -0.03, 0.915), E=(0.4, 1, 0), F=(0, -0.05, -1), W=(-1, 0, 0), G=0.1)
j1 = pose(j0, P=(0, 0, 0.985), A=(0.21, 0, 0.150), R=(24, 0, 0), H=(0.68, -0.03, 1.36), F=(1, 0, 0), W=(0, -1, 0))
j2 = pose(j0, P=(0, 0, 0.885), A=(0.36, 0, 0.074), R=(0, 0, 16), K=(0.35, -1, 0), H=(0.30, -0.03, 1.885), F=(-0.25, 0, 1), W=(0, -1, 0))
clip("jumping_jack", 1.4, [(0, j0), (0.35, j1), (0.7, j2), (1.05, j1), (1.4, j0)], "chest", view=20, flow=True)

low = pose(STAND, A=(0.17, 0, 0.074), R=(0, 0, 10), K=(0.32, -1, 0.3), P=(0, 0.22, 0.58), PR=(38, 0, 0), N=(-16, 0, 0),
           H=(0.24, 0.24, 1.02), E=(0.4, 1, 0), F=(0, 0.3, -1), W=(-1, 0, 0), G=0.2)
tall = pose(STAND, A=(0.17, 0, 0.074), R=(0, 0, 10), K=(0.22, -1, 0), G=0.2)
off = pose(tall, P=(0, 0, 1.012), A=heel(0.17, 0, 42), R=(42, 0, 10), V=42, H=(0.30, -0.36, 1.12))
air = pose(tall, P=(0, 0, 1.17), A=(0.17, 0.02, 0.285), R=(38, 0, 10), V=0, H=(0.31, -0.44, 1.30))
clip("squat_salto", 3, [(0, tall), (0.9, low), (1.05, low), (1.4, off), (1.62, air), (1.84, off), (2.2, low), (3, tall)], view=55, flow=True)


def floor(p, x=0.23):
    return pose(p, H=(x, HANDS, 0.035), E=WIDE, F=(0, -1, 0), W=(0, 0, -1), G=0)


FEET = 0.30
stand = pose(STAND, P=(0, FEET, 0.945), A=(0.15, FEET, 0.074), H=(0.27, FEET - 0.05, 0.915), E=(0.35, 1, 0), G=0.1)
squat = floor(pose(STAND, P=(0, FEET + 0.07, 0.43), PR=(80, 0, 0), N=(-26, 0, 0), A=heel(0.17, FEET, 28), R=(28, 0, 6), V=28, K=(0.45, -1, 0.1)))
hop = floor(pose(toes(66, 60, 1.0), P=(0, 0.36, 0.485), PR=(82, 0, 0), A=(0.13, 0.80, 0.24), R=(56, 0, 0), V=20, K=(0.1, -1, -0.6)))
down, plank = floor(toes(86)), floor(toes(73.5))
lift = pose(stand, P=(0, FEET, 1.012), A=heel(0.15, FEET, 42), R=(42, 0, 0), V=42, H=(0.33, FEET - 0.10, 1.90), E=(0.5, 1, 0), F=(0, 0, 1), W=(-1, 0, 0))
fly = pose(lift, P=(0, FEET, 1.14), A=(0.15, FEET + 0.02, 0.255), R=(38, 0, 0), V=0, H=(0.27, FEET - 0.03, 2.06))
rise = pose(stand, P=(0, FEET + 0.12, 0.74), PR=(34, 0, 0), N=(-14, 0, 0), H=(0.34, FEET - 0.52, 0.86), E=(0.6, 1, 0), F=(0, -0.5, -0.8), K=(0.3, -1, 0.1))
swing = pose(stand, P=(0, FEET, 0.93), H=(0.42, FEET - 0.46, 1.42), F=(0, -0.7, 0.7))
clip("burpee", 6.4, [(0, stand), (0.55, rise), (1.0, squat), (1.2, squat), (1.45, hop), (1.75, plank), (2.4, down), (2.55, down), (3.2, plank), (3.5, hop), (3.8, squat),
                     (3.95, squat), (4.3, rise), (4.6, swing), (4.8, lift), (5.0, fly), (5.2, lift), (5.5, swing), (6.4, stand)], "world", [MAT], view=62, flow=True)
