"""I criteri da manuale di ogni esercizio, misurati sulle pose chiave: (che cosa, valore, minimo, massimo). Gradi, millimetri, centimetri.

Le chiavi sono numerate come in clips.py. LIMITS vale per tutti: nessuna articolazione oltre il fisiologico, niente dentro il pavimento.
"""


def both(what, f, low, high):
    return [(f"{what} {n}", f(s), low, high) for s, n in (("l", "sinistra"), ("r", "destra"))]


def one(what, value, low, high):
    return [(what, value, low, high)]


def LIMITS(p):
    out = one(f"sotto il pavimento ({p.lowest()})", p.low("tutto"), -7, 9999) + one("collo", p.neck(), -36, 36)
    for what, f, low, high in (("anca", p.hip, -32, 138), ("ginocchio", p.knee, 0, 145), ("gomito", p.elbow, 0, 148), ("polso", p.wrist, -70, 96), ("caviglia", p.ankle, -88, 66)):
        out += both(what, f, low, high)
    for s in "lr":
        hand = "mano_" + s
        out += one(f"mano {s} dentro il busto", p.gap(hand, "busto"), -11, 9999) + one(f"mano {s} dentro la testa", p.gap(hand, "testa"), -6, 9999)
        out += one(f"mano {s} dentro la coscia", min(p.gap(hand, "coscia_l"), p.gap(hand, "coscia_r")), -11, 9999)
    return out


def flat_feet(p):
    return both("pianta a terra", lambda s: p.low("piede_" + s), -3, 3) + both("tallone a terra", lambda s: p.low("tallone_" + s), -3, 5)


def upright(p, lean=6):
    return one("busto dritto", p.lean(), -lean, lean) + one("testa in linea", p.neck(), -8, 8)


def straight(p, end="foot"):
    """Corpo in linea retta dalle spalle ai talloni (o alle ginocchia)."""
    return one("bacino fuori linea (cm)", p.line(end=end), -2.5, 2.5) + one("testa in linea", p.neck(), -12, 12)


def hands_down(p):
    return both("palmo a terra", lambda s: p.low("palmo_" + s), -5, 4) + both("dita a terra", lambda s: p.low("dita_" + s), -6, 3)


def sit(p):
    return one("seduto sulla sedia", p.low("glutei"), 443, 456) + flat_feet(p) + both("coscia parallela", p.thigh, -6, 10)


def pushup(p, down, flare, end="foot"):
    out = straight(p, end) + hands_down(p)
    if not down:
        return out + both("braccia tese", p.elbow, 0, 22) + both("braccio verticale", p.upper, 0, 18)
    return out + one("petto da terra (mm)", p.low("petto"), 20, 60) + both("gomito piegato", p.elbow, 95, 143) + both("gomiti rispetto al busto", p.flare, *flare)


def supine(p):
    return one("schiena a terra", p.low("dorso"), -4, 10) + one("bacino a terra", p.low("glutei"), -5, 12) + one("testa appoggiata", p.low("testa"), -6, 12)


def respirazione(k, p):
    return (supine(p) + flat_feet(p) + both("ginocchia piegate", p.knee, 85, 110) + one("mano sulla pancia", p.gap("palmo_l", "busto"), -9, 10) + one("mano sul petto", p.gap("palmo_r", "busto"), -9, 8))


def mento_indietro(k, p):
    ahead = (p.mid("upperarm") - p.at("head")).y * 100
    return sit(p) + one("sguardo orizzontale", p.neck(), -6, 8) + (one("testa avanti (cm)", ahead, 4.5, 9) if k == 0 else one("testa sopra le spalle (cm)", ahead, -2, 2.6)) + one("mani sulle cosce", p.gap("palmo_l", "coscia_l"), -9, 8)


def angeli_muro(k, p):
    out = upright(p) + flat_feet(p) + one("schiena al muro", p.wall("dorso"), -4, 8) + both("dorso della mano al muro", lambda s: p.wall("mano_" + s), -5, 8) + both("gomito al muro", lambda s: p.wall("gomito_" + s), -6, 14)
    return out + (both("braccio all'altezza della spalla", p.shoulder, 72, 95) + both("gomito ad angolo retto", p.elbow, 85, 105) if k == 0 else both("braccia in alto", p.shoulder, 125, 165))


