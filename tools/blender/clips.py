"""I movimenti. Ogni clip: durata, spazio delle mani, oggetti in scena, pose chiave (secondi, posa).

Le pose nascono dagli angoli dei manuali (gamba, coscia, busto) e dai punti di contatto; check.py le misura con criteria.py.
Metri e gradi; la persona guarda verso -Y, la sua sinistra e' +X, z = 0 e' il pavimento o il tappetino.
"""
import math

from hands import PALM, flat, palm, tip

CLIPS = {}
Z = (0, 0, 0)
SOLE, HIP = 0.0755, 0.111      # altezza della caviglia a piede piatto, distanza dell'anca dal centro
THIGH, SHANK, LEG = 0.4377, 0.4447, 0.8815
HANDS_DOWN = 0.0175            # altezza del polso con il palmo a terra
sin, cos = (lambda a: math.sin(math.radians(a))), (lambda a: math.cos(math.radians(a)))


def m(v):
    return (-v[0], v[1], v[2])


def pose(base=None, **k):
    """Le chiavi senza lato (H, E, F, W, A, K, R, V, G) valgono per entrambi, specchiate."""
    p = dict(base or {})
    for key, v in k.items():
        if key in ("H", "E", "F", "W", "A", "K"):
            p[key + "l"], p[key + "r"] = v, (m(v) if v is not None else None)
        elif key == "R":
            p["Rl"], p["Rr"] = v, (v[0], -v[1], -v[2])
        elif key == "V":
            p["Vl"] = p["Vr"] = (v, 0, 0)
        elif key == "G":
            p["Gl"] = p["Gr"] = flat(v)
        elif key in ("Gl", "Gr"):
            p[key] = flat(v)
        elif key in ("Vl", "Vr", "B"):
            p[key] = (v, 0, 0)
        else:
            p[key] = v
    return p


def swap(p):
    """La stessa posa con destra e sinistra scambiate."""
    out = dict(p)
    for k in "HEFWAK":
        l, r = p[k + "l"], p[k + "r"]
        out[k + "l"], out[k + "r"] = (m(r) if r else None), (m(l) if l else None)
    out["Rl"], out["Rr"] = tuple(x * y for x, y in zip(p["Rr"], (1, -1, -1))), tuple(x * y for x, y in zip(p["Rl"], (1, -1, -1)))
    out["Vl"], out["Vr"] = p["Vr"], p["Vl"]
    out["Gl"], out["Gr"] = p["Gr"], p["Gl"]
    out["P"] = m(p["P"])
    for k in ("PR", "L", "T", "N", "D"):
        out[k] = (p[k][0], -p[k][1], -p[k][2])
    return out


def pelvis(hip, pitch):
    """Posizione del bacino da quella dell'anca (y, z), con il bacino inclinato in avanti di [pitch] gradi."""
    y, z = 0.011, -0.006
    return (0, hip[0] - (y * cos(pitch) - z * sin(pitch)), hip[1] - (y * sin(pitch) + z * cos(pitch)))


def crouch(shank, thigh, lean, x=HIP, y=0.0, out=0, up=None):
    """Piedi a terra: gamba inclinata in avanti di [shank], coscia sotto l'orizzontale di [thigh] (0 = parallela), busto a [lean].

    Il ginocchio resta nella direzione del piede, aperto di [out] gradi. up: gradi di sollevamento dei talloni.
    """
    A = heel(x, y, up) if up else (x, y, SOLE)
    knee = (A[0] + SHANK * sin(shank) * sin(out), A[1] - SHANK * sin(shank) * cos(out), A[2] + SHANK * cos(shank))
    flat_ = THIGH * cos(thigh)
    hip = (knee[1] + math.sqrt(flat_ ** 2 - (knee[0] - HIP) ** 2), knee[2] + THIGH * sin(thigh))
    P = pelvis(hip, lean)
    middle = ((HIP + A[0]) / 2, (hip[0] + A[1]) / 2, (hip[1] + A[2]) / 2)
    return dict(P=P, PR=(lean, 0, 0), A=A, K=tuple(k - c for k, c in zip(knee, middle)), R=(up or 0, 0, out), V=up or 0)


def heel(x, y, angle):
    """Caviglia quando il tallone sale di [angle] gradi e la punta resta ferma a terra."""
    vy, vz = -0.129 * cos(angle) + 0.066 * sin(angle), -0.129 * sin(angle) - 0.066 * cos(angle)
    return (x, y - 0.129 - vy, 0.0095 + 0.0045 * sin(angle) - vz)


def plank(angle, foot, x=0.09, y=1.25):
    """Corpo in linea retta dalle caviglie alle spalle, inclinato di [angle] gradi dalla verticale, sulle punte dei piedi."""
    A = heel(x, y, foot)
    hip = (A[1] - LEG * sin(angle), A[2] + math.sqrt(LEG ** 2 - (HIP - x) ** 2) * cos(angle))
    return dict(P=pelvis(hip, angle), PR=(angle, 0, 0), A=A, K=(0, -cos(angle), -sin(angle)), R=(foot, 0, 0), V=foot)


