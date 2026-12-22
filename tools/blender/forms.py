"""Le superfici disegnate della carrozzeria: per ogni segmento, quanto sporge dal suo asse davanti, fuori, dietro e dentro.

Le quote sono quelle delle mappe di charts.py (busto in metri da terra, gli altri da 0 a 1). Fra una sezione e l'altra
la curva e' continua; ogni sezione e' una superellisse, piu' squadrata quando l'esponente cresce.
"""
import numpy as np

# quota: (davanti, fuori, dietro, dentro) in millimetri
FORMS = {
    "busto": (2.55, {
        0.98: (96, 146, 104, 146), 1.05: (95, 135, 94, 135), 1.11: (95, 132, 92, 132), 1.17: (99, 138, 96, 138), 1.23: (106, 150, 104, 150),
        1.29: (112, 163, 112, 163), 1.35: (111, 170, 115, 170), 1.41: (100, 166, 109, 166), 1.47: (84, 150, 96, 150)}),
    "collo": (2.1, {0.0: (80, 95, 52, 95), 0.3: (66, 70, 48, 70), 0.55: (56, 55, 47, 55), 0.8: (52, 51.5, 49, 51.5), 1.2: (52, 52, 52, 52)}),
    "braccio": (2.25, {
        -0.1: (60, 47, 64, 62), 0.05: (62, 53, 64, 62), 0.2: (58, 52, 60, 58), 0.4: (53, 47, 54, 50), 0.6: (51, 43.5, 50, 46), 0.8: (49, 41, 45, 43), 1.0: (45, 38, 40, 40)}),
    "avambraccio": (2.25, {
        0.0: (45, 38, 39, 42), 0.15: (48, 41, 40, 45), 0.32: (46.5, 41, 39.5, 44), 0.5: (41, 37, 36, 39.5), 0.7: (34.5, 31.5, 31.5, 33.5), 0.88: (30, 27, 27.5, 28), 1.05: (28, 25, 26, 26)}),
    "coscia": (2.35, {
        0.1: (110, 58, 70, 104), 0.25: (108, 62, 63, 93), 0.4: (104, 62.5, 59, 82), 0.55: (96, 60, 57, 73), 0.7: (84, 55.5, 55, 64), 0.85: (71, 51.5, 54, 56), 1.0: (60, 49, 58, 51)}),
    "gamba": (2.2, {
        0.0: (55, 48, 62, 50), 0.12: (49, 49, 68, 46), 0.3: (41, 51, 75, 44), 0.5: (35.5, 47, 66, 40), 0.7: (32, 38.5, 51, 32.5), 0.85: (31.5, 33.5, 43, 29), 1.05: (34, 31, 41, 28)}),
}


def soft(x, a, b):
    """Da 0 (in a) a 1 (in b), senza spigoli."""
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def radius(chart, giro, quota):
    """Distanza dall'asse della superficie disegnata, in metri."""
    power, keys = FORMS[chart]
    q = np.array(list(keys))
    fine = np.linspace(q[0], q[-1], 401)
    v = np.array([np.interp(fine, q, col) for col in np.array(list(keys.values())).T])
    k = np.exp(-0.5 * (np.arange(-60, 61) / (0.045 * 400)) ** 2)
    v = np.array([np.convolve(np.pad(r, 60, "reflect", reflect_type="odd"), k / k.sum(), "valid") for r in v])
    front, out, back, inner = (np.interp(quota, fine, r) / 1000 for r in v)
    x, y = np.cos(np.radians(giro)), np.sin(np.radians(giro))
    a, b = np.where(x > 0, front, back), np.where(y > 0, out, inner)
    return (np.abs(x / a) ** power + np.abs(y / b) ** power) ** (-1 / power)