def estensione_dorsale(k, p):
    return sit(p) + (one("busto dritto", p.lean(), 0, 10) if k == 0 else one("apertura del dorso", p.lean(), -20, -8)) + one("collo sostenuto, in linea", p.neck(), -8, 8) + both("mani dietro la testa", lambda s: p.gap("mano_" + s, "testa"), -6, 12)


def apertura_petto(k, p):
    out = one("avambraccio al muro", p.wall("avambraccio_l"), -6, 12) + one("palmo al muro", p.wall("mano_l"), -6, 8) + one("gomito all'altezza della spalla", p.shoulder("l"), 78, 105) + one("avambraccio verticale", p.fore("l"), 0, 14)
    return out + flat_feet(p) + (one("gomito ad angolo retto", p.elbow("l"), 80, 105) if k == 0 else one("equilibrio (cm)", p.balance(), 1, 99))


def apertura_elastico(k, p):
    return upright(p) + flat_feet(p) + both("braccia quasi tese", p.elbow, 0, 22) + both("braccia all'altezza delle spalle", p.shoulder, 70, 98) + both("polso dritto", p.wrist, -15, 16)


def libro_aperto(k, p):
    out = both("anche ad angolo retto", p.hip, 80, 100) + both("ginocchia ad angolo retto", p.knee, 80, 100) + one("ginocchia unite", p.gap("ginocchio_l", "ginocchio_r"), -10, 14)
    return out + (both("braccia tese davanti", p.shoulder, 80, 105) if k == 0 else [])


def gatto_mucca(k, p):
    out = hands_down(p) + both("coscia verticale", lambda s: 90 - abs(p.thigh(s)), 0, 8) + both("ginocchio a terra", lambda s: p.low("ginocchio_" + s), -5, 8)
    if k == 0:
        return out + both("braccio verticale", p.upper, 0, 10) + one("schiena piatta", p.lean(), 78, 95)
    return out + one("schiena curva", p.hip("l") - 86, *((-60, -20) if k == 1 else (10, 32)))


def flessori_anca(k, p):
    out = one("busto dritto", p.lean(), -8, 8) + one("ginocchio dietro a terra", p.low("ginocchio_r"), -5, 8) + one("piede davanti a terra", p.low("piede_l"), -3, 3)
    if k == 0:
        return out + one("ginocchio davanti ad angolo retto", p.knee("l"), 84, 98) + one("coscia dietro verticale", 90 - p.thigh("r"), -4, 6)
    return out + one("anca dietro in allungamento", -p.hip("r"), 18, 32) + one("ginocchio davanti sopra il piede", p.shank("l"), 5, 24)


def dead_bug(k, p):
    out = one("schiena a terra", p.low("dorso"), -4, 10) + one("bacino a terra", p.low("glutei"), -5, 14)
    if k == 0:
        return out + both("anca ad angolo retto", p.hip, 84, 96) + both("ginocchio ad angolo retto", p.knee, 84, 96) + both("braccia verticali", p.upper, 0, 8)
    arm, leg = ("l", "r") if k in (1, 2) else ("r", "l")
    return out + one("braccio oltre la testa", p.shoulder(arm), 150, 180) + one("braccio teso", p.elbow(arm), 0, 28) + one("gamba tesa", p.knee(leg), 0, 20) + one("piede vicino a terra (mm)", p.low("piede_" + leg), 30, 130) + one("altra anca ferma", p.hip(arm), 84, 96)


def bird_dog(k, p):
    if k in (0, 3, 6):
        return gatto_mucca(0, p)
    arm, leg = ("l", "r") if k in (1, 2) else ("r", "l")
    return (one("schiena piatta", p.lean(), 78, 95) + one("braccio in linea col busto", p.shoulder(arm), 155, 180) + one("braccio teso", p.elbow(arm), 0, 28) + one("gamba parallela a terra", p.thigh(leg), -8, 14)
            + one("gamba tesa", p.knee(leg), 0, 16) + one("anche a livello (mm)", abs(p.at("thigh_l").z - p.at("thigh_r").z) * 1000, 0, 8) + one("braccio d'appoggio verticale", p.upper(leg), 0, 12))


def forearms(p, end):
    return (straight(p, end) + both("gomito sotto la spalla", p.upper, 0, 12) + both("avambraccio a terra", lambda s: p.low("avambraccio_" + s), -6, 8) + both("mano a terra", lambda s: p.low("mano_" + s), -6, 8))