def stance(x, bend, out=0, up=None, y=0.0, lean=0):
    """In piedi con le ginocchia piegate di [bend] gradi e i piedi larghi [x], anche sopra le caviglie."""
    A = heel(x, y, up) if up else (x, y, SOLE)
    reach = math.sqrt(THIGH ** 2 + SHANK ** 2 + 2 * THIGH * SHANK * cos(bend))
    hip = (A[1], A[2] + math.sqrt(reach ** 2 - (x - HIP) ** 2))
    return dict(P=pelvis(hip, lean), PR=(lean, 0, 0), A=A, K=(sin(out) + 0.4 * (x - HIP), -cos(out), 0), R=(up or 0, 0, out), V=up or 0)


STAND = pose(
    P=(0, -0.012, 0.9615), PR=Z, L=Z, T=Z, N=Z, D=Z, C=Z, B=0, G="riposo",
    H=(0.250, -0.050, 0.902), E=(0.45, 1, 0), F=(-0.02, -0.16, -1), W=(-1, -0.12, 0),
    A=(HIP, 0, SOLE), K=(0.05, -1, 0), R=(0, 0, 6), V=0,
)
# Supino: ginocchia piegate, piedi piatti, testa appoggiata, braccia a terra lungo i fianchi con i palmi in giu'.
BACK = 0.1015
SUPINE = pose(
    STAND, P=(0, 0, BACK), PR=(-90, 0, 0), N=(-23, 0, 0), D=(19, 0, 0), H=(0.285, -0.042, HANDS_DOWN + 0.001), E=(1, 0.2, 0.9), F=(0.05, -1, 0), W=(0, 0, -1), G="appoggio",
    A=(0.115, -0.590, SOLE), K=(0, -0.2, 1), R=(0, 0, 0),
)
# Seduto: cosce parallele a terra, ginocchia ad angolo retto, piedi piatti.
SEAT = 0.4500
THIGHS = dict(H=palm((0.128, -0.25, 0.632), (-0.06, -1, -0.13), (-0.10, 0.13, -1)), E=(0.6, 1, -0.2), F=(-0.06, -1, -0.13), W=(-0.10, 0.13, -1), G="posata")
SEATED = pose(STAND, P=(0, 0, 0.536), A=(0.115, -0.428, SOLE), K=(0.02, -1, 0.6), R=(0, 0, 4), **THIGHS)
# Quattro appoggi: mani sotto le spalle, ginocchia sotto le anche.
QUAD = pose(
    STAND, P=(0, 0.25, 0.492), PR=(81, 0, 0), N=(-2, 0, 0), H=(0.195, -0.200, HANDS_DOWN), E=(0.35, 1, 0), F=(0, -1, 0), W=(0, 0, -1), G="appoggio",
    A=(0.115, 0.697, 0.057), K=(0, -1, -1), R=(172, 0, 0), V=0,
)
# Mani sui fianchi: dita davanti, pollice dietro, gomiti larghi.
HIPS = dict(H=palm((0.149, -0.034, 1.096), (-0.24, -0.96, 0.15), (-1, 0.25, -0.12), 0.075), E=(1, 0.75, 0), F=(-0.24, -0.96, 0.15), W=(-1, 0.25, -0.12), G="fianco")
# Polpastrelli alle tempie, gomiti aperti.
def temples(neck, head):
    """Le mani seguono la testa: [neck] e [head] sono i gradi di collo e capo della stessa posa."""
    def turn(v, deg, y=0.0, z=0.0):
        c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
        return v[0], y + (v[1] - y) * c - (v[2] - z) * s, z + (v[1] - y) * s + (v[2] - z) * c

    def follow(v, point=False):
        pivots = ((-0.0472, 1.6281), (-0.0117, 1.5290)) if point else ((0, 0), (0, 0))
        return turn(turn(v, head, *pivots[0]), neck, *pivots[1])

    point, F, W = follow((0.0725, -0.050, 1.690), True), follow((-0.93, -0.34, 0.12)), follow((-0.34, 0.93, 0))
    return dict(N=(neck, 0, 0), D=(head, 0, 0), H=tip(point, F, W, "tempie"), E=(1, 0.10, -0.25), F=F, W=W, G="tempie")



CHAIR = ("sedia", (0, 0.03, 0), 0)


def mat(y, yaw=0, x=0.0):
    return ("tappetino", (x, y, 0), yaw)


def clip(name, seconds, keys, hands="chest", props=(), band=None, view=35, left=None, right=None, flow=False, main=None):
    """main: quali chiavi sono pose dell'esercizio (le altre servono solo a disegnare la traiettoria)."""
    CLIPS[name] = dict(seconds=seconds, keys=keys, space={"l": left or hands, "r": right or hands}, props=props, band=band, view=view, flow=flow, main=main or list(range(len(keys))))


def swing(name, make, path, *rest, **more):
    """Clip in cui il corpo ruota attorno a un appoggio: fra una posa e l'altra segue l'arco, non la corda. path: (secondi, angolo)."""
    keys, main = [], []
    for (t0, a0), (t1, a1) in zip(path, path[1:]):
        main.append(len(keys))
        steps = 6 if a0 != a1 else 1
        for i in range(steps):
            u = i / steps
            keys.append((round(t0 + (t1 - t0) * u, 4), make(a0 + (a1 - a0) * (0.5 - 0.5 * math.cos(math.pi * u)))))
    main.append(len(keys))
    keys.append((path[-1][0], keys[0][1] if path[-1][1] == path[0][1] else make(path[-1][1])))
    clip(name, path[-1][0], keys, *rest, flow=True, main=main, **more)


