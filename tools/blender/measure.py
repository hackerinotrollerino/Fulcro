"""Misura una posa come farebbe un istruttore: angoli delle articolazioni, allineamenti, contatti, equilibrio.

Lavora sulle matrici di solver.py e deforma la pelle da solo: niente fotogrammi da calcolare, un esercizio si controlla in un istante.
"""
import math

import numpy as np
from mathutils import Vector
from mathutils.bvhtree import BVHTree

UP, AHEAD = Vector((0, 0, 1)), Vector((0, -1, 0))
# Segmento: (da, a, punto del baricentro, parte del peso del corpo). Tabelle antropometriche di Winter.
WEIGHTS = [("neck_01", "head", 1.6, 0.081), ("spine_03", "neck_01", 0.45, 0.216), ("spine_01", "spine_03", 0.5, 0.139), ("pelvis", "spine_01", 0.1, 0.142)]
for _s in "lr":
    WEIGHTS += [("upperarm_" + _s, "lowerarm_" + _s, 0.436, 0.028), ("lowerarm_" + _s, "hand_" + _s, 0.43, 0.016), ("hand_" + _s, "middle_02_" + _s, 0.6, 0.006),
                ("thigh_" + _s, "calf_" + _s, 0.433, 0.100), ("calf_" + _s, "foot_" + _s, 0.433, 0.0465), ("foot_" + _s, "ball_" + _s, 0.5, 0.0145)]


def deg(a, b):
    return math.degrees(a.angle(b))


class Skin:
    """Punti, pesi e facce del robot, divisi per parte del corpo."""

    def __init__(self, body):
        me = body.data
        self.P = np.empty(len(me.vertices) * 3)
        me.vertices.foreach_get("co", self.P)
        self.P = np.c_[self.P.reshape(-1, 3), np.ones(len(me.vertices))]
        self.bones = [g.name for g in body.vertex_groups]
        self.I, self.W = np.zeros((len(self.P), 5), int), np.zeros((len(self.P), 5))
        for v in me.vertices:
            for k, g in enumerate(sorted(v.groups, key=lambda g: -g.weight)[:5]):
                self.I[v.index, k], self.W[v.index, k] = g.group, g.weight
        self.W /= self.W.sum(1, keepdims=True)
        self.F = np.empty(len(me.polygons) * 3, int)
        me.polygons.foreach_get("vertices", self.F)
        self.F = self.F.reshape(-1, 3)
        main = np.array(self.bones)[self.I[:, 0]]
        y = self.P[:, 1]
        self.part = {}
        for s in "lr":
            fingers = np.array([b.endswith("_" + s) and b.split("_")[0] in ("index", "middle", "ring", "pinky", "thumb") for b in main])
            self.part |= {
                "piede_" + s: np.isin(main, ("foot_" + s, "ball_" + s)), "punta_" + s: main == "ball_" + s, "tallone_" + s: (main == "foot_" + s) & (y > 0.0) & (self.P[:, 2] < 0.05),
                "gamba_" + s: main == "calf_" + s, "ginocchio_" + s: np.isin(main, ("calf_" + s, "thigh_" + s)) & (abs(self.P[:, 2] - 0.516) < 0.075), "coscia_" + s: main == "thigh_" + s,
                "palmo_" + s: main == "hand_" + s, "dita_" + s: fingers, "mano_" + s: fingers | (main == "hand_" + s),
                "avambraccio_" + s: main == "lowerarm_" + s, "gomito_" + s: np.isin(main, ("lowerarm_" + s,)) & (np.hypot(self.P[:, 0] - (0.362 if s == "l" else -0.362), self.P[:, 2] - 1.226) < 0.06), "braccio_" + s: main == "upperarm_" + s,
            }
            for f in ("index", "middle", "ring", "pinky", "thumb"):
                self.part[f"{f}_{s}"] = main == f"{f}_03_{s}"
        trunk = np.isin(main, ("spine_01", "spine_02", "spine_03", "respiro", "clavicle_l", "clavicle_r"))
        self.part |= {"testa": main == "head", "busto": trunk | (main == "pelvis"), "dorso": np.isin(main, ("spine_02", "spine_03")) & (y > 0.02), "glutei": (main == "pelvis") & (y > 0.02) | np.isin(main, ("thigh_l", "thigh_r")) & (y > 0.05) & (self.P[:, 2] > 0.84),
                      "lombari": (main == "spine_01") & (y > 0.02), "petto": (main == "spine_03") & (y < -0.02), "pancia": np.isin(main, ("spine_01", "respiro", "spine_02", "pelvis")) & (y < -0.02), "tutto": np.ones(len(main), bool)}

    def bend(self, X):
        A = np.array([np.array(X[b]) for b in self.bones])[:, :3]
        out = np.zeros((len(self.P), 3))
        for k in range(5):
            out += self.W[:, k, None] * np.einsum("nij,nj->ni", A[self.I[:, k]], self.P)
        return out