def ponte(k, p):
    out = flat_feet(p) + one("testa appoggiata", p.low("testa"), -6, 14)
    if k == 0:
        return out + supine(p)
    return out + one("anche in linea (cm)", p.line(end="calf"), -2.5, 2.5) + both("gamba verticale", p.shank, -8, 8) + both("anca distesa", p.hip, -6, 8)


def alzata_sedia(k, p):
    out = flat_feet(p) + both("braccia parallele a terra", lambda s: 90 - p.upper(s), 0, 17)
    if k == 0:
        return out + sit(p) + upright(p) + both("piedi un po' dietro le ginocchia", p.shank, 6, 22)
    if k == 1:
        return out + one("busto inclinato", p.lean(), 34, 50) + one("ancora seduto", p.low("glutei"), 440, 466)
    if k == 2:
        return out + one("equilibrio (cm)", p.balance(), 2, 99) + both("ginocchio in linea col piede", p.track, -8, 8)
    return out + upright(p) + both("gambe tese", p.knee, 0, 14)


def polpacci(k, p):
    out = upright(p) + both("gambe tese", p.knee, 0, 14) + both("mani al muro", lambda s: p.wall("palmo_" + s), -6, 8)
    return out + (flat_feet(p) if k == 0 else both("sulle punte", lambda s: -p.ankle(s), 26, 42) + both("punta a terra", lambda s: p.low("punta_" + s), -4, 4) + one("equilibrio (cm)", p.balance(), 0.5, 99))


def on_hips(p):
    return both("mano sul fianco", lambda s: p.gap("palmo_" + s, "busto"), -9, 14)


def cerniera_anca(k, p):
    out = flat_feet(p) + on_hips(p)
    if k == 0:
        return out + upright(p)
    return out + one("busto quasi parallelo a terra", p.lean(), 60, 80) + both("gamba verticale", p.shank, -4, 10) + both("ginocchia morbide", p.knee, 12, 32) + one("equilibrio (cm)", p.balance(), 2, 99) + one("collo in linea", p.neck(), -14, 4)


def squat(k, p):
    out = flat_feet(p) + one("equilibrio (cm)", p.balance(), 3, 99)
    if k == 0:
        return out + upright(p)
    return (out + both("coscia parallela a terra", p.thigh, -4, 7) + both("ginocchio in linea col piede", p.track, -6, 6) + one("busto inclinato come le gambe", p.lean() - p.shank("l"), -2, 14) + both("caviglia", p.ankle, 20, 38))


def affondo_indietro(k, p):
    if k in (0, 5, 10):
        return upright(p) + flat_feet(p) + on_hips(p)
    front, rear = ("l", "r") if k < 5 else ("r", "l")
    if k in (1, 4, 6, 9):
        return one("piede davanti a terra", p.low("piede_" + front), -3, 3)
    return (one("busto dritto", p.lean(), -2, 12) + one("ginocchio davanti ad angolo retto", p.knee(front), 86, 104) + one("coscia davanti parallela", p.thigh(front), -5, 6) + one("gamba davanti quasi verticale", p.shank(front), 0, 14)
            + one("ginocchio dietro ad angolo retto", p.knee(rear), 82, 100) + one("ginocchio dietro da terra (mm)", p.low("ginocchio_" + rear), 10, 45) + one("piede davanti a terra", p.low("piede_" + front), -3, 3)
            + one("punta dietro a terra", p.low("punta_" + rear), -4, 4) + one("equilibrio (cm)", p.balance(), 2, 99))


def piegamenti_muro(k, p):
    out = straight(p) + flat_feet(p) + both("palmo al muro", lambda s: p.wall("palmo_" + s), -6, 8) + one("viso dal muro (mm)", p.wall("testa"), 10, 999)
    return out + (both("braccia tese", p.elbow, 0, 24) if k == 0 else both("gomito piegato", p.elbow, 95, 145) + both("gomiti rispetto al busto", p.flare, 25, 62))


def piegamenti_tavolo(k, p):
    out = straight(p) + both("palmo sul tavolo", lambda s: p.low("palmo_" + s), 735, 745) + both("punta a terra", lambda s: p.low("punta_" + s), -4, 4)
    return out + (both("braccia tese", p.elbow, 0, 24) if k == 0 else both("gomito piegato", p.elbow, 90, 140) + both("gomiti rispetto al busto", p.flare, 25, 65))


