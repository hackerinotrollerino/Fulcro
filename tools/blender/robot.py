"""Costruisce il robot: pochi gusci lisci sopra una tuta nera, divisi in muscoli da fughe sottili; testa, mani e stivali.

Uso: blender --background --python robot.py -- robot.blend
Il corpo di partenza (MakeHuman, CC0) da' solo proporzioni, scheletro e pesi: la superficie viene tagliata e rifatta.
Si lavora sul lato sinistro (x positivo); il destro e' lo specchio.
"""
import math
import os
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector

from bl_ext.blender_org.mpfb.services.humanservice import HumanService
from bl_ext.blender_org.mpfb.services.targetservice import TargetService

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from charts import Trunk, Tube, inside, smooth, unit  # noqa: E402
from forms import radius, soft  # noqa: E402
from plates import FIBRE, LUNGO, MUSCLES, REGIONS, SHELLS  # noqa: E402

GAP = 0.0016          # meta' della fuga fra due gusci
SEAM = 0.0007         # meta' della fuga fra due muscoli dello stesso guscio
BEVEL = 0.0014        # larghezza dello smusso
RISE = 0.0046         # altezza del guscio sopra la tuta
FIBRE_TILE = 0.029    # larghezza di quattro fasci di fibre


# ---- Maglie come vettori: punti P, triangoli F, pesi W (punti x ossa), coordinate U della trama, normali N dove si vogliono decise a mano
class Mesh:
    N = None

    def __init__(self, P, F, W, U=None):
        self.P, self.F, self.W = np.asarray(P, float), np.asarray(F, int), np.asarray(W, float)
        self.U = np.zeros((len(self.P), 2)) if U is None else U

    def pick(self, faces):
        """Solo quei triangoli, con i punti che usano."""
        F = self.F[faces]
        used, inv = np.unique(F, return_inverse=True)
        return Mesh(self.P[used], inv.reshape(-1, 3), self.W[used]), used

    def normals(self):
        a, b, c = (self.P[self.F[:, i]] for i in range(3))
        n = np.cross(b - a, c - a)
        N = np.zeros_like(self.P)
        for i in range(3):
            np.add.at(N, self.F[:, i], n)
        return N / np.linalg.norm(N, axis=1, keepdims=True).clip(1e-12)


def starting_body():
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    macro = TargetService.get_default_macro_info_dict()
    macro.update(gender=1.0, muscle=0.62, weight=0.45, height=0.55)
    body = HumanService.create_human(macro_detail_dict=macro)
    rig = HumanService.add_builtin_rig(body, "game_engine")
    for m in list(body.modifiers):
        body.modifiers.remove(m)
    deps = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(body.evaluated_get(deps), preserve_all_data_layers=True, depsgraph=deps)
    me.transform(body.matrix_world)
    o = bpy.data.objects.new("Base", me)
    bpy.context.scene.collection.objects.link(o)
    for g in body.vertex_groups:
        o.vertex_groups.new(name=g.name)
    keep = o.vertex_groups["body"].index
    bm = bmesh.new()
    bm.from_mesh(me)
    dl = bm.verts.layers.deform.active
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if keep not in v[dl]], context="VERTS")
    bm.to_mesh(me)
    bm.free()
    o.modifiers.new("Morbido", "SUBSURF").levels = 1
    deps = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(deps), preserve_all_data_layers=True, depsgraph=deps)
    bones = [b.name for b in rig.data.bones]
    col = {g.index: bones.index(g.name) for g in o.vertex_groups if g.name in bones}
    P = np.empty(len(me.vertices) * 3)
    me.vertices.foreach_get("co", P)
    W = np.zeros((len(me.vertices), len(bones)))
    for v in me.vertices:
        for g in v.groups:
            if g.group in col:
                W[v.index, col[g.group]] = g.weight
    me.calc_loop_triangles()
    F = np.empty(len(me.loop_triangles) * 3, int)
    me.loop_triangles.foreach_get("vertices", F)
    mesh = Mesh(P.reshape(-1, 3), F.reshape(-1, 3), W / W.sum(1, keepdims=True).clip(1e-9))
    head = {b.name: np.array(rig.matrix_world @ b.head_local) for b in rig.data.bones}
    for x in (body, o):
        bpy.data.objects.remove(x, do_unlink=True)
    bpy.context.view_layer.objects.active = rig
    rig.select_set(True)
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    rig.name = "Scheletro"
    return mesh, rig, bones, head


def averager(mesh):
    """Funzione che da' a ogni punto la media dei suoi vicini."""
    e = edges(mesh.F)
    a, b = np.concatenate([e[:, 0], e[:, 1]]), np.concatenate([e[:, 1], e[:, 0]])
    order = np.argsort(a, kind="stable")
    a, b = a[order], b[order]
    has, start, n = np.unique(a, return_index=True, return_counts=True)

    def mean(A):
        out = A.copy()
        out[has] = np.add.reduceat(A[b], start, axis=0) / n[:, None]
        return out

    return mean


def relax(mesh, rounds=40):
    """Sfuma i pesi lungo la superficie: senza, ascella e inguine si strappano a braccia o gambe alzate."""
    mean = averager(mesh)
    used = np.nonzero(mesh.W.any(0))[0]
    A = mesh.W[:, used]
    for _ in range(rounds):
        A = 0.4 * A + 0.6 * mean(A)
    mesh.W[:, used] = A / A.sum(1, keepdims=True)


def charts(P, H):
    zs = np.arange(0.86, 1.64, 0.02)
    ys = []
    for z in zs:
        q = P[(abs(P[:, 2] - z) < 0.012) & (abs(P[:, 0]) < 0.05)]
        ys.append((q[:, 1].min() + q[:, 1].max()) / 2 if len(q) else ys[-1])
    return {
        "busto": Trunk(zs, ys),
        "collo": Tube((0, 0.010, 1.465), (0, -0.040, 1.625), (0, -1, 0), (1, 0, 0)),
        "braccio": Tube(H["upperarm_l"], H["lowerarm_l"], (0, -1, 0), (1, 0, 0)),
        "avambraccio": Tube(H["lowerarm_l"], H["hand_l"], (0, -1, 0.3), (1, 0, 0)),
        "coscia": Tube(H["thigh_l"], H["calf_l"], (0, -1, 0), (1, 0, 0)),
        "gamba": Tube(H["calf_l"], H["foot_l"], (0, -1, 0), (1, 0, 0)),
    }


def even(mesh, rounds=70):
    """Toglie dalla pelle i rilievi piccoli senza rimpicciolirla (Taubin): restano solo le masse grandi."""
    mean = averager(mesh)
    P = mesh.P
    for i in range(rounds * 2):
        P = P + (mean(P) - P) * (0.55 if i % 2 == 0 else -0.565)
    mesh.P = P


def sculpt(mesh, maps):
    """Porta la pelle del lato sinistro sulle superfici disegnate in forms.py, sfumando vicino a spalle, anche e collo."""
    P = mesh.P
    at = {k: m.of(P) for k, m in maps.items()}
    x, z = P[:, 0], P[:, 2]
    arm, fore, thigh, calf, neck = (at[k] for k in ("braccio", "avambraccio", "coscia", "gamba", "collo"))
    free = np.where(arm[1] > -0.3, soft(arm[2], 0.070, 0.105), 1.0)
    share = {
        "busto": soft(z, 0.985, 1.07) * (1 - soft(z, 1.405, 1.475)) * free * (1 - soft(at["busto"][2], 0.20, 0.24)),
        "collo": soft(neck[1], 0.10, 0.50) * (1 - soft(neck[2], 0.095, 0.12)) * (z > 1.46),
        "braccio": soft(arm[1], 0.0, 0.22) * (1 - soft(arm[1], 0.86, 1.0)) * (1 - soft(arm[2], 0.085, 0.11)) * (x > 0.15),
        "avambraccio": soft(fore[1], -0.02, 0.14) * (1 - soft(fore[1], 1.0, 1.1)) * (1 - soft(fore[2], 0.080, 0.10)) * (x > 0.3),
        "coscia": soft(thigh[1], 0.10, 0.34) * (1 - soft(thigh[1], 0.90, 1.02)) * soft(x, 0.004, 0.04) * (thigh[2] < 0.17),
        "gamba": soft(calf[1], -0.02, 0.14) * (1 - soft(calf[1], 0.95, 1.06)) * (calf[2] < 0.14) * (x > 0.05),
    }
    total = np.maximum(sum(share.values()), 1.0)
    move = np.zeros_like(P)
    for k, w in share.items():
        n = w > 0
        g, q, _ = (v[n] for v in at[k])
        move[n] += (maps[k].at(g, q, radius(k, g, q)) - P[n]) * (w[n] / total[n])[:, None]
    mesh.P = P + move
    mesh.P[np.abs(x) < 2e-4, 0] = 0