class Pose:
    def __init__(self, solver, skin, X, props=()):
        self.h, self.X, self.skin, self.props = solver.head, X, skin, props
        self.V = skin.bend(X)

    # ---- Punti e direzioni
    def at(self, bone):
        return self.X[bone] @ self.h[bone]

    def mid(self, bone):
        return (self.at(bone + "_l") + self.at(bone + "_r")) / 2

    def axis(self, bone, v):
        return (self.X[bone].to_3x3() @ Vector(v)).normalized()

    # ---- Angoli in gradi, come si leggono sui manuali
    def knee(self, s):
        return deg(self.at("calf_" + s) - self.at("thigh_" + s), self.at("foot_" + s) - self.at("calf_" + s))

    def elbow(self, s):
        return deg(self.at("lowerarm_" + s) - self.at("upperarm_" + s), self.at("hand_" + s) - self.at("lowerarm_" + s))

    def hip(self, s):
        """Flessione dell'anca rispetto al bacino: 0 in piedi, positiva portando la coscia avanti."""
        d = self.X["pelvis"].to_3x3().transposed() @ (self.at("calf_" + s) - self.at("thigh_" + s)).normalized()
        return math.degrees(math.atan2(-d.y, -d.z))

    def spread(self, s):
        """Abduzione dell'anca: positiva verso l'esterno."""
        d = self.X["pelvis"].to_3x3().transposed() @ (self.at("calf_" + s) - self.at("thigh_" + s)).normalized()
        return math.degrees(math.asin(max(-1, min(1, d.x * (1 if s == "l" else -1)))))

    def ankle(self, s):
        """Dorsiflessione: 0 a piede perpendicolare alla gamba, negativa sulle punte."""
        shank = (self.at("calf_" + s) - self.at("foot_" + s)).normalized()
        return 90 - deg(shank, self.axis("foot_" + s, (0, -1, 0)))

    def wrist(self, s):
        """Estensione del polso: positiva col dorso verso l'avambraccio."""
        f = self.X["hand_" + s].to_3x3() @ (self.h["middle_02_" + s] - self.h["middle_01_" + s])
        across = self.X["hand_" + s].to_3x3() @ (self.h["pinky_01_" + s] - self.h["index_01_" + s])
        palm = f.cross(across) * (-1 if s == "l" else 1)
        a = (self.at("hand_" + s) - self.at("lowerarm_" + s)).normalized()
        return deg(a, f) * (-1 if a.dot(palm) < 0 else 1)

    def shoulder(self, s):
        """Quanto il braccio e' lontano dal fianco, rispetto al torace: 0 lungo il corpo, 90 all'altezza della spalla, 180 sopra la testa."""
        d = self.X["spine_03"].to_3x3().transposed() @ (self.at("lowerarm_" + s) - self.at("upperarm_" + s))
        return deg(d, Vector((0, 0, -1)))

    def flare(self, s):
        """Angolo fra braccio e busto visto dall'alto nelle flessioni: 45 gradi e' il gomito da manuale."""
        d = self.X["spine_03"].to_3x3().transposed() @ (self.at("lowerarm_" + s) - self.at("upperarm_" + s))
        return math.degrees(math.atan2(abs(d.x), -d.z))

    def lean(self):
        """Inclinazione del busto in avanti rispetto alla verticale."""
        d = self.mid("upperarm") - self.mid("thigh")
        return math.degrees(math.atan2(-d.y, d.z))

    def thigh(self, s):
        """Inclinazione della coscia: 0 parallela a terra, positiva con il ginocchio piu' basso dell'anca."""
        d = self.at("calf_" + s) - self.at("thigh_" + s)
        return math.degrees(math.asin(-d.normalized().z))

    def shank(self, s):
        """Inclinazione della gamba rispetto alla verticale, positiva col ginocchio avanti."""
        d = self.at("calf_" + s) - self.at("foot_" + s)
        return math.degrees(math.atan2(math.copysign(math.hypot(d.x, d.y), -d.y), d.z))

    def upper(self, s):
        """Quanto il braccio devia dalla verticale."""
        d = self.at("lowerarm_" + s) - self.at("upperarm_" + s)
        return min(deg(d, UP), deg(d, -UP))

    def fore(self, s):
        d = self.at("hand_" + s) - self.at("lowerarm_" + s)
        return min(deg(d, UP), deg(d, -UP))

    def line(self, s="l", end="foot"):
        """Quanto l'anca esce dalla retta spalla-caviglia (o spalla-ginocchio), in centimetri: positiva se il bacino e' alto."""
        a, b, p = self.mid("upperarm"), self.mid(end), self.mid("thigh")
        u = (b - a).normalized()
        off = (p - a) - u * (p - a).dot(u)
        return off.length * 100 * (1 if off.z > 0 else -1)

    def neck(self):
        """Angolo fra collo-testa e dorso: 0 in linea, positivo in avanti."""
        t, h = self.X["spine_03"].to_3x3(), self.X["head"].to_3x3()
        r = t.transposed() @ h
        return math.degrees(math.atan2(r[2][1], r[2][2]))

    def track(self, s):
        """Quanto il ginocchio esce dalla direzione del piede visto dall'alto, in gradi."""
        d = self.at("calf_" + s) - self.at("foot_" + s)
        f = self.axis("foot_" + s, (0, -1, 0))
        if math.hypot(d.x, d.y) < 0.05:
            return 0.0
        a = math.degrees(math.atan2(d.x, -d.y) - math.atan2(f.x, -f.y)) * (1 if s == "l" else -1)
        return (a + 180) % 360 - 180

    # ---- Contatti, in millimetri
    def low(self, part):
        """Altezza del punto piu' basso di una parte."""
        return self.V[self.skin.part[part], 2].min() * 1000

    def lowest(self):
        i = int(self.V[:, 2].argmin())
        return self.skin.bones[self.skin.I[i, 0]]

    def wall(self, part):
        """Distanza dal muro della parte piu' vicina: negativa se ci entra."""
        pos, yaw = next((p, y) for n, p, y in self.props if n == "muro")
        a = math.radians(yaw)
        n = np.array((math.sin(a), -math.cos(a), 0))
        return ((self.V[self.skin.part[part]] - np.array(pos)) @ n).min() * 1000

    def gap(self, part, other):
        """Distanza fra una parte e la superficie di un'altra: negativa se entra."""
        F = self.skin.F[self.skin.part[other][self.skin.F].all(1)]
        used, inv = np.unique(F, return_inverse=True)
        tree = BVHTree.FromPolygons([tuple(p) for p in self.V[used]], inv.reshape(-1, 3).tolist())
        best = 9.0
        pts = self.V[self.skin.part[part]]
        for p in pts[:: max(1, len(pts) // 1500)]:
            q, n, _, d = tree.find_nearest(Vector(p))
            if q is None:
                continue
            # Dentro solo se la superficie sta proprio di fronte: vicino a un orlo il segno della normale inganna.
            best = min(best, -d if d < 0.06 and (Vector(p) - q).dot(n) < -0.85 * d else d)
        return best * 1000

    # ---- Equilibrio
    def balance(self):
        """Distanza del baricentro dal bordo dell'appoggio, in centimetri: positiva se il corpo sta in piedi da solo."""
        c = sum((self.at(a).lerp(self.at(b), t) * w for a, b, t, w in WEIGHTS), Vector())
        p = self.V[self.V[:, 2] < 0.006][:, :2]
        p = np.unique(np.round(p, 3), axis=0)
        if len(p) < 3:
            return -99.0
        p = p[np.lexsort((p[:, 1], p[:, 0]))]

        def half(q):
            out = []
            for v in q:
                while len(out) > 1 and np.cross(out[-1] - out[-2], v - out[-2]) <= 0:
                    out.pop()
                out.append(v)
            return out[:-1]

        hull = np.array(half(p) + half(p[::-1]))
        e = np.roll(hull, -1, 0) - hull
        n = np.stack((-e[:, 1], e[:, 0]), 1) / np.linalg.norm(e, axis=1, keepdims=True).clip(1e-9)
        return float((((np.array((c.x, c.y)) - hull) * n).sum(1)).min() * 100)


def card(p):
    """Tutte le misure di una posa in poche righe."""
    b = lambda f: "/".join(f"{f(s):.0f}" for s in "lr")  # noqa: E731
    c = lambda n: "/".join(f"{p.low(n + '_' + s):.0f}" for s in "lr")  # noqa: E731
    return (f"busto {p.lean():.0f} | anca {b(p.hip)} apre {b(p.spread)} ginocchio {b(p.knee)} caviglia {b(p.ankle)} coscia {b(p.thigh)} gamba {b(p.shank)} segue {b(p.track)} | "
            f"spalla {b(p.shoulder)} gomito {b(p.elbow)} polso {b(p.wrist)} braccio {b(p.upper)} avamb {b(p.fore)} | collo {p.neck():.0f} | "
            f"mm: piede {c('piede')} punta {c('punta')} tallone {c('tallone')} ginocchio {c('ginocchio')} palmo {c('palmo')} dita {c('dita')} gomito {c('gomito')} avamb {c('avambraccio')} testa {p.low('testa'):.0f} dorso {p.low('dorso'):.0f} glutei {p.low('glutei'):.0f} petto {p.low('petto'):.0f} | baricentro {p.balance():.0f}")
