"""Cinematica di Fulcro: da punti di appoggio nello spazio agli angoli delle articolazioni.

Assi: la persona guarda verso -Y, Z in alto, la sua sinistra e' +X. Angoli in gradi.
Una posa e' un dizionario:
  P bacino, PR (inclinazione avanti, lato, rotazione), L zona lombare, T dorso, N collo, D testa,
  C scapole (su, avanti), B pancia che si gonfia; per lato (l/r):
  H polso, E direzione del gomito, F direzione delle dita, W direzione del palmo,
  A caviglia, K direzione del ginocchio, R rotazione del piede, V piega delle dita del piede, G forma della mano (hands.py).
"""
import math

import bpy
from mathutils import Matrix, Quaternion, Vector

DIRS = ("El", "Er", "Fl", "Fr", "Wl", "Wr", "Kl", "Kr")


def rot(pitch=0, side=0, twist=0):
    return (Matrix.Rotation(math.radians(twist), 3, "Z") @ Matrix.Rotation(math.radians(side), 3, "Y")
            @ Matrix.Rotation(math.radians(pitch), 3, "X"))


def frame(d, n):
    d = d.normalized()
    n = (n - d * n.dot(d)).normalized()
    return Matrix((d, n, d.cross(n))).transposed()


def two_bone(root, target, a, b, pole):
    """Posizione del giunto centrale, direzioni dei due segmenti, asse di piega, quanto manca al bersaglio."""
    u = target - root
    dist = u.length
    miss = max(0.0, dist - (a + b) * 0.9995)
    dist = max(min(dist, (a + b) * 0.9995), abs(a - b) + 0.01)
    u.normalize()
    p = pole - u * pole.dot(u)
    p.normalize()
    cos = (a * a + dist * dist - b * b) / (2 * a * dist)
    mid = root + (u * cos + p * math.sqrt(max(0.0, 1 - cos * cos))) * a
    end = root + u * dist
    return mid, (mid - root).normalized(), (end - mid).normalized(), p.cross(u), miss