# ---- Respiro e postura
a = pose(SUPINE, G="posata")
a.update(pose(Hl=palm((0.015, -0.146, 1.065), (-1, 0, 0.12), (0, 1, 0)), Fl=(-1, 0, 0.12), Wl=(0, 1, 0), El=(1, 0.75, -0.2)))
a.update(pose(Hr=m(palm((0.010, -0.153, 1.315), (-1, 0, 0.25), (0, 1, 0))), Fr=(1, 0, 0.25), Wr=(0, 1, 0), Er=(-1, 0.75, -0.3)))
b = pose(a, B=0.024, Hl=palm((0.015, -0.168, 1.065), (-1, 0, 0.12), (0, 1, 0)))
clip("respirazione", 8, [(0, a), (3, b), (8, a)], props=[mat(0.05)], view=60)

a = pose(SEATED, N=(15, 0, 0), D=(-13, 0, 0), T=(3, 0, 0))
b = pose(SEATED, N=(-9, 0, 0), D=(9, 0, 0), T=(-1, 0, 0))
clip("mento_indietro", 5, [(0, a), (1.4, b), (3.4, b), (5, a)], "world", [CHAIR], view=80)

WALL = 0.0935  # il muro contro la schiena, con il bacino a y = -0.004
W0 = pose(STAND, P=(0, -0.004, 0.923), A=(0.115, -0.24, SOLE), R=(0, 0, 5), C=(0, -8, 0), N=(-13, 0, 0), D=(13, 0, 0), H=(0.448, 0.066, 1.680), E=(0.5, -0.02, -1), F=(0, 0.04, 1), W=(0, -1, 0), G="tesa")
W1 = pose(W0, H=(0.310, 0.066, 1.945), E=(1, 0.10, -0.4))
clip("angeli_muro", 6, [(0, W0), (3, W1), (6, W0)], props=[("muro", (0, WALL, 0), 0)], view=22)

HEAD = dict(H=(0.170, 0.066, 1.640), E=(1, -0.55, 0.05), F=(-1, 0.14, 0.16), W=(-0.10, -1, 0), G="nuca")
a = pose(SEATED, T=(7, 0, 0), **HEAD)
b = pose(SEATED, T=(-23, 0, 0), L=(-2, 0, 0), N=(-3, 0, 0), **HEAD)
clip("estensione_dorsale", 6, [(0, a), (2.6, b), (3.2, b), (6, a)], props=[CHAIR], view=78)

SIDEWALL = 0.480
FORE = dict(Hl=(SIDEWALL - 0.030, 0.072, 1.700), El=(0.9, 0.5, -1), Fl=(0.03, 0, 1), Wl=(1, 0, -0.03), Gl="appoggio")
a = pose(STAND, **FORE)
b = pose(a, P=(0.017, -0.055, 0.948), PR=(0, 0, -11), T=(-3, 0, -5), Al=(0.155, -0.220, SOLE), Ar=(-0.075, 0.100, SOLE), Kr=(-0.05, -1, 0), D=(0, 0, -6), C=(0, -10, 0))
c = pose(b, P=(0.021, -0.064, 0.947), PR=(0, 0, -14), T=(-5, 0, -7))
clip("apertura_petto", 8, [(0, a), (2, b), (4, c), (6, b), (8, a)], props=[("muro", (SIDEWALL, 0, 0), -90)], left="world", view=-30)

BAND0 = pose(STAND, H=(0.180, -0.570, 1.412), E=(0.6, 0.3, -1), F=(0, -1, 0), W=(0, 0, -1), G="pugno", C=(0, 8, 0))
BAND1 = pose(BAND0, H=(0.680, -0.165, 1.395), E=(0.1, 1, -0.6), F=(1, -0.20, 0), C=(-2, -16, 0), T=(-4, 0, 0))
clip("apertura_elastico", 4, [(0, BAND0), (1.6, BAND1), (2.0, BAND1), (4, BAND0)], band="mani", view=30)

# ---- Mobilita'
SIDE = pose(STAND, P=(0, 0, 0.178), PR=(0, -90, 0), L=(0, 8, 0), T=(0, 9, 0), N=(4, -17, 0), C=(0, 12, 0),
            Al=(0.44, -0.405, 0.122), Ar=(0.44, -0.405, 0.055), Kl=(-0.6, -1, -0.18), Kr=(-0.6, -1, 0), Rl=(4, -97, 0), Rr=(4, -90, 0),
            Hl=(-0.02, -0.52, 1.415), Hr=(-0.445, -0.560, 0.036), El=(1, 0.2, -0.3), Er=(0, 0, 1), Fl=(0, -1, 0), Fr=(0, -1, 0), Wl=(-1, 0, 0), Wr=(0, 0, 1), G="tesa")