def rematore_elastico(k, p):
    out = one("seduto a terra", p.low("glutei"), -6, 8) + one("busto fermo", p.lean(), -8, 12) + both("ginocchia morbide", p.knee, 18, 45) + both("talloni a terra", lambda s: p.low("piede_" + s), -4, 6) + both("polso dritto", p.wrist, -15, 26)
    return out + (both("braccia tese", p.elbow, 0, 30) if k == 0 else both("gomito piegato", p.elbow, 85, 118) + both("gomiti vicino al busto", p.flare, 0, 30))


def equilibrio(k, p):
    out = upright(p) + one("mano al muro", p.wall("palmo_l"), -6, 8)
    return out + (flat_feet(p) if k == 0 else one("piede d'appoggio a terra", p.low("piede_l"), -3, 3) + one("ginocchio d'appoggio non bloccato", p.knee("l"), 2, 14) + one("equilibrio (cm)", p.balance(), 0.5, 99) + one("piede sollevato (mm)", p.low("piede_r"), 120, 400))


def marcia(k, p):
    if k in (0, 2, 4):
        return upright(p) + flat_feet(p)
    stand, up = ("l", "r") if k == 1 else ("r", "l")
    return upright(p) + one("coscia parallela a terra", p.thigh(up), -8, 8) + one("ginocchio ad angolo retto", p.knee(up), 82, 105) + one("piede d'appoggio a terra", p.low("piede_" + stand), -3, 3) + both("gomiti ad angolo retto", p.elbow, 75, 108)


def passo_laterale(k, p):
    return one("busto appena inclinato", p.lean(), 5, 20) + both("ginocchia morbide", p.knee, 25, 62) + one("un piede sempre a terra", min(p.low("piede_l"), p.low("piede_r")), -3, 3)


def plank_laterale(k, p):
    side = (p.mid("upperarm") - p.mid("foot")).normalized()
    off = (p.mid("thigh") - p.mid("foot")) - side * (p.mid("thigh") - p.mid("foot")).dot(side)
    return (one("bacino fuori linea (cm)", off.length * 100, 0, 3) + one("gomito sotto la spalla", p.upper("r"), 0, 10) + one("avambraccio a terra", p.low("avambraccio_r"), -6, 8) + both("gambe tese", p.knee, 0, 14)
            + one("piede a terra", p.low("piede_r"), -6, 6) + one("piedi uniti", p.gap("piede_l", "piede_r"), -8, 12) + one("mano sul fianco", p.gap("palmo_l", "busto"), -9, 14))


def crunch(k, p):
    out = flat_feet(p) + one("bacino a terra", p.low("glutei"), -5, 12) + both("polpastrelli alle tempie", lambda s: p.gap("dita_" + s, "testa"), -6, 8) + one("mento lontano dal petto", p.neck(), -8, 20)
    return out + (supine(p) if k == 0 else one("busto arrotolato", 90 + p.lean(), 12, 32) + one("zona lombare a terra", p.low("lombari"), -5, 30))


def sollevamento_gambe(k, p):
    out = supine(p) + both("gambe quasi tese", p.knee, 0, 20)
    if k in (0, 7):
        return out + both("talloni da terra (mm)", lambda s: p.low("piede_" + s), 40, 160)
    return out + (both("gambe verticali", p.hip, 80, 94) if k in (3, 4) else [])


def crunch_bicicletta(k, p):
    near, far = ("l", "r") if k in (0, 1, 4) else ("r", "l")
    return (one("ginocchio verso il petto", p.hip(near), 95, 130) + one("altra gamba tesa", p.knee(far), 0, 22) + one("altro piede da terra (mm)", p.low("piede_" + far), 120, 380) + one("bacino a terra", p.low("glutei"), -5, 12)
            + both("polpastrelli alle tempie", lambda s: p.gap("dita_" + s, "testa"), -6, 8) + one("spalla verso il ginocchio (gradi)", abs(p.axis("spine_03", (0, -1, 0)).x) * 57.3, 15, 50))


def superman(k, p):
    out = both("gambe tese", p.knee, 0, 22) + both("braccia tese", p.elbow, 0, 32) + one("collo in linea", p.neck(), -14, 6)
    return out + (one("petto a terra", p.low("petto"), -5, 10) if k == 0 else one("petto sollevato (mm)", p.low("petto"), 30, 120) + both("cosce sollevate (mm)", lambda s: p.low("ginocchio_" + s), 25, 160) + both("mani sollevate (mm)", lambda s: p.low("mano_" + s), 150, 420))