NAMES = list(MUSCLES) + list(SHELLS)
FLUSH = {i for i, r in enumerate(REGIONS.values()) if r[1] == "NERO"}  # gusci a filo della tuta
HOME = {m: i for i, r in enumerate(REGIONS.values()) for m in r[3]}


def measure(P, maps):
    """Distanze dal bordo di ogni guscio (S) e di ogni pezzo dentro il suo guscio (D); -1 dove e' lontano."""
    at = {k: m.of(P) for k, m in maps.items()}
    arm = at["braccio"][2]
    gate = {
        "collo": 0.080 - at["collo"][2],
        "busto": np.minimum(np.maximum(arm - 0.074, (-0.02 - at["braccio"][1]) * maps["braccio"].len), 0.245 - P[:, 0]),
        "braccio": 0.088 - arm, "avambraccio": np.minimum(0.075 - at["avambraccio"][2], P[:, 0] - 0.30),
        "coscia": 0.135 - at["coscia"][2], "gamba": 0.12 - at["gamba"][2],
    }
    S, D = np.full((len(P), len(REGIONS)), -1.0), np.full((len(P), len(NAMES)), -1.0)

    def far(where, line, near, pad):
        """Distanza dal contorno, calcolata solo per i punti nei dintorni."""
        g, q, r = at[where]
        line = np.asarray(line, float)
        c, m = line[:, 0].mean(), maps[where].len
        g = (g - c + 180) % 360 - 180 + c
        p = pad / m
        side = np.degrees(pad / r.clip(0.02))
        k = np.nonzero(near & (q > line[:, 1].min() - p) & (q < line[:, 1].max() + p) & (g > line[:, 0].min() - side) & (g < line[:, 0].max() + side))[0]
        return k, inside(smooth(line), g[k], q[k], r[k], m)

    for i, (where, _, line, members) in enumerate(REGIONS.values()):
        k, d = far(where, line, gate[where] > -0.012, 0.012)
        d = np.minimum(d, gate[where][k])
        if members == ["GRANDE_GLUTEO"]:
            d = np.minimum(d, at[where][2][k] - 0.045)
        S[k, i] = d
        for n in members:
            j = NAMES.index(n)
            c = k[d > -0.010]
            near = np.zeros(len(P), bool)
            near[c] = True
            k2, d2 = far(where, (MUSCLES | SHELLS)[n][2], near, 0.5)
            D[k2, j] = d2
    return S, D


def distances(P, maps):
    """Per ogni punto il pezzo a cui appartiene e la distanza dal suo bordo (negativa nelle fughe)."""
    return resolve(P, *measure(P, maps))[:2]


def resolve(P, S, D):
    row = np.arange(len(P))
    r = S.argmax(1)
    top = np.partition(S, -2, axis=1)[:, -2:]
    edge = np.minimum(top[:, 1], (top[:, 1] - top[:, 0]) / 2) - GAP
    mine = np.array([[HOME[n] == i for n in NAMES] for i in range(len(REGIONS))])[r]
    M = np.where(mine, D, -9.0)
    owner = M.argmax(1)
    two = np.partition(M, -2, axis=1)[:, -2:]
    seam = np.where(two[:, 0] > -2, (two[:, 1] - two[:, 0]) / 2, 1.0) - SEAM
    seam = np.where(r < 2, np.minimum(seam, P[:, 0] - SEAM), seam)  # torace e addome: una fuga anche in mezzo
    return np.where(S[row, r] > -0.5, np.minimum(edge, seam), -1.0), owner, r, edge


def divide(mesh, maps):
    """Mette una fila di punti in mezzo a ogni fuga: le due piastre ai lati si possono poi tagliare anche se la fuga e' stretta."""
    S, D = measure(mesh.P, maps)
    d, owner, r, _ = resolve(mesh.P, S, D)
    e = edges(mesh.F)
    a, b = e[:, 0], e[:, 1]
    k = (owner[a] != owner[b]) & (d[a] > -0.006) & (d[b] > -0.006)
    a, b = a[k], b[k]
    same = r[a] == r[b]
    ga = np.where(same, D[a, owner[a]] - D[a, owner[b]], S[a, r[a]] - S[a, r[b]])
    gb = np.where(same, D[b, owner[a]] - D[b, owner[b]], S[b, r[a]] - S[b, r[b]])
    k = (ga > 0) & (gb < 0)
    a, b, t = a[k], b[k], (ga / np.where(k, ga - gb, 1))[k]
    mesh = Mesh(mesh.P.copy(), mesh.F, mesh.W)
    old = mesh.P.copy()
    moved = np.zeros(len(old), bool)
    for v, w, near in ((a, b, t), (b, a, 1 - t)):
        n = (near < 0.2) & (old[v, 0] != 0)
        v, w, q = v[n], w[n], near[n]
        order = np.argsort(-q)
        mesh.P[v[order]] = (old[v] + (old[w] - old[v]) * q[:, None])[order]
        moved[v] = True
    k = ~moved[a] & ~moved[b]
    return add_points(mesh, a[k], b[k], t[k])


def retriangulate(F, busy, key):
    """Rifa' i triangoli con un punto nuovo su uno o piu' lati. key: (indice, indice) -> punto."""
    out = []
    for f in F[busy].tolist():
        m = [key.get((min(f[i], f[(i + 1) % 3]), max(f[i], f[(i + 1) % 3]))) for i in range(3)]
        c = [i for i in range(3) if m[i] is not None]
        if not c:
            out.append(f)
        elif len(c) == 1:
            i = c[0]
            out += [[f[i], m[i], f[(i + 2) % 3]], [m[i], f[(i + 1) % 3], f[(i + 2) % 3]]]
        elif len(c) == 2:
            i = next(i for i in range(3) if m[i] is None)  # lato intero: il vertice opposto resta da solo
            p, q, r = f[i], f[(i + 1) % 3], f[(i + 2) % 3]
            mq, mr = m[(i + 1) % 3], m[(i + 2) % 3]
            out += [[p, q, mq], [p, mq, mr], [mr, mq, r]]
        else:
            out += [[f[0], m[0], m[2]], [m[0], f[1], m[1]], [m[2], m[1], f[2]], [m[0], m[1], m[2]]]
    return np.concatenate([F[~busy], np.array(out, int).reshape(-1, 3)])


def edges(F):
    return np.unique(np.sort(np.concatenate([F[:, [0, 1]], F[:, [1, 2]], F[:, [2, 0]]]), axis=1), axis=0)


def add_points(mesh, a, b, t):
    """Aggiunge un punto su ogni lato a-b, a distanza t da a."""
    n = len(mesh.P)
    mix = lambda A: np.concatenate([A, A[a] + (A[b] - A[a]) * t[:, None]])  # noqa: E731
    P, W = mix(mesh.P), mix(mesh.W)
    hit = np.zeros(n, bool)
    hit[a] = hit[b] = True
    key = {(i, j): n + k for k, (i, j) in enumerate(zip(a.tolist(), b.tolist()))}
    return Mesh(P, retriangulate(mesh.F, hit[mesh.F].any(1), key), W)