class Rig:
    def __init__(self, rig):
        self.rig = rig
        self.L = {b.name: b.matrix_local.copy() for b in rig.data.bones}
        self.parent = {b.name: b.parent.name if b.parent else None for b in rig.data.bones}
        self.order = [b.name for b in rig.data.bones]
        h = self.head = {b.name: b.head_local.copy() for b in rig.data.bones}
        self.limb = {}
        for s in "lr":
            for key, names in (("arm", ("upperarm_", "lowerarm_", "hand_")), ("leg", ("thigh_", "calf_", "foot_"))):
                a, b, c = (h[n + s] for n in names)
                u = (c - a).normalized()
                p = (b - a) - u * (b - a).dot(u)
                n = p.cross(u)
                self.limb[key + s] = ((b - a).length, (c - b).length, frame(b - a, n), frame(c - b, n), (c - b).normalized())
            f = (h["middle_02_" + s] - h["middle_01_" + s]).normalized()
            across = h["pinky_01_" + s] - h["index_01_" + s]
            across = (across - f * across.dot(f)).normalized()
            palm = f.cross(across) * (-1 if s == "l" else 1)
            t = (h["thumb_02_" + s] - h["thumb_01_" + s]).normalized()

            def turn(v, to):
                """Asse che porta v verso [to]."""
                return v.cross(to).normalized()

            self.limb["hand" + s] = (frame(f, palm), f, {
                "flex": turn(f, palm), "spread": turn(f, -across), "close": turn(t, across), "lift": turn(t, palm), "roll": t * (1 if s == "l" else -1),
                "bend": turn(t, across),
            })

    def solve(self, p, space):
        """Ritorna matrici di skinning per osso, polsi/palmi e difetti trovati."""
        X, info = {}, {"miss": 0.0, "elbow": 0.0, "knee": 0.0, "wrist": 0.0}
        h = self.head

        def put(name, D, at=None):
            if at is None:
                at = X[self.parent[name]] @ h[name]
            X[name] = Matrix.Translation(at) @ D.to_4x4() @ Matrix.Translation(-h[name])
            return at

        X["Root"] = Matrix.Identity(4)
        Dp = rot(*p["PR"])
        put("pelvis", Dp, Vector(p["P"]))
        L, T = p["L"], p["T"]
        d = Dp @ rot(L[0] * 0.55, L[1] * 0.55, L[2] * 0.4)
        put("spine_01", d)
        if "respiro" in h:
            X["respiro"] = X["spine_01"] @ Matrix.Translation((0, -p["B"][0], 0))
        d = d @ rot(L[0] * 0.45 + T[0] * 0.35, L[1] * 0.45 + T[1] * 0.35, L[2] * 0.6 + T[2] * 0.4)
        put("spine_02", d)
        chest = d @ rot(T[0] * 0.65, T[1] * 0.65, T[2] * 0.6)
        put("spine_03", chest)
        d = chest @ rot(*p["N"])
        put("neck_01", d)
        put("head", d @ rot(*p["D"]))
        self.palm = {}
        for s, sign in (("l", 1), ("r", -1)):
            sp = space[s]
            ref = {"chest": "spine_03", "pelvis": "pelvis"}.get(sp)
            M = X[ref] if ref else Matrix.Identity(4)
            R = M.to_3x3()
            target = M @ Vector(p["H" + s])
            # La scapola accompagna il braccio che sale sopra la spalla.
            local = chest.transposed() @ (target - X["spine_03"] @ h["upperarm_" + s])
            lift = math.degrees(math.atan2(local.z, math.hypot(local.x, local.y) + 1e-6))
            up = p["C"][0] + max(0.0, lift - 5) * 0.28
            put("clavicle_" + s, chest @ rot(0, -up * sign, -p["C"][1] * sign))
            a, b, F1, F2, axis = self.limb["arm" + s]
            root = X["clavicle_" + s] @ h["upperarm_" + s]
            mid, d1, d2, n, miss = two_bone(root, target, a, b, R @ Vector(p["E" + s]))
            info["miss"] = max(info["miss"], miss)
            info["elbow"] = max(info["elbow"], math.degrees(d1.angle(d2)))
            put("upperarm_" + s, frame(d1, n) @ F1.transposed(), root)
            fore = frame(d2, n) @ F2.transposed()
            Fh, fdir, axes = self.limb["hand" + s]
            if p.get("F" + s) is not None:
                hand = frame(R @ Vector(p["F" + s]), R @ Vector(p["W" + s])) @ Fh.transposed()
                q = (fore.transposed() @ hand).to_quaternion()
                tw = 2 * math.atan2(Vector((q.x, q.y, q.z)).dot(axis), q.w)
                tw = (tw + math.pi) % (2 * math.pi) - math.pi
                # Il polso non gira da solo: meta' della rotazione la fa l'avambraccio.
                fore = fore @ Matrix.Rotation(tw * 0.55, 3, axis)
                swing = (hand @ fdir).angle(d2)
                info["wrist"] = max(info["wrist"], math.degrees(swing))
            else:
                hand = fore
            put("lowerarm_" + s, fore, mid)
            at = put("hand_" + s, hand)
            self.palm[s] = at + hand @ (fdir * 0.092 + axes["spread"] * (0.022 if s == "l" else -0.022))
            g = p["G" + s]
            turn = lambda deg, k: Matrix.Rotation(math.radians(deg), 3, axes[k])  # noqa: E731, B023
            for j, f in enumerate(("index", "middle", "ring", "pinky")):
                knuckle, mid_joint, tip, spread = g[j * 4:j * 4 + 4]
                df = hand @ turn(spread, "spread") @ turn(knuckle, "flex")
                put(f"{f}_01_{s}", df)
                df = df @ turn(mid_joint, "flex")
                put(f"{f}_02_{s}", df)
                put(f"{f}_03_{s}", df @ turn(tip, "flex"))
            close, lift, roll, second, third = g[16:21]
            dt = hand @ turn(close, "close") @ turn(lift, "lift") @ turn(roll, "roll")
            put(f"thumb_01_{s}", dt)
            dt = dt @ turn(second, "bend")
            put(f"thumb_02_{s}", dt)
            put(f"thumb_03_{s}", dt @ turn(third, "bend"))

            a, b, F1, F2, _ = self.limb["leg" + s]
            root = X["pelvis"] @ h["thigh_" + s]
            mid, d1, d2, n, miss = two_bone(root, Vector(p["A" + s]), a, b, Vector(p["K" + s]))
            info["miss"] = max(info["miss"], miss)
            info["knee"] = max(info["knee"], math.degrees(d1.angle(d2)))
            put("thigh_" + s, frame(d1, n) @ F1.transposed(), root)
            put("calf_" + s, frame(d2, n) @ F2.transposed(), mid)
            foot = rot(*p["R" + s])
            put("foot_" + s, foot)
            put("ball_" + s, foot @ rot(-p["V" + s][0]))
        return X, info

    def basis(self, X):
        """Da matrici di skinning a trasformazioni locali delle ossa di posa."""
        out = {}
        for name in self.order:
            M = X[name] @ self.L[name]
            par = self.parent[name]
            base = X[par] @ self.L[name] if par else self.L[name]
            out[name] = base.inverted() @ M
        return out