def dip_sedia(k, p):
    out = upright(p, 12) + flat_feet(p) + both("palmo sul bordo", lambda s: p.low("palmo_" + s), 425, 456)
    return out + (both("braccia tese", p.elbow, 0, 24) if k == 0 else both("gomito ad angolo retto", p.elbow, 78, 98) + both("gomiti dritti indietro", p.flare, 0, 28) + one("spalla non sotto il gomito", p.upper("l"), 50, 90))


def sedia_muro(k, p):
    return upright(p) + flat_feet(p) + both("anca ad angolo retto", p.hip, 85, 95) + both("ginocchio ad angolo retto", p.knee, 85, 95) + both("coscia parallela a terra", p.thigh, -4, 4) + one("schiena al muro", p.wall("dorso"), -5, 8) + one("bacino al muro", p.wall("glutei"), -6, 14)


def mountain_climber(k, p):
    if k in (2, 5):
        return hands_down(p)
    near, far = ("l", "r") if k in (0, 1, 6) else ("r", "l")
    return hands_down(p) + both("braccia tese", p.elbow, 0, 25) + one("ginocchio verso il petto", p.hip(near), 90, 135) + one("ginocchio staccato da terra (mm)", p.low("ginocchio_" + near), 15, 300) + one("altra gamba tesa", p.knee(far), 0, 14) + one("collo in linea", p.neck(), -12, 8)


def jumping_jack(k, p):
    if k in (0, 4):
        return upright(p) + flat_feet(p)
    if k == 2:
        return upright(p) + both("braccia sopra la testa", p.shoulder, 155, 180) + both("ginocchia morbide", p.knee, 14, 40) + both("avampiede a terra", lambda s: p.low("punta_" + s), -4, 4) + both("tallone appena sollevato (mm)", lambda s: p.low("tallone_" + s), 5, 50)
    return upright(p) + both("braccia aperte", p.shoulder, 78, 100)


def squat_salto(k, p):
    if k in (0, 7):
        return upright(p) + flat_feet(p)
    if k in (1, 2, 6):
        return flat_feet(p) + both("coscia quasi parallela", p.thigh, -4, 14) + both("ginocchio in linea col piede", p.track, -6, 6) + one("equilibrio (cm)", p.balance(), 2, 99)
    if k == 3:
        return both("gambe distese", p.knee, 0, 15) + both("spinta sulle punte", lambda s: -p.ankle(s), 32, 50)
    if k == 4:
        return one("in volo (mm)", p.low("tutto"), 60, 400) + upright(p)
    return both("atterra sull'avampiede", lambda s: p.low("punta_" + s), -4, 4) + both("ginocchia che ammortizzano", p.knee, 45, 80) + both("ginocchio in linea col piede", p.track, -6, 6)


def burpee(k, p):
    if k in (0, 18):
        return upright(p) + flat_feet(p)
    if k in (2, 3, 10, 11):
        return hands_down(p) + both("avampiede a terra", lambda s: p.low("punta_" + s), -4, 4) + both("braccia tese", p.elbow, 0, 22) + both("ginocchio in linea col piede", p.track, -8, 8)
    if k in (5, 8):
        return pushup(p, False, None)
    if k in (6, 7):
        return pushup(p, True, (25, 60))
    if k == 15:
        return one("in volo (mm)", p.low("tutto"), 60, 400) + both("braccia in alto", p.shoulder, 150, 180)
    return []


CRITERIA = {n: f for n, f in globals().items() if callable(f) and n not in ("both", "one", "LIMITS", "flat_feet", "upright", "straight", "hands_down", "sit", "pushup", "supine", "forearms", "on_hips")}
CRITERIA |= {
    "piegamenti": lambda k, p: pushup(p, k in (1, 2), (25, 60)),
    "piegamenti_stretti": lambda k, p: pushup(p, k in (1, 2), (0, 28)),
    "piegamenti_ginocchia": lambda k, p: pushup(p, k in (1, 2), (25, 60), "calf") + both("ginocchio a terra", lambda s: p.low("ginocchio_" + s), -6, 8),
    "plank": lambda k, p: forearms(p, "foot"),
    "plank_ginocchia": lambda k, p: forearms(p, "calf") + both("ginocchio a terra", lambda s: p.low("ginocchio_" + s), -6, 8),
}