def refine(mesh, measure, near, longest, rounds=3):
    """Infittisce la maglia vicino ai bordi, dove servono curve pulite."""
    for _ in range(rounds):
        d = np.abs(measure(mesh.P))
        e = edges(mesh.F)
        length = np.linalg.norm(mesh.P[e[:, 0]] - mesh.P[e[:, 1]], axis=1)
        k = (np.minimum(d[e[:, 0]], d[e[:, 1]]) < near) & (length > longest)
        if not k.any():
            break
        mesh = add_points(mesh, e[k, 0], e[k, 1], np.full(k.sum(), 0.5))
    return mesh


def cut(mesh, d, owner, level):
    """Taglia i triangoli lungo la linea d = level. I punti appena dentro la linea ci vengono spostati sopra; quelli fuori mai: segnano il centro delle fughe."""
    mesh = Mesh(mesh.P.copy(), mesh.F, mesh.W)
    d, owner = d.copy(), owner.copy()
    e = edges(mesh.F)
    a, b = e[:, 0], e[:, 1]
    x = (d[a] - level) * (d[b] - level) < 0
    a, b = a[x], b[x]
    t = (level - d[a]) / (d[b] - d[a])
    old = mesh.P.copy()
    flat = old[:, 0] == 0  # i punti sulla linea di mezzo ci restano
    for v, w, near in ((a, b, t), (b, a, 1 - t)):
        k = (near < np.where(d[v] > level, 0.25, 0.5)) & (d[v] > level * 0.4) & (~flat[v] | flat[w])
        v, w, q = v[k], w[k], near[k]
        order = np.argsort(-q)  # vince lo spostamento piu' piccolo
        mesh.P[v[order]] = (old[v] + (old[w] - old[v]) * q[:, None])[order]
        d[v] = level
    x = (d[a] - level) * (d[b] - level) < 0
    a, b = a[x], b[x]
    t = (level - d[a]) / (d[b] - d[a])
    owner = np.concatenate([owner, np.where(d[a] > d[b], owner[a], owner[b])])
    d = np.concatenate([d, np.full(len(a), level)])
    return add_points(mesh, a, b, t), d, owner


def keep_side(mesh, d):
    """Taglia netto lungo d = 0 e tiene la parte positiva."""
    mesh, d, _ = cut(mesh, d, np.zeros(len(d), int), 0.0)
    return mesh.pick(d[mesh.F].mean(1) > 0)[0]


def fibres(name, P, maps, skin):
    """Coordinate della trama: la prima attraversa le fibre, la seconda le segue. Un'unita' vale quattro fasci."""
    where, _, line = MUSCLES[name]
    c, qc = np.mean([x for x, _ in line]), np.mean([y for _, y in line])
    g, q, r = maps[where].of(P)
    k = math.radians(1) * np.median(r)
    flat = lambda p: np.array(((p[0] - c) * k, (p[1] - qc) * maps[where].len))  # noqa: E731
    x = np.stack((((g - c + 180) % 360 - 180) * k, (q - qc) * maps[where].len), 1)
    kind, *pts = FIBRE.get(name, LUNGO)
    if name in FIBRE:
        # Si guarda la piastra di fronte: le linee restano dritte anche dove la superficie curva.
        gs, qs, rs = maps[where].of(skin)
        near = lambda p: skin[np.argmin(np.hypot(((gs - p[0] + 180) % 360 - 180) * math.radians(1) * rs.clip(0.02), (qs - p[1]) * maps[where].len) + 9 * (rs > 0.24))]  # noqa: E731
        m = P.mean(0)
        axes = np.linalg.svd(P - m, full_matrices=False)[2][:2]
        x = (P - m) @ axes.T
        flat = lambda p: axes @ (near(p) - m)  # noqa: E731
    if kind == "a":
        v = x - flat(pts[0])
        far = np.hypot(v[:, 0], v[:, 1])
        m = v.mean(0)
        turn = np.arctan2(m[0] * v[:, 1] - m[1] * v[:, 0], v @ m)
        return np.stack((turn * np.median(far), far), 1) / FIBRE_TILE
    d = unit(flat(pts[1]) - flat(pts[0])) if name in FIBRE else np.array((0, 1.0))
    return np.stack((x @ (d[1], -d[0]), x @ d), 1) / FIBRE_TILE


def lip(part, N, depth, d):
    """Da' spessore al guscio: dal bordo la superficie rientra verso la tuta. Lo smusso prende luce, il resto resta liscio."""
    e = np.concatenate([part.F[:, [0, 1]], part.F[:, [1, 2]], part.F[:, [2, 0]]])
    _, inv, n = np.unique(np.sort(e, axis=1), axis=0, return_inverse=True, return_counts=True)
    e = e[n[inv.ravel()] == 1]
    e = e[(part.P[e][:, :, 0] != 0).any(1)]
    v, inv = np.unique(e, return_inverse=True)
    e2 = inv.reshape(-1, 2) + len(part.P)
    P = np.concatenate([part.P, part.P[v] - N[v] * depth[v, None]])
    F = np.concatenate([part.F, np.stack((e[:, 1], e[:, 0], e2[:, 0]), 1), np.stack((e[:, 1], e2[:, 0], e2[:, 1]), 1)])
    out = Mesh(P, F, np.concatenate([part.W, part.W[v]]), np.concatenate([part.U, part.U[v]]))
    out.N = out.normals()
    top = d >= BEVEL * 0.99
    out.N[:len(top)][top] = N[top]
    return out


def lining(mesh, maps):
    """La fodera del tronco: uno strato scuro intero, 7 mm sotto la pelle. Senza, dalle fughe si vedrebbero da dentro le piastre accese dall'altra parte."""
    P = mesh.P
    near = (P[:, 2] > 0.80) & (P[:, 2] < 1.44) & (P[:, 0] < 0.20) & ((maps["braccio"].of(P)[2] > 0.09) | (P[:, 0] < 0.13))
    N = mesh.normals()
    N[P[:, 0] == 0, 0] = 0
    part, used = mesh.pick(near[mesh.F].all(1))
    part.P = part.P - N[used] * 0.007
    part.U, part.N = np.zeros((len(used), 2)), N[used]
    return part