c = pose(SIDE, L=(0, 5, 8), T=(-4, 5, 22), N=(2, -10, 22), D=(0, 0, 12), Hl=(0.62, -0.30, 1.44), El=(0.2, 0.4, -1), Fl=(0.8, -0.6, 0), Wl=(-0.6, -0.8, 0))
d = pose(SIDE, L=(0, 7, 13), T=(-8, 4, 36), N=(0, -8, 38), D=(0, 0, 18), Hl=(0.69, 0.10, 1.47), El=(-0.1, 0.4, -1), Fl=(1, 0.3, 0), Wl=(0.3, -1, 0))
clip("libro_aperto", 6, [(0, SIDE), (1.5, c), (3, d), (3.6, d), (4.7, c), (6, SIDE)], right="world",
     props=[mat(-0.1, 90), ("cuscino", (-0.72, -0.05, 0), 90)], view=20)

cat = pose(QUAD, P=(0, 0.25, 0.497), PR=(50, 0, 0), L=(26, 0, 0), T=(28, 0, 0), N=(20, 0, 0), D=(10, 0, 0), C=(0, 12, 0))
cow = pose(QUAD, P=(0, 0.25, 0.490), PR=(103, 0, 0), L=(-16, 0, 0), T=(-11, 0, 0), N=(-18, 0, 0), D=(-10, 0, 0), C=(0, -10, 0))
clip("gatto_mucca", 6, [(0, QUAD), (1.5, cat), (3, QUAD), (4.5, cow), (6, QUAD)], "world", [mat(0.2)], view=80)

KNEE = 0.0635  # altezza del ginocchio appoggiato
a = pose(STAND, P=pelvis((0.0, KNEE + 0.4365), -4), PR=(-4, 0, 0), L=(4, 0, 0), Al=(HIP, -0.436, SOLE), Ar=(-0.115, 0.440, 0.058), Kl=(0, -1, 0.5), Kr=(0, -1, -0.6), Rl=Z, Rr=(172, 0, 0), **HIPS)
b = pose(a, P=pelvis((-0.115, KNEE + 0.421), -9), PR=(-9, 0, 0), L=(9, 0, 0))
c = pose(b, P=pelvis((-0.135, KNEE + 0.415), -10), PR=(-10, 0, 0), L=(10, 0, 0))
clip("flessori_anca", 8, [(0, a), (2, b), (4, c), (6, b), (8, a)], hands="pelvis", props=[mat(0.1)], view=75)

# ---- Addome e zona lombare
UPARMS = dict(H=(0.190, -0.552, 1.423), E=(1, 0, -0.4), F=(0, -1, 0), W=(-1, 0, 0), G="tesa")
FLOORLOW = 0.075  # caviglia di una gamba tesa che sfiora il pavimento


def lying(angle, reach=0.8770):
    """Gambe quasi tese da sdraiati: 0 gradi parallele a terra, 90 verso il soffitto."""
    return dict(A=(0.095, 0.0 - reach * cos(angle), BACK - 0.011 + 0.006 + reach * sin(angle)), K=(0, 0.6 * sin(angle) + 0.05, 1), R=(-(84 + angle), 0, 0))


a = pose(SUPINE, A=(HIP, -0.006 - SHANK, BACK - 0.005 + THIGH), K=(0, 1, 1), R=(-92, 0, 0), **UPARMS)
low = lying(4)
l = pose(a, Hl=(0.195, 0.030, 2.012), Fl=(0, 0, 1), Wl=(-1, 0, 0), Ar=m(low["A"]), Kr=low["K"], Rr=low["R"])
clip("dead_bug", 8, [(0, a), (1.8, l), (2.2, l), (4, a), (5.8, swap(l)), (6.2, swap(l)), (8, a)], props=[mat(0.05)], view=70)

l = pose(QUAD, P=(0.012, 0.25, 0.495), Hl=(0.190, -0.806, 0.578), Fl=(0, -1, 0.02), Wl=(-1, 0, 0), El=(1, 0, -0.3), Gl="tesa",
         Ar=(-0.111, 1.135, 0.492), Kr=(0, -0.2, -1), Rr=(92, 0, 0))
clip("bird_dog", 10, [(0, QUAD), (2, l), (3, l), (5, QUAD), (7, swap(l)), (8, swap(l)), (10, QUAD)], "world", [mat(0.25)], view=75)


# Altezza delle spalle a braccia tese, col petto a un palmo da terra, sugli avambracci.
ARMS, CHEST, FOREARM = 0.546, 0.187, 0.314


def shoulders(p):
    """Altezza e avanzamento delle spalle in una posa a corpo dritto."""
    q = p["PR"][0]
    return p["P"][1] - 0.467 * sin(q) - 0.014 * cos(q), p["P"][2] + 0.467 * cos(q) - 0.014 * sin(q)


def tilt(make, height):
    """Inclinazione con cui le spalle stanno a quell'altezza da terra."""
    lo, hi = 30.0, 100.0
    for _ in range(40):
        q = (lo + hi) / 2
        lo, hi = (q, hi) if shoulders(make(q))[1] > height else (lo, q)
    return round(lo, 2)


def elbows(p):
    """Avambracci a terra, paralleli, gomiti sotto le spalle."""
    y = p["P"][1] - 0.467 * sin(p["PR"][0]) + 0.014 * cos(p["PR"][0])
    return pose(p, H=(0.185, y - 0.270, 0.024), E=(0.05, 0.4, -1), F=(0, -1, -0.03), W=(0, 0, -1), G="appoggio")