def flow(keys, t):
    """Curva continua fra le pose (Hermite monotona): nei salti e nei gesti fluidi il corpo non si ferma a ogni posa.

    Monotona vuol dire che non supera mai le pose chiave: un piede fermo a terra resta fermo."""
    n = len(keys)
    i = max(k for k in range(n - 1) if keys[k][0] <= t + 1e-6)
    times = [k[0] for k in keys]
    closed = keys[0][1] == keys[-1][1]

    def slope(k, get):
        """Pendenza alla posa k; se il ciclo si chiude, la prima e l'ultima posa sono la stessa."""
        if 0 < k < n - 1:
            h0, h1 = times[k] - times[k - 1], times[k + 1] - times[k]
            d0, d1 = (get(k) - get(k - 1)) / h0, (get(k + 1) - get(k)) / h1
        elif closed:
            h0, h1 = times[-1] - times[-2], times[1] - times[0]
            d0, d1 = (get(n - 1) - get(n - 2)) / h0, (get(1) - get(0)) / h1
        else:
            return 0.0
        if d0 * d1 <= 0:
            return 0.0
        w0, w1 = 2 * h1 + h0, h1 + 2 * h0
        return (w0 + w1) / (w0 / d0 + w1 / d1)

    h = times[i + 1] - times[i]
    u = min(1.0, (t - times[i]) / h)
    out = {}
    for k, v in keys[i][1].items():
        if v is None:
            out[k] = None
            continue
        row = []
        for c in range(len(v)):
            get = lambda j: float(keys[j][1][k][c])  # noqa: E731, B023
            a, b, sa, sb = get(i), get(i + 1), slope(i, get), slope(i + 1, get)
            row.append((2 * u ** 3 - 3 * u * u + 1) * a + (u ** 3 - 2 * u * u + u) * h * sa + (3 * u * u - 2 * u ** 3) * b + (u ** 3 - u * u) * h * sb)
        out[k] = Vector(row).normalized() if k in DIRS else Vector(row) if len(row) == 3 else tuple(row)
    return out


def mix(a, b, t, space, shoulders):
    t = 0.5 - 0.5 * math.cos(math.pi * t)
    out = {}
    for k, va in a.items():
        vb = b[k]
        if va is None:
            out[k] = None
        elif len(va) > 3:
            out[k] = tuple(x + (y - x) * t for x, y in zip(va, vb))
        elif k in DIRS:
            u, v = Vector(va).normalized(), Vector(vb).normalized()
            out[k] = u.slerp(v, t, u.lerp(v, t)) if u.dot(v) > -0.999 else u.lerp(v, t)
        elif k in ("Hl", "Hr") and space[k[1]] == "chest":
            # Le mani libere percorrono archi attorno alla spalla, non linee rette.
            c = shoulders[k[1]]
            u, v = Vector(va) - c, Vector(vb) - c
            d = u.normalized().slerp(v.normalized(), t, u.lerp(v, t).normalized())
            out[k] = c + d * (u.length + (v.length - u.length) * t)
        else:
            out[k] = Vector(va).lerp(Vector(vb), t)
    return out