def body(mesh, H, bones):
    """Dal corpo intero al lato sinistro diviso in piastre e tuta. Restituisce [(materiale, Mesh)]."""
    even(mesh)
    maps = charts(mesh.P, H)
    # Dove i triangoli attraversano la mezzeria si tagliano: scartarli lascerebbe un'apertura.
    mesh.P[np.abs(mesh.P[:, 0]) < 1e-3, 0] = 0
    mesh = keep_side(mesh, mesh.P[:, 0])
    head = mesh.W[:, bones.index("head")]
    drop = (mesh.P[:, 2] > 1.68) | ((head > 0.6) & (mesh.P[:, 1] < -0.105)) | (mesh.P[:, 2] < 0.06) | (maps["avambraccio"].of(mesh.P)[1] > 1.05) & (mesh.P[:, 0] > 0.3)
    mesh, _ = mesh.pick(~drop[mesh.F].any(1))
    sculpt(mesh, maps)
    skin = mesh.P.copy()
    mesh = keep_side(mesh, mesh.P[:, 2] - 0.085)
    # Sotto il mento la pelle non serve: il collo del robot sale diritto nella testa.
    mesh = keep_side(mesh, (1.600 + 0.55 * (mesh.P[:, 1] + 0.045) - mesh.P[:, 2]) * 0.88)
    core = lining(mesh, maps)
    fore = maps["avambraccio"].of(mesh.P)[1]
    mesh = keep_side(mesh, np.where(mesh.P[:, 0] > 0.3, 0.985 - fore, 1.0))
    mesh = refine(mesh, lambda P: distances(P, maps)[0], 0.0060, 0.0062, 4)
    mesh = divide(mesh, maps)
    d, owner = distances(mesh.P, maps)
    for level in (0.0, BEVEL):
        mesh, d, owner = cut(mesh, d, owner, level)
    N = mesh.normals()
    N[mesh.P[:, 0] == 0, 0] = 0  # a meta' corpo le due parti devono combaciare
    mid = d[mesh.F].mean(1)
    out = spine(mesh, bones) + [("TUTA", core)]
    # Tuta: dove il corpo si piega diventa un soffietto a coste.
    arm, fore, thigh, calf, trunk = (maps[k].of(mesh.P) for k in ("braccio", "avambraccio", "coscia", "gamba", "busto"))
    x, z = mesh.P[:, 0], mesh.P[:, 2]
    on_fore = (x > 0.3) & (fore[1] > 0)
    on_arm = ~on_fore & (arm[2] < 0.085) & (arm[1] > 0.02)
    on_leg = z < 0.90
    U = np.stack((np.radians(trunk[0]) * 0.13, z), 1)
    for k, m, name, r in ((on_arm, arm, "braccio", 0.048), (on_fore, fore, "avambraccio", 0.038), (on_leg, thigh, "coscia", 0.075), (z < H["calf_l"][2], calf, "gamba", 0.052)):
        U[k] = np.stack((np.radians(m[0]) * r, m[1] * maps[name].len), 1)[k]
    bend = (on_arm & (arm[1] > 0.76)) | (on_fore & ((fore[1] < 0.24) | (fore[1] > 0.88))) | (on_leg & (z < 0.60) & (z > 0.46)) | (z < 0.150)
    mesh.U = U
    soft_part = bend[mesh.F].mean(1) > 0.5
    # Davanti al ginocchio e dietro il gomito la tuta rientra: li' ruota la calotta del giunto.
    sink = 0.0022 + 0.013 * (1 - soft(np.linalg.norm(mesh.P - H["calf_l"], axis=1), 0.058, 0.090)) * soft(np.cos(np.radians(thigh[0])), 0.0, 0.5)
    sink = sink + 0.010 * (1 - soft(np.linalg.norm(mesh.P - H["lowerarm_l"], axis=1), 0.042, 0.068)) * soft(-np.cos(np.radians(arm[0])), 0.0, 0.5)
    for name, k, size in (("TUTA", (mid <= 0) & ~soft_part, 0.016), ("SOFFIETTO", (mid <= 0) & soft_part, 0.018)):
        part, used = mesh.pick(k)
        part.P, part.U = part.P - N[used] * sink[used, None], U[used] / size
        part.N = N[used]
        out.append((name, part))
    rise = np.interp(d, [0, BEVEL], [RISE - 0.0015, RISE])
    black = np.array([HOME[n] in FLUSH for n in NAMES])[owner]
    rise = np.where(black, rise - RISE + 0.0004, rise)
    top = np.where((d[mesh.F] > 0).any(1), np.take_along_axis(owner[mesh.F], d[mesh.F].argmax(1)[:, None], 1)[:, 0], -1)
    for i, n in enumerate(NAMES):
        k = (mid > 0) & (top == i)
        if not k.any():
            print("PIASTRA VUOTA", n)
            continue
        part, used = mesh.pick(k)
        if n in MUSCLES:
            part.U = fibres(n, part.P, maps, skin)
        part.P = part.P + N[used] * rise[used, None]
        bone = (MUSCLES | SHELLS)[n][1]
        if bone:
            part.W = np.zeros_like(part.W)
            part.W[:, bones.index(bone)] = 1
        out.append((n, lip(part, N[used], (rise + sink)[used] * 0.96, d[used])))
    return out


def plate(mesh, measure, lift, thick=0.004):
    """Taglia una superficie lungo measure = 0 e le da' bordo smussato e spessore."""
    m = refine(mesh, measure, 0.0060, 0.0062, 2)
    d, own = measure(m.P), np.zeros(len(m.P), int)
    for level in (0.0, BEVEL):
        m, d, own = cut(m, d, own, level)
    N = m.normals()
    N[m.P[:, 0] == 0, 0] = 0
    part, used = m.pick(d[m.F].mean(1) > 0)
    part.P = part.P + (N * np.interp(d, [0, BEVEL], [lift - 0.0015, lift])[:, None])[used]
    return lip(part, N[used], np.full(len(used), thick), d[used])


def grid(P, nu, nv, bone, bones):
    """Superficie da una griglia di punti (nv + 1 righe di nu + 1), tutta legata a un osso."""
    w = nu + 1
    i, j = (x.ravel() for x in np.meshgrid(np.arange(nv), np.arange(nu), indexing="ij"))
    p, q, r, t = i * w + j, i * w + j + 1, (i + 1) * w + j, (i + 1) * w + j + 1
    W = np.zeros((len(P), len(bones)))
    W[:, bones.index(bone)] = 1
    return Mesh(P, np.concatenate([np.stack((p, r, t), 1), np.stack((p, t, q), 1)]), W)


def joint(center, axis, front, up, size, half, span, bone, bones):
    """Calotta di un giunto a cerniera: un barilotto attorno all'asse, che ruota sotto il guscio vicino senza aprire fughe."""
    axis = unit(axis)
    front = unit(front - axis * np.dot(front, axis))
    up = np.cross(axis, front) * np.sign(np.dot(np.cross(axis, front), up))
    a, s = np.meshgrid(np.linspace(math.radians(span[0] - 12), math.radians(span[1] + 12), 61), np.linspace(-1.15, 1.15, 41))
    a, s = a.ravel(), s.ravel()
    r = size * (1 - 0.20 * np.abs(s) ** 2.6)
    P = center + np.outer(np.cos(a) * r, front) + np.outer(np.sin(a) * r, up) + np.outer(s * half, axis)
    m = grid(P, 60, 40, bone, bones)
    if np.einsum("ij,ij->i", m.normals(), P - center).sum() < 0:
        m.F = m.F[:, ::-1]
    lo, hi, k = math.radians(span[0]) * size, math.radians(span[1]) * size, half * 0.50

    def measure(P):
        v = P - center
        y = np.arctan2(v @ up, v @ front) * size
        q = np.stack((np.abs(v @ axis) - (half - k), np.abs(y - (lo + hi) / 2) - ((hi - lo) / 2 - k)), 1)
        return k - np.hypot(*q.clip(0).T) - np.minimum(q.max(1), 0)

    return plate(m, measure, 0.0, 0.003)


# ---- Pezzi modellati: sezioni arrotondate lungo un asse
def joints(H, bones):
    """Calotte di ginocchio e gomito e perni sui lati."""
    out = []
    knee, elbow = H["calf_l"], H["lowerarm_l"]
    thigh = unit(H["thigh_l"] - knee)
    side = unit(np.cross(thigh, (0, 1.0, 0)))
    out.append(("GUSCIO", joint(knee, side, np.array((0, -1.0, 0)), thigh, 0.0575, 0.0470, (-58, 88), "calf_l", bones)))
    # Perni del ginocchio: un disco per lato, fermo con la coscia.
    for sign in (-1, 1):
        o = knee + side * sign * 0.0465
        out.append(("GIUNTO", loft([(o - side * sign * 0.010, 0.024, 0.024), (o + side * sign * 0.0035, 0.024, 0.024)], side * sign, thigh, "thigh_l", bones, 40, 2.0, 3, 0.0016)))
        out.append(("GIUNTO", loft([(o, 0.0125, 0.0125), (o + side * sign * 0.0060, 0.0125, 0.0125)], side * sign, thigh, "thigh_l", bones, 6, 2.0, 2, 0.0010)))
    upper, fore = unit(H["upperarm_l"] - elbow), unit(H["hand_l"] - elbow)
    hinge = unit(np.cross(upper, fore))
    back = -unit(upper + fore)
    out.append(("GUSCIO", joint(elbow, hinge, back, upper, 0.0375, 0.0270, (-42, 78), "lowerarm_l", bones)))
    return out