def kneeling(angle, y=0.55):
    """Corpo in linea dalle ginocchia alle spalle, caviglie incrociate in alto."""
    hip = (y - (THIGH - 0.001) * sin(angle), KNEE + (THIGH - 0.001) * cos(angle))
    return dict(P=pelvis(hip, angle), PR=(angle, 0, 0), A=(0.105, y + SHANK * cos(18), KNEE + SHANK * sin(18)), K=(0, -0.4, -1), R=(150, 0, 0), V=0)


a = elbows(pose(STAND, N=(-4, 0, 0), **kneeling(tilt(kneeling, FOREARM))))
b = pose(a, B=0.010)
clip("plank_ginocchia", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], "world", [mat(0.2)], view=75)

# ---- Gambe e glutei
BRIDGE = 28.0


def bridge(q):
    """Le spalle restano a terra: il bacino sale ruotando attorno a loro, fino alla linea spalle-anche-ginocchia."""
    u = q / BRIDGE
    return pose(SUPINE, A=(0.115, -0.360, SOLE), P=(0, 0.467 - 0.014 * sin(q) - 0.467 * cos(q), BACK + 0.014 - 0.014 * cos(q) + 0.467 * sin(q)),
                PR=(-90 - q, 0, 0), T=(6 * u, 0, 0), N=(-23 + 24 * u, 0, 0), D=(19 - 2 * u, 0, 0), H=(0.287, -0.042 + 0.012 * u, HANDS_DOWN + 0.001 + 0.002 * u))


swing("ponte", bridge, [(0, 0), (2, BRIDGE), (2.8, BRIDGE), (5, 0)], "world", [mat(0.05)], view=75)



def ahead(lean, below=0):
    """Braccia tese in avanti, parallele a terra anche quando il busto e' inclinato di [lean] gradi."""
    u = lean - below
    return dict(H=(0.185, -0.022 - 0.528 * cos(u), 1.423 + 0.528 * sin(u)), E=(0.6, 0.2, -1), F=(0, -cos(u), sin(u)), W=(0, -sin(u), -cos(u)), G="tesa")


a = pose(SEATED, A=(0.115, -0.330, SOLE), R=(0, 0, 6), **ahead(0))
b = pose(a, P=(0, -0.045, 0.537), PR=(40, 0, 0), N=(-16, 0, 0), **ahead(40))
c = pose(a, N=(-12, 0, 0), **crouch(20, 38, 36, 0.115, -0.330, 6), **ahead(36))
d = pose(a, P=(0, -0.342, 0.9615), R=(0, 0, 6))
clip("alzata_sedia", 5.6, [(0, a), (0.9, b), (1.6, c), (2.4, d), (3.0, d), (4.0, c), (4.9, b), (5.6, a)], props=[CHAIR], view=60)

a = pose(STAND, H=(0.200, -0.4335, 1.300), E=(0.5, 0.6, -1), F=(0, 0, 1), W=(0, -1, 0), G="appoggio", R=Z)
UPHEEL = 36
A = heel(HIP, 0, UPHEEL)
b = pose(a, P=(0, A[1] - 0.072, A[2] + 0.8835), A=A, R=(UPHEEL, 0, 0), V=UPHEEL)
clip("polpacci", 3.4, [(0, a), (1.2, b), (1.7, b), (3.4, a)], "world", [("muro", (0, -0.45, 0), 180)], view=115)

a = pose(STAND, **HIPS)
b = pose(a, N=(-8, 0, 0), **crouch(3, 70, 66))
clip("cerniera_anca", 4.4, [(0, a), (2, b), (2.4, b), (4.4, a)], hands="pelvis", view=80)

TOES = 12
a = pose(STAND, A=(0.175, 0, SOLE), K=(0.2, -1, 0), R=(0, 0, TOES), P=(0, -0.012, 0.9585), H=(0.285, -0.050, 0.905))
DEEP = crouch(32, 1, 38, 0.175, 0, TOES)
b = pose(a, N=(-16, 0, 0), D=(-4, 0, 0), **ahead(38), **DEEP)
clip("squat", 4.6, [(0, a), (2.2, b), (2.6, b), (4.6, a)], view=60)

s0 = pose(STAND, **HIPS)
FRONTLEG = crouch(9, 0, 4, HIP, 0, 4)
REAR = heel(HIP, 0.985, 62)
r2 = pose(s0, P=FRONTLEG["P"], PR=(4, 0, 0), Al=FRONTLEG["A"], Kl=FRONTLEG["K"], Rl=(0, 0, 4), Ar=m(REAR), Rr=(62, 0, 0), Vr=62, Kr=(0, -0.7, -1))
r1 = pose(s0, P=(0.022, 0.105, 0.915), PR=(5, 0, 0), Ar=(-HIP, 0.46, 0.215), Rr=(38, 0, 0), Kr=(0, -1, -0.2))
clip("affondo_indietro", 9, [(0, s0), (0.8, r1), (2.1, r2), (2.4, r2), (3.6, r1), (4.5, s0), (5.3, swap(r1)), (6.6, swap(r2)), (6.9, swap(r2)), (8.1, swap(r1)), (9, s0)],
     hands="pelvis", view=65)


# ---- Petto e spalle: il corpo si muove come un blocco solo
WIDE, NARROW = (0.9, 1, 0), (0.15, 1, 0)


