"""Coordinate sulla superficie del corpo: ogni segmento e' un cilindro, con (giro in gradi, quota lungo l'asse).

Busto: giro 0 davanti, 90 a sinistra (+X), 180 dietro; quota in metri da terra.
Braccia e gambe: giro 0 davanti, 90 verso l'esterno, 180 dietro, -90 verso l'interno; quota 0 al giunto alto, 1 a quello basso.
Si disegna solo il lato sinistro: il destro e' lo specchio.
"""
import numpy as np


def unit(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v)


class Tube:
    """Mappa cilindrica attorno al segmento a-b; [front] e' la direzione del giro zero, [out] quella dei 90 gradi."""

    def __init__(self, a, b, front, out, metric=True):
        self.a, self.b = np.asarray(a, float), np.asarray(b, float)
        self.len = np.linalg.norm(self.b - self.a)
        self.d = (self.b - self.a) / self.len
        f = np.asarray(front, float)
        self.f = unit(f - self.d * f.dot(self.d))
        o = np.cross(self.d, self.f)
        self.o = o if o.dot(out) > 0 else -o

    def of(self, p):
        """Per ogni punto: giro in gradi, quota da 0 a 1, distanza dall'asse in metri."""
        q = p - self.a
        x, y = q @ self.f, q @ self.o
        return np.degrees(np.arctan2(y, x)), (q @ self.d) / self.len, np.hypot(x, y)

    def at(self, giro, quota, raggio):
        """Il contrario di [of]."""
        g = np.radians(giro)[:, None]
        return self.a + self.d * (quota * self.len)[:, None] + (self.f * np.cos(g) + self.o * np.sin(g)) * np.asarray(raggio)[:, None]


class Trunk:
    """Mappa del busto: l'asse e' verticale e segue la schiena."""

    len = 1.0

    def __init__(self, zs, ys):
        self.zs, self.ys = np.asarray(zs, float), np.asarray(ys, float)

    def of(self, p):
        cy = np.interp(p[:, 2], self.zs, self.ys)
        x, y = p[:, 0], -(p[:, 1] - cy)
        return np.degrees(np.arctan2(x, y)), p[:, 2], np.hypot(x, y)

    def at(self, giro, quota, raggio):
        g = np.radians(giro)
        return np.stack((np.sin(g) * raggio, np.interp(quota, self.zs, self.ys) - np.cos(g) * raggio, quota), 1)


def smooth(points, rounds=4):
    """Contorno chiuso reso curvo (Chaikin). Un punto scritto due volte di fila resta uno spigolo vivo."""
    p = np.asarray(points, float)
    for _ in range(rounds):
        q = np.roll(p, -1, 0)
        p = np.stack((0.75 * p + 0.25 * q, 0.25 * p + 0.75 * q), 1).reshape(-1, 2)
    return p


def inside(polygon, giro, quota, raggio, length):
    """Distanza in metri dal contorno, positiva dentro. La scala del giro e' quella del punto: il cilindro si stende li'."""
    k = np.radians(1.0) * raggio
    n = len(polygon)
    best = np.full(len(giro), 1e9)
    odd = np.zeros(len(giro), bool)
    for i in range(n):
        (g0, q0), (g1, q1) = polygon[i], polygon[(i + 1) % n]
        x0, y0 = (g0 - giro) * k, (q0 - quota) * length
        x1, y1 = (g1 - giro) * k, (q1 - quota) * length
        dx, dy = x1 - x0, y1 - y0
        t = np.clip(-(x0 * dx + y0 * dy) / np.maximum(dx * dx + dy * dy, 1e-12), 0, 1)
        best = np.minimum(best, np.hypot(x0 + t * dx, y0 + t * dy))
        cross = (y0 > 0) != (y1 > 0)
        with np.errstate(divide="ignore", invalid="ignore"):
            odd ^= cross & (x0 + (0 - y0) * dx / np.where(dy == 0, 1e-12, dy) > 0)
    return np.where(odd, best, -best)