def loft(rings, axis, up, bone, bones, sides=20, power=2.6, caps=4, tip=None):
    """Solido lungo [axis]. rings: (centro, mezza larghezza, mezza altezza); le punte sono arrotondate con raggio [tip]."""
    axis, up = unit(axis), np.asarray(up, float)
    up = unit(up - axis * up.dot(axis))
    side = np.cross(up, axis)
    a = np.arange(sides) / sides * 2 * math.pi
    c, s = np.cos(a), np.sin(a)
    sx, sy = np.sign(c) * np.abs(c) ** (2 / power), np.sign(s) * np.abs(s) ** (2 / power)
    rows = []

    def ring(center, w, h):
        rows.append(np.asarray(center) + np.outer(sx * w, side) + np.outer(sy * h, up))

    (c0, w0, h0), (c1, w1, h1) = rings[0], rings[-1]
    r0, r1 = tip or min(w0, h0) * 0.55, tip or min(w1, h1) * 0.55
    for i in range(caps):
        t = math.pi / 2 * i / caps
        ring(np.asarray(c0) - axis * r0 * math.cos(t), w0 - r0 + r0 * math.sin(t), h0 - r0 + r0 * math.sin(t))
    for c_, w, h in rings:
        ring(c_, w, h)
    for i in range(caps - 1, -1, -1):
        t = math.pi / 2 * i / caps
        ring(np.asarray(c1) + axis * r1 * math.cos(t), w1 - r1 + r1 * math.sin(t), h1 - r1 + r1 * math.sin(t))
    return tube(rows, bone, bones)


def tube(rows, bone, bones):
    """Solido chiuso da una fila di anelli con lo stesso numero di punti."""
    n, sides = len(rows), len(rows[0])
    P = np.concatenate(rows + [rows[0].mean(0)[None], rows[-1].mean(0)[None]])
    F = []
    for i in range(n - 1):
        for j in range(sides):
            k = (j + 1) % sides
            p, q, r, t = i * sides + j, i * sides + k, (i + 1) * sides + j, (i + 1) * sides + k
            F += [[p, q, t], [p, t, r]]
    for j in range(sides):
        k = (j + 1) % sides
        F += [[n * sides, k, j], [n * sides + 1, (n - 1) * sides + j, (n - 1) * sides + k]]
    mesh = Mesh(P, F, np.zeros((len(P), len(bones))))
    mesh.W[:, bones.index(bone)] = 1
    out = np.einsum("ij,ij->i", mesh.normals(), P - P.mean(0)).sum()
    if out < 0:
        mesh.F = mesh.F[:, ::-1]
    return mesh


# Mano adulta, in millimetri dal polso: lungo le dita, verso il pollice, verso il palmo. Poi lunghezza delle falangi e raggi.
FINGERS = {
    "index": ((93, 26, 0), (45, 27, 22), (9.0, 8.3, 7.5)),
    "middle": ((96, 6, -1), (50, 31, 23), (9.3, 8.6, 7.7)),
    "ring": ((90, -14, 0), (46, 29, 23), (8.8, 8.1, 7.3)),
    "pinky": ((81, -32, 2), (36, 21, 20), (7.8, 7.1, 6.5)),
}
THUMB = ((24, 24, 7), (45, 33, 27), (11.5, 10.0, 9.2), (0.72, 0.66, 0.20))


def hand_axes(H):
    f = unit(H["hand_l"] - H["lowerarm_l"])
    across = H["index_01_l"] - H["pinky_01_l"]
    s = unit(across - f * across.dot(f))
    palm = np.cross(f, s)
    old = np.cross(H["middle_01_l"] - H["hand_l"], H["pinky_01_l"] - H["index_01_l"])
    return f, s, palm if palm.dot(old) * -1 > 0 else -palm


def finger_joints(H):
    """Posizione di ogni nocca a mano aperta e dritta, dita unite."""
    f, s, n = hand_axes(H)
    o = H["hand_l"]
    at = lambda v: o + (f * v[0] + s * v[1] + n * v[2]) / 1000  # noqa: E731
    out = {}
    for name, (base, lengths, _) in FINGERS.items():
        p = at(base)
        for i, length in enumerate(lengths):
            out[f"{name}_0{i + 1}_l"] = (p, p + f * length / 1000)
            p = p + f * length / 1000
    d = unit(f * THUMB[3][0] + s * THUMB[3][1] + n * THUMB[3][2])
    p = at(THUMB[0])
    for i, length in enumerate(THUMB[1]):
        out[f"thumb_0{i + 1}_l"] = (p, p + d * length / 1000)
        p = p + d * length / 1000
    return out


def hand(H, bones):
    f, s, n = hand_axes(H)
    o = H["hand_l"]
    at = lambda a, b, c: o + (f * a + s * b + n * c) / 1000  # noqa: E731
    mm = lambda *v: tuple(x / 1000 for x in v)  # noqa: E731
    parts = []
    # Palmo scuro, dorso e base del pollice in guscio.
    parts.append(("GIUNTO", loft([(at(4, 0, 0), *mm(26, 17)), (at(30, 0, 1), *mm(34, 15)), (at(62, -1, 1), *mm(39, 13.5)), (at(84, -2, 1), *mm(39, 11))], f, n, "hand_l", bones, 28)))
    parts.append(("GUSCIO_SCURO", loft([(at(16, 0, -7), *mm(26, 11)), (at(46, 0, -6), *mm(35, 11)), (at(78, -2, -5), *mm(38.5, 9.5))], f, n, "hand_l", bones, 28, 3.2)))
    for a, b, w, z in ((26, -17, 17, 14.5), (70, -2, 36, 12.0)):  # sotto il mignolo e alla base delle dita
        parts.append(("GOMMA", loft([(at(a, b, z * 0.62), *mm(w, 8)), (at(a + 14, b, z * 0.62), *mm(w, 8))], f, n, "hand_l", bones, 32, 3.0, 5)))
    # Dischi delle nocche sul dorso.
    for (kx, ky, _), _, (kr, *_) in FINGERS.values():
        parts.append(("GIUNTO", loft([(at(kx - 4, ky, -7.0), *mm(kr * 0.62, kr * 0.62)), (at(kx - 4, ky, -9.4), *mm(kr * 0.60, kr * 0.60))], -n, f, "hand_l", bones, 24, 2.0, 3, 0.0012)))
    for name, (_, lengths, radii) in FINGERS.items():
        J = finger_joints(H)
        for i in range(3):
            b = f"{name}_0{i + 1}_l"
            p, q = J[b]
            r, end = radii[i] / 1000, (radii[i + 1] if i < 2 else radii[i] * 0.86) / 1000
            parts.append(("GIUNTO", loft([(p - s * r * 0.50, r * 0.93, r * 0.93), (p + s * r * 0.50, r * 0.93, r * 0.93)], s, n, b, bones, 20, 2.0, 4)))
            a, z = 0.20, 0.86 if i < 2 else 0.80
            at2 = lambda t: p + (q - p) * t  # noqa: E731, B023
            parts.append(("GUSCIO", loft([(at2(a), r * 0.98, r * 0.98), (at2(0.5), r * 0.95, r * 0.93), (at2(z), end * 1.0, end * 0.96)], q - p, n, b, bones, 20, 2.5, 4)))
            # Cuscinetto di gomma sul lato del palmo: si vede cosa tocca e cosa stringe.
            c0, c1 = at2(0.30) + n * r * 0.55, at2(z - 0.08) + n * end * 0.55
            parts.append(("GOMMA", loft([(c0, r * 0.62, r * 0.55), (c1, end * 0.62, end * 0.55)], q - p, n, b, bones, 20, 2.6, 4)))
    J = finger_joints(H)
    for i in range(3):
        b = f"thumb_0{i + 1}_l"
        p, q = J[b]
        d = unit(q - p)
        w = unit(np.cross(d, n))
        r, end = THUMB[2][i] / 1000, (THUMB[2][i + 1] if i < 2 else THUMB[2][i] * 0.88) / 1000
        parts.append(("GIUNTO", loft([(p - w * r * 0.50, r * 0.95, r * 0.95), (p + w * r * 0.50, r * 0.95, r * 0.95)], w, n, b, bones, 20, 2.0, 4)))
        at2 = lambda t: p + (q - p) * t  # noqa: E731, B023
        parts.append(("GUSCIO", loft([(at2(0.18), r * 1.02, r), (at2(0.5), r, r * 0.95), (at2(0.86 if i < 2 else 0.78), end * 1.04, end * 0.92)], d, n, b, bones, 20, 2.4, 4)))
        if i:
            c0, c1 = at2(0.30) + n * r * 0.55, at2(0.70) + n * end * 0.55
            parts.append(("GOMMA", loft([(c0, r * 0.66, r * 0.52), (c1, end * 0.66, end * 0.50)], d, n, b, bones, 20, 2.6, 4)))
    # Snodo del polso fra avambraccio e mano.
    parts.append(("GIUNTO", loft([(at(-14, 0, 0), *mm(22.5, 21)), (at(8, 0, 0), *mm(24, 17))], f, n, "hand_l", bones, 28, 2.2, 4)))
    return parts