def wall(angle):
    hip = (0.16 - LEG * sin(angle), SOLE + LEG * cos(angle))
    return pose(STAND, P=pelvis(hip, angle), PR=(angle, 0, 0), A=(HIP, 0.16, SOLE), R=Z,
                H=(0.250, -0.5835, 1.330), E=(0.9, 0.2, -1), F=(0, 0, 1), W=(0, -1, 0), G="appoggio")


swing("piegamenti_muro", wall, [(0, 8.5), (1.9, 21.6), (2.2, 21.6), (4, 8.5)], "world", [("muro", (0, -0.60, 0), 180)], view=115)


def table(angle):
    return pose(STAND, N=(-3, 0, 0), H=(0.245, -0.555, 0.7575), E=(0.9, 0.7, -0.6), F=(0, -1, 0), W=(0, 0, -1), G="appoggio", **plank(angle, 38, HIP, 0.73))


swing("piegamenti_tavolo", table, [(0, 40), (1.9, 54), (2.2, 54), (4, 40)], "world", [("tavolo", (0, -0.90, 0), 0)], view=70)


def push(p, x, y, elbow):
    return pose(p, N=(-5, 0, 0), H=(x, y, HANDS_DOWN), E=elbow, F=(0, -1, 0), W=(0, 0, -1), G="appoggio")


def knees(angle):
    p = pose(STAND, **kneeling(angle))
    return push(p, 0.255, shoulders(kneeling(tilt(kneeling, ARMS)))[0] + 0.060, WIDE)


high, down = tilt(kneeling, ARMS), tilt(kneeling, CHEST)
swing("piegamenti_ginocchia", knees, [(0, high), (1.9, down), (2.2, down), (4, high)], "world", [mat(0.2)], view=70)

# ---- Schiena
a = pose(STAND, P=(0, 0.25, 0.073), A=(0.10, -0.585, 0.073), K=(0.1, 0, 1), R=(-80, 0, 0), T=(4, 0, 0), C=(0, 14, 0),
         H=(0.120, -0.500, 1.150), E=(0.6, 0.6, -1), F=(0, -1, 0), W=(-1, 0, 0), G="pugno")
b = pose(a, H=(0.205, -0.135, 1.150), E=(0.15, 1, -0.1), T=(-4, 0, 0), C=(-3, -18, 0))
clip("rematore_elastico", 4, [(0, a), (1.5, b), (2, b), (4, a)], band="piedi", props=[mat(0)], view=60)

# ---- Equilibrio e resistenza
a = pose(STAND, Hl=(0.513, -0.17, 1.240), El=(0.3, 0.6, -1), Fl=(0, -0.6, 1), Wl=(1, 0, 0), Gl="appoggio")
b = pose(a, P=(0.095, -0.012, 0.9615), PR=(0, 1.5, 0), Al=(0.115, 0, SOLE), Ar=(-0.045, 0.02, 0.330), Rr=(18, 0, 0), Kr=(0, -1, 0))
c = pose(b, P=(0.099, -0.009, 0.9615))
clip("equilibrio", 8, [(0, a), (1.5, b), (3.2, c), (4.8, b), (6.5, c), (8, a)], left="world", props=[("muro", (0.53, 0, 0), -90)], view=-20)

s0 = pose(STAND)
RUN = dict(Hl=(0.200, -0.340, 1.400), Fl=(-0.05, -0.57, 0.82), El=(0.2, 0.5, -1), Hr=(-0.270, -0.030, 1.080), Er=(-0.2, 1, 0.1), Fr=(0.05, -0.82, -0.57), Wl=(-1, 0, 0), Wr=(1, 0, 0))
u = pose(STAND, P=(0.065, -0.012, 0.9605), Ar=(-HIP, -0.400, 0.505), Rr=(6, 0, 0), Kr=(0, -1, 0.6), Al=(0.100, 0, SOLE), **RUN)
clip("marcia", 2.4, [(0, s0), (0.6, u), (1.2, s0), (1.8, swap(u)), (2.4, s0)], view=45)

ATHLETE = dict(H=(0.190, -0.330, 1.200), E=(0.5, 1, -0.5), F=(-0.1, -0.85, 0.5), W=(-1, 0, 0), G="riposo")
g = pose(STAND, N=(-4, 0, 0), **crouch(14, 66, 12, 0.13, 0, 6), **ATHLETE)
gz, gy = g["P"][2], g["P"][1]
s1 = pose(g, P=(0.12, gy, gz - 0.012), Al=(0.33, 0, 0.125))
s2 = pose(g, P=(0.215, gy, gz - 0.030), Al=(0.49, 0, SOLE))
s3 = pose(s2, P=(0.330, gy, gz - 0.012), Ar=(0.06, 0, 0.125))
s4 = pose(s2, P=(0.360, gy, gz), Ar=(0.23, 0, SOLE))


def back(p):
    """Stesso passo verso destra: specchia e trasla in modo da tornare al punto di partenza."""
    q = swap(p)
    for k in ("P", "Al", "Ar"):
        q[k] = (q[k][0] + 0.36, q[k][1], q[k][2])
    return q


clip("passo_laterale", 3.2, [(0, g), (0.4, s1), (0.8, s2), (1.2, s3), (1.6, s4), (2.0, back(s1)), (2.4, back(s2)), (2.8, back(s3)), (3.2, g)], view=15)