def melt(solids, voxel, rounds, name):
    """Fonde piu' solidi in una pelle sola, con raccordi morbidi dove si incontrano. Restituisce punti e triangoli."""
    P = np.concatenate([m.P for m in solids])
    F = np.concatenate([m.F + sum(len(k.P) for k in solids[:i]) for i, m in enumerate(solids)])
    me = bpy.data.meshes.new(name)
    me.from_pydata(P.tolist(), [], F.tolist())
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    r = o.modifiers.new("Fusione", "REMESH")
    r.mode, r.voxel_size, r.adaptivity = "VOXEL", voxel, 0.0
    m = o.modifiers.new("Liscio", "SMOOTH")
    m.factor, m.iterations = 0.5, rounds
    o.modifiers.new("Triangoli", "TRIANGULATE")
    e = o.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh()
    P = np.array([v.co for v in e.vertices])
    F = np.array([t.vertices for t in e.polygons])
    bpy.data.objects.remove(o, do_unlink=True)
    return P, F


def foot(H, bones):
    """Stivaletto scuro in un pezzo solo, che piega alla base delle dita. La pianta poggia a z = 0."""
    x0, y0, _ = H["foot_l"]
    fwd, up = np.array((0, -1.0, 0)), np.array((0, 0, 1.0))
    keys = np.array([  # avanti dalla caviglia, spostamento di lato, mezza larghezza, altezza
        (-0.060, 0.000, 0.031, 0.058), (-0.030, 0.000, 0.035, 0.072), (0.000, 0.000, 0.037, 0.076), (0.035, 0.001, 0.040, 0.074), (0.070, 0.003, 0.0445, 0.063),
        (0.105, 0.005, 0.048, 0.051), (0.140, 0.005, 0.0485, 0.045), (0.175, 0.001, 0.046, 0.041), (0.206, -0.004, 0.042, 0.037)])
    a = np.arange(48) / 48 * 2 * math.pi
    c, n = np.cos(a), np.sin(a)
    sx = np.sign(c) * np.abs(c) ** (2 / 2.9)
    rows = []
    for t in np.sin(np.linspace(-1, 1, 71) * math.pi / 2):
        y = 0.073 + t * 0.133
        dx, w, h = (np.interp(y, keys[:, 0], keys[:, i]) for i in (1, 2, 3))
        end = math.sqrt(max(1 - ((max(y - 0.146, 0) / 0.0605) ** 2), 0)) * math.sqrt(max(1 - ((max(-0.026 - y, 0) / 0.0345) ** 2), 0))
        w, h = w * max(end, 0.02), h * (0.45 + 0.55 * end)
        sole = 0.018
        z = np.where(n > 0, sole + (h - sole) * np.abs(n) ** (2 / 2.2), sole - sole * np.abs(n) ** (2 / 5.0))
        rows.append(np.stack((x0 + dx + sx * w, np.full(48, y0 - y), z), 1))
    shoe = tube(rows, "foot_l", bones)
    shaft = loft([((x0, y0 - 0.012, 0.030), 0.034, 0.050), ((x0, y0 - 0.006, 0.060), 0.036, 0.0475), ((x0, y0 - 0.002, 0.090), 0.0375, 0.0445), ((x0, y0, 0.130), 0.0395, 0.0450)], up, fwd, "foot_l", bones, 64, 2.1, 3, 0.002)
    P, F = melt([shoe, shaft], 0.0034, 6, "Stivale")
    P[:, 2] = np.maximum(P[:, 2], 0)
    W = np.zeros((len(P), len(bones)))
    toe = soft(y0 - P[:, 1], 0.118, 0.158)
    W[:, bones.index("ball_l")], W[:, bones.index("foot_l")] = toe, 1 - toe
    m = Mesh(P, F, W)
    if np.einsum("ij,ij->i", m.normals(), P - P.mean(0)).sum() < 0:
        m.F = m.F[:, ::-1]
    collar = lambda P: 0.112 + 0.10 * (P[:, 1] - y0) - P[:, 2]  # noqa: E731
    seam = lambda P: P[:, 2] - 0.0175  # noqa: E731
    # Tomaia, fascia che piega sotto le dita, puntale e suola.
    ahead = lambda P: y0 - P[:, 1] + 0.10 * (P[:, 0] - x0)  # noqa: E731
    out = [
        ("GUSCIO_SCURO", plate(m, lambda P: np.minimum.reduce([collar(P), seam(P) - SEAM, 0.116 - ahead(P)]), 0.0, 0.004)),
        ("GUSCIO_SCURO", plate(m, lambda P: np.minimum(seam(P) - SEAM, ahead(P) - 0.148), 0.0, 0.004)),
        ("GOMMA", plate(m, lambda P: -seam(P) - SEAM, 0.0012, 0.004)),
    ]
    band = plate(m, lambda P: np.minimum(seam(P), 0.024 - np.abs(ahead(P) - 0.132)), -0.0012, 0.001)
    band.U = np.stack((band.P[:, 0], ahead(band.P) / 0.021), 1)
    out.append(("SOFFIETTO", band))
    out.append(("SOFFIETTO", loft([((x0, y0, 0.070), 0.029, 0.034), ((x0, y0, 0.100), 0.029, 0.034), ((x0, y0, 0.125), 0.0295, 0.035)], up, -fwd, "foot_l", bones, 48, 2.0, 3, 0.002)))
    return out


# Sezioni orizzontali della testa in millimetri, dal mento in su: quota, mezza larghezza, quanto sporge davanti e dietro, squadratura davanti.
HEAD = np.array([
    (0, 30, 72, -34, 2.4), (4, 43, 83, -18, 2.7), (11, 52, 88.5, 4, 3.0), (25, 58.5, 90.5, 30, 3.2), (46, 64, 91.5, 55, 3.3), (72, 68.5, 92, 74, 3.3), (102, 72, 92, 87, 3.2),
    (132, 73.5, 91, 95, 3.0), (160, 72.5, 87.5, 95, 2.8), (184, 67, 79, 86, 2.6), (204, 56.5, 64.5, 70, 2.4), (219, 41, 45, 49, 2.25), (228, 24, 26, 29, 2.1), (232, 7, 7, 9, 2.0)], float)


def helmet(H, bones):
    """Testa tutta nera: faccia lucida quasi piatta, guance con lo spigolo, mandibola che si stringe sul mento, nuca che rientra. Solo la meta' sinistra."""
    y0, z0 = H["head"][1] - 0.004, H["head"][2] - 0.074
    t = np.linspace(0, 1, 241)
    order = np.linspace(0, 1, len(HEAD))
    fine = np.stack([np.interp(t, order, c) for c in HEAD.T], 1)
    k = np.exp(-0.5 * (np.arange(-24, 25) / 8.5) ** 2)
    fine = np.stack([np.convolve(np.pad(c, 24, "reflect", reflect_type="odd"), k / k.sum(), "valid") for c in fine.T], 1)[::3]
    a = np.linspace(0, math.pi, 85)
    rows = []
    for q, w, front, back, power in fine:
        c, sn = np.cos(a), np.sin(a)  # 0 davanti, pi dietro
        # La sezione e' larga dove la testa e' larga: davanti squadrata, dietro tonda.
        p = np.where(c > 0, power, 2.15)
        r = (np.abs(c) ** p + np.abs(sn) ** p) ** (-1 / p)
        split = min(-front * 0.12, (back - front) / 2)  # il punto piu' largo sta poco davanti all'orecchio, sotto il mento a meta'
        y = np.where(c > 0, split - (front + split) * r * c, split - (back - split) * r * c)
        rows.append(np.stack((r * sn * w, y0 * 1000 + y, np.full(len(a), z0 * 1000 + q)), 1) / 1000)
    ends = [np.repeat(r.mean(0, keepdims=True) * (0, 1, 1), len(a), 0) for r in (rows[0], rows[-1])]
    rows = [ends[0], *rows, ends[1]]
    mesh = grid(np.concatenate(rows), len(a) - 1, len(rows) - 1, "head", bones)
    if np.einsum("ij,ij->i", mesh.normals(), mesh.P - mesh.P.mean(0)).sum() < 0:
        mesh.F = mesh.F[:, ::-1]
    mesh.P[np.abs(mesh.P[:, 0]) < 1e-5, 0] = 0
    # La visiera: uno scudo sulla faccia, dalla fronte al mento. Si misura guardando la testa di fronte.
    shield = smooth([(0, 209), (22, 207), (42, 198), (57, 180), (65, 154), (68, 124), (66.5, 92), (62.5, 58), (55.5, 27), (40, 10), (0, 4), (-40, 10), (-55.5, 27), (-62.5, 58), (-66.5, 92), (-68, 124), (-65, 154), (-57, 180), (-42, 198), (-22, 207)])

    shape = (len(rows), len(a))
    heights, depth = mesh.P[:, 2].reshape(shape)[:, 0], mesh.P[:, 1].reshape(shape)
    slope = np.abs(mesh.normals()[:, 1]).reshape(shape).clip(0.22)

    def face(P):
        x, z = P[:, 0] * 1000, (P[:, 2] - z0) * 1000
        d = inside(shield, x, z, np.full(len(P), 180 / math.pi), 1.0) / 1000
        # Sulle guance la superficie scappa indietro: la fuga deve restare sottile anche li'.
        row = np.clip(np.searchsorted(heights, P[:, 2]), 0, len(heights) - 1)
        col = np.abs(depth[row] - P[:, 1:2]).argmin(1)
        return np.where(P[:, 1] < y0 - 0.018, d / slope[row, col], -0.02)

    # Dietro la guancia una fuga separa la maschera dalla calotta.
    back = lambda P: (P[:, 1] - y0 - 0.012) * 0.96 + 0.28 * (P[:, 2] - z0 - 0.120)  # noqa: E731
    out = [
        ("VISIERA", plate(mesh, lambda P: face(P) - 0.0009, 0.0006, 0.004)),
        ("CALOTTA", plate(mesh, lambda P: np.minimum(-face(P) - 0.0009, -back(P) - SEAM * 0.8), 0.0, 0.004)),
        ("CALOTTA", plate(mesh, lambda P: back(P) - SEAM * 0.8, 0.0, 0.004)),
    ]
    # Uno strato scuro sotto le fughe, cosi' non si vede attraverso.
    under = Mesh(mesh.P - mesh.normals() * 0.0032, mesh.F, mesh.W)
    height = mesh.P[mesh.F][:, :, 2] - z0
    under, _ = under.pick(((height > 0.003) & (height < 0.229)).all(1))
    under.P[np.abs(under.P[:, 0]) < 1e-3, 0] = 0
    out.append(("NERO", under))
    # Il collo prosegue dentro la testa.
    neck = loft([((0, -0.0225, 1.530), 0.0440, 0.0435), ((0, -0.0290, 1.560), 0.0475, 0.0470), ((0, -0.040, 1.600), 0.0485, 0.0480), ((0, -0.046, 1.640), 0.049, 0.0485)], (0, -0.31, 1), (0, -1, 0), "head", bones, 64, 2.0, 2, 0.002)
    k = (neck.P[neck.F][:, :, 0] >= -1e-6).all(1)
    neck, _ = neck.pick(k)
    neck.P[np.abs(neck.P[:, 0]) < 1e-6, 0] = 0
    neck.U = np.stack((np.arctan2(neck.P[:, 0], -neck.P[:, 1]) * 0.13, neck.P[:, 2]), 1)
    out.append(("TUTA", neck))
    return out


def spine(mesh, bones):
    """Le vertebre: una fila di segmenti nella fuga in mezzo alla schiena, ognuno legato alla pelle sotto."""
    out = []
    mid = np.nonzero((np.abs(mesh.P[:, 0]) < 1e-4) & (mesh.P[:, 1] > 0))[0]
    mid = mid[np.argsort(mesh.P[mid, 2])]
    zs, ys = mesh.P[mid, 2], mesh.P[mid, 1]
    for z in np.linspace(1.012, 1.462, 17):
        y = np.interp(z, zs, ys)
        up = unit((0, np.interp(z + 0.01, zs, ys) - np.interp(z - 0.01, zs, ys), 0.02))
        n = unit(np.cross((1, 0, 0), up))
        n = n if n[1] > 0 else -n
        size = np.interp(z, [1.0, 1.46], [0.0078, 0.0056])
        o = np.array((0, y, z)) - n * 0.0008
        part = loft([(o - up * 0.0075, size, 0.0048), (o + up * 0.0075, size * 0.94, 0.0048)], up, n, "spine_01", bones, 24, 2.8, 4, 0.0026)
        part.W[:] = mesh.W[mid[np.argmin(np.abs(zs - z))]]
        k = (part.P[part.F][:, :, 0] >= -1e-6).all(1)
        part, _ = part.pick(k)
        part.P[np.abs(part.P[:, 0]) < 1e-6, 0] = 0
        out.append(("GIUNTO", part))
    return out


# ---- Montaggio
LOOKS = {
    # colore, ruvidita', metallo
    "CHIARO": ((0.82, 0.82, 0.81), 0.36, 0.0), "SCURO": ((0.052, 0.054, 0.060), 0.40, 0.25), "NERO": ((0.016, 0.017, 0.019), 0.62, 0.0),
    "TUTA": ((0.014, 0.015, 0.017), 0.70, 0.0), "SOFFIETTO": ((0.018, 0.019, 0.021), 0.60, 0.0), "GIUNTO": ((0.045, 0.047, 0.052), 0.38, 0.45),
    "VISIERA": ((0.003, 0.003, 0.004), 0.05, 0.0), "CALOTTA": ((0.010, 0.010, 0.012), 0.26, 0.0), "GOMMA": ((0.075, 0.077, 0.082), 0.80, 0.0),
}
LOOKS |= {"GUSCIO": LOOKS["CHIARO"], "GUSCIO_SCURO": LOOKS["SCURO"]} | {m: LOOKS[tone] for _, tone, _, members in REGIONS.values() for m in members}
BODYWORK = {m: "GUSCIO" if tone == "CHIARO" else "GUSCIO_SCURO" for _, tone, _, members in REGIONS.values() for m in members if m in SHELLS}


def tile(name, height, depth):
    """Immagine delle normali ripetibile, da un rilievo in altezza."""
    n = len(height)
    dx, dy = (np.roll(height, -1, 1) - np.roll(height, 1, 1)) * depth, (np.roll(height, -1, 0) - np.roll(height, 1, 0)) * depth
    z = 1 / np.sqrt(dx ** 2 + dy ** 2 + 1)
    px = np.stack((-dx * z * 0.5 + 0.5, -dy * z * 0.5 + 0.5, z * 0.5 + 0.5, np.ones_like(z)), -1)
    img = bpy.data.images.new(name, n, n)
    img.colorspace_settings.name = "Non-Color"
    img.pixels = px.ravel().tolist()
    img.pack()
    return img