# ---- Flessioni e plank: punte a terra, corpo dritto come un'asse
MAT = mat(0.36)
FOOT = 72


def full(angle):
    return pose(STAND, **plank(angle, FOOT))


TOP, BOTTOM = tilt(full, ARMS), tilt(full, CHEST)
UNDER = shoulders(full(TOP))[0]  # dove cadono le spalle con le braccia tese
swing("piegamenti", lambda q: push(full(q), 0.255, UNDER + 0.060, WIDE), [(0, TOP), (1.7, BOTTOM), (1.9, BOTTOM), (3.6, TOP)], "world", [MAT], view=70)
swing("piegamenti_stretti", lambda q: push(full(q), 0.135, UNDER + 0.062, NARROW), [(0, TOP), (1.8, BOTTOM), (2.0, BOTTOM), (3.8, TOP)], "world", [MAT], view=60)

a = elbows(pose(full(tilt(full, FOREARM)), N=(-5, 0, 0)))
b = pose(a, B=0.010)
clip("plank", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], "world", [MAT], view=72)

SLOPE = 75.9
a = pose(STAND, P=(0, 0, 0.3850), PR=(0, -SLOPE, 0), N=(0, 2, 0), Al=(0.846, 0, 0.157), Ar=(0.832, 0, 0.0615), K=(0, -1, 0), Rl=(0, -SLOPE, 0), Rr=(0, -SLOPE - 6, 0),
         Hl=HIPS["H"], El=(1, 0.5, 0), Fl=HIPS["F"], Wl=HIPS["W"], Gl="fianco",
         Hr=(-0.499, -0.288, 0.026), Er=(0, 0.6, -1), Fr=(0, -1, -0.03), Wr=(0, 0, -1), Gr="appoggio")
b = pose(a, B=0.010)
clip("plank_laterale", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], left="pelvis", right="world", props=[mat(-0.05, 90, 0.12)], view=12)

# ---- Addominali
a = pose(SUPINE, **temples(-23, 19))
b = pose(a, L=(3, 0, 0), T=(29, 0, 0), **temples(6, 8))
clip("crunch", 3.6, [(0, a), (1.5, b), (1.9, b), (3.6, a)], props=[mat(0.05)], view=75)

LEGS = [(0, 6), (0.8, 30), (1.5, 60), (2.1, 86), (2.3, 86), (3.0, 60), (3.8, 30), (4.8, 6)]
clip("sollevamento_gambe", 4.8, [(t, pose(SUPINE, **lying(g))) for t, g in LEGS], "world", [mat(0.05)], view=70, flow=True)

a = pose(SUPINE, L=(3, 0, 0), T=(30, 0, 0), **temples(4, 6))
low = lying(16)
l = pose(a, L=(3, 0, -6), T=(30, 0, -26), Er=(-1, -0.55, 0.1), Al=(0.10, -0.270, 0.470), Kl=(0, 0.6, 1), Rl=(-96, 0, 0), Ar=m(low["A"]), Kr=low["K"], Rr=low["R"])
clip("crunch_bicicletta", 4, [(0, l), (0.35, l), (2, swap(l)), (2.35, swap(l)), (4, l)], props=[mat(0.05)], view=55)

# ---- Schiena: pancia a terra
a = pose(STAND, P=(0, 0, 0.139), PR=(89, 0, 0), N=(-8, 0, 0), H=(0.200, -1.045, 0.050), E=(1, 0.2, 0.2), F=(0, -1, 0), W=(0, 0, -1), G="tesa",
         A=(0.10, 0.882, 0.058), K=(0, 0, -1), R=(172, 0, 0))
b = pose(a, L=(-15, 0, 0), T=(-14, 0, 0), N=(-6, 0, 0), H=(0.200, -1.012, 0.375), A=(0.11, 0.872, 0.235), F=(0, -0.95, 0.3), R=(160, 0, 0))
clip("superman", 5, [(0, a), (1.6, b), (3.0, b), (5, a)], "world", [mat(-0.05)], view=72)

# ---- Sedia
EDGE = dict(H=(0.225, -0.172, 0.4685), E=(0.05, 1, 0), F=(0, -1, -0.25), W=(0, 0, -1), G="bordo")
a = pose(STAND, P=(0, -0.315, 0.516), PR=(0, 0, 0), C=(-4, 0, 0), A=(0.115, -0.790, SOLE), K=(0.03, -1, 0.6), R=(0, 0, 4), **EDGE)
b = pose(a, P=(0, -0.325, 0.345), PR=(4, 0, 0))
clip("dip_sedia", 4, [(0, a), (1.8, b), (2.0, b), (4, a)], "world", [CHAIR], view=60)

HANG = dict(H=(0.265, 0.020, 0.905), E=(0.6, 1, 0), F=(0, -0.05, -1), W=(-0.4, 1, 0), G="riposo")
sit = crouch(0, 0, 0, HIP, 0, 3)
a = pose(STAND, N=(-2, 0, 0), D=(2, 0, 0), **sit, **HANG)
b = pose(a, B=0.012)
clip("sedia_muro", 6, [(0, a), (1.5, b), (3, a), (4.5, b), (6, a)], props=[("muro", (0, sit["P"][1] + 0.0975, 0), 0)], view=50)