def tiles():
    u, v = np.meshgrid(np.arange(128) / 128, np.arange(128) / 128)
    # Fibre: quattro fasci per tessera, divisi da un solco sottile.
    groove = np.minimum(np.abs((u * 4) % 1 - 0.5) * 2, 0.80) / 0.80
    fibre = 1 - np.clip((np.abs((u * 4) % 1 - 0.5) * 2 - 0.62) / 0.38, 0, 1) ** 1.5
    # Tuta: maglia a nido d'ape; soffietto: coste tonde.
    a, b = (u * 8) % 1 - 0.5, (v * 8) % 1 - 0.5
    knit = np.cos(a * math.pi) * np.cos(b * math.pi) * np.where((np.floor(u * 8) + np.floor(v * 8)) % 2, 1, 0.55)
    ribs = np.abs(np.sin(v * 2 * math.pi)) ** 0.6
    del groove
    return {"FIBRE": tile("fibre", fibre, 3.0), "TUTA": tile("maglia", knit, 2.2), "SOFFIETTO": tile("coste", ribs, 6.0)}


def paint(name):
    m = bpy.data.materials.get(name) or bpy.data.materials.new(name)
    name = name.removesuffix("_R")
    color, rough, metal = LOOKS[name]
    m.use_nodes = True
    b = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    m.diffuse_color = (*color, 1)
    img = bpy.data.images.get({"TUTA": "maglia", "SOFFIETTO": "coste"}.get(name, "fibre" if name in MUSCLES else ""))
    if img:
        nt = m.node_tree
        t, nm = nt.nodes.new("ShaderNodeTexImage"), nt.nodes.new("ShaderNodeNormalMap")
        t.image = img
        nm.inputs["Strength"].default_value = 0.0 if name in MUSCLES else 1.0  # le fibre si vedono solo quando il muscolo e' acceso
        nt.links.new(t.outputs["Color"], nm.inputs["Color"])
        nt.links.new(nm.outputs["Normal"], b.inputs["Normal"])
    return m


def shading(me, N):
    """Una normale per ogni angolo: quella disegnata, oppure quella delle facce vicine dove la disegnata guarda dalla parte sbagliata."""
    P, F = np.empty(len(me.vertices) * 3), np.empty(len(me.loops), int)
    me.vertices.foreach_get("co", P)
    me.loops.foreach_get("vertex_index", F)
    T = P.reshape(-1, 3)[F.reshape(-1, 3)]
    cross = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0])
    n = cross / np.linalg.norm(cross, axis=1, keepdims=True).clip(1e-15)
    out = (N / np.linalg.norm(N, axis=1, keepdims=True).clip(1e-9))[F]
    bad = np.nonzero(np.einsum("ij,ij->i", np.repeat(n, 3, 0), out) < 0.25)[0]
    order = np.argsort(F, kind="stable")
    first = np.searchsorted(F[order], F[bad])
    last = np.searchsorted(F[order], F[bad], "right")
    for corner, i, j in zip(bad, first, last):
        near = order[i:j] // 3
        near = near[n[near] @ n[corner // 3] > 0.5]
        total = cross[near].sum(0)
        out[corner] = total / max(np.linalg.norm(total), 1e-15) if len(near) else n[corner // 3]
    return out


def assemble(parts, rig, bones):
    """Unisce i pezzi del lato sinistro e il loro specchio in un oggetto solo. Ogni muscolo ha due materiali, il destro finisce in _R:
    negli esercizi da un lato solo si accende il lato che lavora."""
    base = sorted({BODYWORK.get(n, n) for n, _ in parts})
    names = base + [n + "_R" for n in base if n in MUSCLES]
    flip = [bones.index(b[:-2] + {"_l": "_r", "_r": "_l"}[b[-2:]]) if b[-2:] in ("_l", "_r") else i for i, b in enumerate(bones)]
    tiles()
    P, F, W, M, U, N = [], [], [], [], [], []
    n = 0
    for name, m in parts:
        for mirror in (False, True):
            k = names.index(name + "_R" if mirror and BODYWORK.get(name, name) in MUSCLES else BODYWORK.get(name, name))
            P.append(m.P * (-1, 1, 1) if mirror else m.P)
            F.append((m.F[:, ::-1] if mirror else m.F) + n)
            W.append(m.W[:, flip] if mirror else m.W)
            M.append(np.full(len(m.F), k))
            U.append(m.U)
            normals = m.normals() if m.N is None else m.N
            N.append(normals * (-1, 1, 1) if mirror else normals)
            n += len(m.P)
    P, F, W, M, U, N = map(np.concatenate, (P, F, W, M, U, N))
    me = bpy.data.meshes.new("Corpo")
    me.from_pydata(P.tolist(), [], F.tolist())
    for x in names:
        me.materials.append(paint(x))
    me.polygons.foreach_set("material_index", M)
    me.polygons.foreach_set("use_smooth", np.ones(len(F), bool))
    me.uv_layers.new(name="Trama").data.foreach_set("uv", U[F.ravel()].ravel())
    me.attributes.new("normale", "FLOAT_VECTOR", "POINT").data.foreach_set("vector", N.ravel())
    # Le due meta' combaciano a x = 0: si saldano solo punti dello stesso pezzo.
    o = bpy.data.objects.new("Corpo", me)
    bpy.context.scene.collection.objects.link(o)
    keep = np.sort(W, axis=1)[:, -4][:, None]
    W = np.where((W >= keep) & (W > 0.004), W, 0)
    W /= W.sum(1, keepdims=True)
    for i, b in enumerate(bones):
        g = o.vertex_groups.new(name=b)
        step = np.round(W[:, i] * 250).astype(int)
        for w in np.unique(step[step > 0]).tolist():
            g.add(np.nonzero(step == w)[0].tolist(), w / 250, "REPLACE")
    bm = bmesh.new()
    bm.from_mesh(me)
    mid = {}
    for v in bm.verts:
        if abs(v.co.x) < 1e-7 and v.link_faces:
            mid.setdefault((names[v.link_faces[0].material_index].removesuffix("_R"), round(v.co.y, 6), round(v.co.z, 6)), []).append(v)
    bmesh.ops.weld_verts(bm, targetmap={v: vs[0] for vs in mid.values() for v in vs[1:]})
    # Le schegge lasciate dai tagli si chiudono: stessa forma, meta' dei triangoli.
    bmesh.ops.dissolve_degenerate(bm, dist=0.0007, edges=bm.edges)
    bmesh.ops.triangulate(bm, faces=[f for f in bm.faces if len(f.verts) > 3])
    bm.to_mesh(me)
    bm.free()
    me.validate()
    N = np.empty(len(me.vertices) * 3)
    me.attributes["normale"].data.foreach_get("vector", N)
    me.normals_split_custom_set(shading(me, N.reshape(-1, 3)).tolist())
    me.attributes.remove(me.attributes["normale"])
    o.parent = rig
    o.modifiers.new("Armatura", "ARMATURE").object = rig
    return o


def straighten_hands(rig, H):
    """Le ossa delle dita vanno dove stanno le nocche del robot: dita dritte e parallele al palmo."""
    J = finger_joints(H)
    bpy.context.view_layer.objects.active = rig
    bpy.ops.object.mode_set(mode="EDIT")
    for name, (a, b) in J.items():
        for side, sign in (("_l", 1), ("_r", -1)):
            e = rig.data.edit_bones[name[:-2] + side]
            e.use_connect = False
            e.head, e.tail = Vector((a[0] * sign, a[1], a[2])), Vector((b[0] * sign, b[1], b[2]))
    bpy.ops.object.mode_set(mode="OBJECT")


def build():
    mesh, rig, bones, H = starting_body()
    relax(mesh)
    parts = body(mesh, H, bones) + joints(H, bones) + hand(H, bones) + foot(H, bones) + helmet(H, bones)
    straighten_hands(rig, H)
    o = assemble(parts, rig, bones)
    print("ROBOT", len(o.data.vertices), "punti", len(o.data.polygons), "triangoli", len(o.data.materials), "materiali")
    return o, rig


if __name__ == "__main__":
    build()
    bpy.ops.wm.save_as_mainfile(filepath=sys.argv[sys.argv.index("--") + 1])