# ---- Fiato: gesti continui
top = push(full(TOP), 0.215, UNDER + 0.015, WIDE)
l = pose(top, Al=(0.110, 0.383, 0.172), Kl=(0.05, -0.904, -0.427), Rl=(105, 0, 0), Vl=60)
mid = pose(top, P=(0, top["P"][1], top["P"][2] + 0.090), PR=(86, 0, 0), A=(0.11, 0.850, 0.350), K=(0.1, -1, -0.8), R=(72, 0, 0), V=10)
clip("mountain_climber", 1.5, [(0, l), (0.12, l), (0.42, mid), (0.75, swap(l)), (0.87, swap(l)), (1.17, mid), (1.5, l)], "world", [MAT], view=68, flow=True)

j0 = pose(STAND, A=(0.090, 0, SOLE), R=(0, 0, 4), G="tesa")
j1 = pose(j0, P=(0, -0.012, 1.000), A=(0.21, 0, 0.160), R=(26, 0, 8), H=(0.712, -0.03, 1.420), E=(0.2, 1, -0.3), F=(1, 0, 0), W=(0, -1, 0))
j2 = pose(j0, **dict(stance(0.33, 26, 16, 10), H=(0.135, -0.030, 2.012), E=(1, 0.2, 0), F=(-0.16, 0, 1), W=(0, -1, 0)))
clip("jumping_jack", 1.4, [(0, j0), (0.35, j1), (0.7, j2), (1.05, j1), (1.4, j0)], "chest", view=20, flow=True)

low = pose(STAND, N=(-16, 0, 0), D=(-4, 0, 0), H=(0.265, 0.290, 0.995), E=(0.3, 1, 0), F=(0, 0.45, -1), W=(-1, 0, 0), G="tesa", **crouch(31, 6, 40, 0.175, 0, TOES))
tall = pose(STAND, A=(0.175, 0, SOLE), R=(0, 0, TOES), K=(0.2, -1, 0), P=(0, -0.012, 0.9585), G="tesa")
off = pose(tall, **stance(0.175, 10, TOES, 44), H=(0.225, -0.525, 1.520), F=(0, -1, 0.2), E=(0.5, 0.3, -1))
air = pose(tall, P=(0, 0.01, 1.200), A=(0.150, 0.045, 0.325), R=(48, 0, 6), V=0, H=(0.225, -0.430, 1.790), F=(0, -0.75, 0.65), E=(0.5, 0.3, -1))
land = pose(tall, N=(-6, 0, 0), H=(0.235, -0.380, 1.120), E=(0.4, 1, -0.4), F=(0, -0.9, -0.2), **crouch(20, 52, 18, 0.175, 0, TOES, 12))
clip("squat_salto", 3, [(0, tall), (0.9, low), (1.05, low), (1.4, off), (1.62, air), (1.86, land), (2.2, low), (3, tall)], view=55, flow=True)


def floor(p, x=0.235):
    return pose(p, H=(x, UNDER + 0.020, HANDS_DOWN), E=WIDE, F=(0, -1, 0), W=(0, 0, -1), G="appoggio")


FEET = UNDER + 0.46
stand = pose(STAND, P=(0, FEET - 0.012, 0.9585), A=(0.15, FEET, SOLE), R=(0, 0, 8), H=(0.250, FEET - 0.050, 0.902), G="tesa")
squat = floor(pose(STAND, L=(24, 0, 0), T=(16, 0, 0), N=(-16, 0, 0), D=(-6, 0, 0), **crouch(46, 4, 50, 0.17, FEET, 10, 28)))
hop = floor(pose(STAND, N=(-8, 0, 0), P=(0, UNDER + 0.52, 0.500), PR=(82, 0, 0), A=(0.12, UNDER + 0.98, 0.250), R=(58, 0, 0), V=16, K=(0.1, -1, -0.6)))
down, high = floor(pose(full(BOTTOM), N=(-5, 0, 0))), floor(pose(full(TOP), N=(-5, 0, 0)))
lift = pose(stand, **stance(0.15, 10, 6, 44, FEET), H=(0.240, FEET - 0.05, 2.055), E=(0.6, 0.6, 0), F=(0, 0, 1), W=(-1, 0, 0))
fly = pose(lift, P=(0, FEET, 1.190), A=(0.13, FEET + 0.035, 0.315), R=(48, 0, 4), V=0, H=(0.215, FEET - 0.03, 2.235))
rise = pose(stand, N=(-12, 0, 0), H=(0.235, FEET - 0.40, 0.610), E=(0.6, 1, 0), F=(0, -0.35, -1), W=(-0.5, 0.8, -0.3), **crouch(30, 26, 46, 0.16, FEET, 8))
throw = pose(stand, P=(0, FEET - 0.012, 0.952), H=(0.300, FEET - 0.480, 1.450), F=(0, -0.8, 0.6), E=(0.5, 0.4, -1))
clip("burpee", 6.4, [(0, stand), (0.55, rise), (1.0, squat), (1.2, squat), (1.45, hop), (1.75, high), (2.4, down), (2.55, down), (3.2, high), (3.5, hop), (3.8, squat),
                     (3.95, squat), (4.3, rise), (4.6, throw), (4.8, lift), (5.0, fly), (5.2, lift), (5.5, throw), (6.4, stand)], "world", [MAT], view=62, flow=True)
