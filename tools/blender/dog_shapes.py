"""
Pfotenfreunde – Hundemodelle in Blender bauen und für die Forge-Mod exportieren.

In Blender ausführen (Scripting-Tab oder über MCP, Pfad anpassen):
    exec(open("<repo>/tools/blender/dog_shapes.py", encoding="utf-8").read(), {"__file__": "<repo>/tools/blender/dog_shapes.py"})
    build_all()        # alle Rassen als Würfel-Modelle in einem Raster aufbauen
    export_all()       # JSON-Modelle nach src/main/resources/assets/pfotenfreunde/dogmodels/ schreiben

Oder im Hintergrund (aus tools/blender):
    blender -b --factory-startup --python dog_shapes.py -- export            # bauen + exportieren
    blender -b --factory-startup --python dog_shapes.py -- previews <ordner> # bauen + texturierte Vorschauen

Einheiten: 1 Blender-Einheit = 1 Minecraft-Modellpixel (1/16 Block). Boden bei z = 0, Kopf zeigt nach -Y.
Jeder Hund besteht aus Knochen (Empties) und daran hängenden Würfeln. Würfel tragen ein "kind"
(HEAD, SNOUT, JAW, EAR, BODY, NECK, LEG, UPPER_LEG, PAW, TAIL, COLLAR), nach dem später das Fell bemalt wird.
"""
import bpy
import json
import math
import os

_HERE = os.path.dirname(os.path.abspath(globals().get("__file__") or os.path.join(os.getcwd(), "dog_shapes.py")))
OUT_DIR = os.path.normpath(os.path.join(_HERE, "..", "..", "src", "main", "resources", "assets", "pfotenfreunde", "dogmodels"))
COLL = "Pfotenfreunde-Hunde"

# ------------------------------------------------------------------ Parameter

BASE = dict(
    leg=8, hind=None, leg_w=2, hind_w=None,
    chest_w=7, chest_h=6, chest_len=5, deep=0,
    rear_w=6, rear_len=7, tuck=0, slope=0,
    neck_w=4, neck_h=5, neck_len=3, neck_lean=28,
    head_w=6, head_h=5, head_len=5, head_drop=0,
    snout_w=3, snout_h=3, snout_len=4, snout_z=0,
    ear="floppy", ear_w=3, ear_h=4,
    tail="otter", tail_len=7, tail_w=2, tail_rot=-50,
    ruff=0, jowls=False, poodle=False, fluff=0.0, leg_fluff=0.0,
    # Rassemerkmale (Überarbeitung 1.3): Schnauzenform, Stirnabsatz, Nasenkuppe, Sprunggelenk, Brustfell
    muzzle="normal",   # normal | pointed (keilförmig, Spitze schmaler) | broad (breit, Lefzen)
    stop=1,            # 1 = Augenbrauenwülste über den Augen (deutlicher Stop), 0 = flacher Übergang
    nose=True,         # Nasenkuppe als eigener Würfel (feuchter Nasenspiegel)
    hock=0,            # Hinterbein: Mittelfuß steht um so viele Pixel hinter dem Unterschenkel (Winkelung)
    bib=0,             # Vorbrust mit Brustfell (zusätzliches Volumen vorn an der Brust)
    ear_flare=12,      # Hängeohren: Abstand vom Kopf nach unten hin (Grad)
)

ARCHETYPES = {
    "retriever": dict(),
    "shepherd": dict(leg=8, hind=7, slope=1, chest_len=5, rear_len=8, head_len=5, snout_len=5, snout_w=3,
                     ear="erect", ear_w=2, ear_h=4, tail="bushy", tail_len=8, tail_w=3, tail_rot=-72, neck_h=5,
                     neck_lean=32, muzzle="pointed", hock=1, bib=1),
    "spitz": dict(leg=7, chest_w=7, chest_h=7, rear_len=6, head_w=6, head_h=5, snout_len=3, snout_w=3,
                  ear="erect", ear_w=2, ear_h=3, tail="curl", tail_w=3, ruff=1, fluff=0.3, muzzle="pointed", bib=1),
    "lowrider": dict(leg=3, chest_w=6, chest_h=6, chest_len=6, rear_w=6, rear_len=9, neck_h=4, neck_len=3,
                     head_w=5, head_h=5, snout_len=5, snout_h=3, ear="floppy", ear_w=3, ear_h=5,
                     tail="thin", tail_len=7, tail_rot=-25, neck_lean=36),
    "sighthound": dict(leg=11, hind=11, leg_w=2, chest_w=6, chest_h=8, chest_len=6, deep=3, rear_w=5, rear_len=7,
                       tuck=3, slope=0, neck_w=3, neck_h=6, neck_len=3, neck_lean=24, head_w=4, head_h=4, head_len=5,
                       snout_w=2, snout_h=2, snout_len=5, ear="rose", tail="thin", tail_len=10, tail_rot=-70,
                       stop=0, hock=1),
    "molosser": dict(leg=8, leg_w=3, chest_w=9, chest_h=8, chest_len=6, deep=1, rear_w=8, rear_len=7,
                     neck_w=6, neck_h=5, neck_len=4, neck_lean=30, head_w=8, head_h=7, head_len=6, snout_w=5, snout_h=4,
                     snout_len=3, ear="floppy", ear_w=3, ear_h=4, tail="otter", tail_len=8, tail_w=3, tail_rot=-75,
                     jowls=True, muzzle="broad", bib=1),
    "collie": dict(leg=8, chest_len=5, rear_len=7, snout_len=4, snout_w=2, ear="tipped", ear_w=2, ear_h=3,
                   tail="bushy", tail_len=8, tail_w=3, tail_rot=-70, ruff=1, fluff=0.25, muzzle="pointed", stop=0),
    "toy": dict(leg=6, leg_w=2, chest_w=5, chest_h=5, chest_len=4, rear_w=5, rear_len=5, neck_w=3, neck_h=3,
                neck_len=2, neck_lean=20, head_w=6, head_h=5, head_len=5, snout_w=2, snout_h=2, snout_len=2, snout_z=0,
                ear="huge", ear_w=3, ear_h=4, tail="flag", tail_len=5, tail_w=1, tail_rot=40),
    "flatface": dict(leg=5, leg_w=2, chest_w=7, chest_h=6, chest_len=5, rear_w=7, rear_len=5, neck_w=5, neck_h=3,
                     neck_len=3, neck_lean=15, head_w=7, head_h=6, head_len=5, snout_w=4, snout_h=3, snout_len=1, snout_z=0,
                     ear="folded", ear_w=2, ear_h=2, tail="curly", tail_w=2),
    "terrier": dict(leg=6, chest_w=6, chest_h=5, chest_len=4, rear_w=5, rear_len=6, neck_w=3, neck_h=3,
                    head_w=5, head_h=4, head_len=4, snout_w=3, snout_h=2, snout_len=3, ear="folded", ear_w=2,
                    ear_h=2, tail="flag", tail_len=4, tail_w=2, tail_rot=60),
    "sleek": dict(leg=10, hind=10, chest_w=6, chest_h=7, chest_len=6, deep=1, rear_w=5, rear_len=7, tuck=1,
                  neck_w=3, neck_h=6, neck_len=3, head_w=5, head_h=4, head_len=5, snout_w=3, snout_h=3, snout_len=5,
                  ear="erect", ear_w=2, ear_h=4, tail="thin", tail_len=8, tail_rot=-40, muzzle="pointed", hock=1),
}

# Rasse -> (Archetyp, eigene Anpassungen)
BREEDS = {
    "labrador": ("retriever", dict(tail_w=3)),
    "golden": ("retriever", dict(tail="feather", fluff=0.25, ear_h=4)),
    "schaeferhund": ("shepherd", dict()),
    "husky": ("spitz", dict(leg=8, ruff=1, fluff=0.2, tail="sickle", tail_len=7, tail_rot=20)),
    "dackel": ("lowrider", dict()),
    "beagle": ("retriever", dict(leg=6, chest_w=6, rear_w=6, chest_len=4, rear_len=6, ear_h=5, ear_w=3,
                                 tail="flag", tail_len=6, tail_rot=50, head_w=5, snout_len=4)),
    "bordercollie": ("collie", dict()),
    "pudel": ("sleek", dict(leg=9, hind=9, deep=0, tuck=0, chest_w=6, chest_h=6, poodle=True, ear="floppy",
                            ear_w=3, ear_h=5, tail="pom", snout_len=5, snout_w=2, snout_h=2)),
    "dalmatiner": ("retriever", dict(leg=9, chest_w=6, rear_w=6, deep=1, tuck=1, ear_h=3, ear_w=3,
                                     tail="thin", tail_len=9, tail_rot=-35, hock=1)),
    "bernhardiner": ("molosser", dict(fluff=0.3, ear_h=5)),
    "rottweiler": ("molosser", dict(leg=8, chest_w=8, rear_w=7, head_w=7, head_h=6, snout_len=3, snout_w=4,
                                    ear="folded", ear_w=2, ear_h=2, jowls=False, tail="stub", hock=1)),
    "dobermann": ("sleek", dict(ear_h=5)),
    "mops": ("flatface", dict()),
    "chihuahua": ("toy", dict()),
    "windhund": ("sighthound", dict()),
    "shiba": ("spitz", dict(leg=7, fluff=0.15, ruff=0, snout_len=3, ear_h=3)),
    "corgi": ("lowrider", dict(leg=3, chest_w=7, rear_w=7, rear_len=8, head_w=6, snout_len=3, snout_w=3,
                               ear="huge", ear_w=3, ear_h=4, tail="stub", fluff=0.15)),
    "bulldogge": ("flatface", dict(leg=5, ear="bat", ear_w=3, ear_h=3, tail="stub", chest_w=8)),
    "dogge": ("sighthound", dict(leg=12, hind=12, chest_w=7, chest_h=8, deep=2, tuck=1, rear_w=6, neck_w=4,
                                 neck_h=6, head_w=5, head_h=5, head_len=6, snout_w=3, snout_h=3, snout_len=4,
                                 ear="floppy", ear_w=2, ear_h=3, tail="thin", tail_len=10, tail_rot=-75)),
    "berner": ("molosser", dict(leg=8, fluff=0.35, jowls=False, head_w=7, head_h=6, snout_len=4, snout_w=4,
                                tail="bushy", tail_len=9, tail_w=3, tail_rot=-75)),
    "jackrussell": ("terrier", dict()),
    "samojede": ("spitz", dict(leg=8, fluff=0.55, ruff=2, leg_fluff=0.3)),
    "boxer": ("retriever", dict(leg=8, chest_w=7, deep=1, tuck=1, rear_w=6, head_w=6, head_h=6, head_len=4,
                                snout_w=4, snout_h=3, snout_len=2, ear="folded", ear_w=2, ear_h=2, tail="stub",
                                muzzle="broad", jowls=True)),
    "akita": ("spitz", dict(leg=8, chest_w=8, rear_w=7, head_w=7, head_h=6, snout_w=4, snout_len=3, ear_w=2,
                            ear_h=3, tail_w=4, fluff=0.3, muzzle="broad")),
    "sheltie": ("collie", dict(leg=7, ruff=2, fluff=0.35, snout_len=4)),
    "aussie": ("collie", dict(ear="folded", ear_w=2, ear_h=2, tail="stub", ruff=1, fluff=0.3)),
    "hollaender": ("shepherd", dict(ear_h=4, tail="thin", tail_w=2, tail_len=8, tail_rot=-60)),
    "leonberger": ("molosser", dict(leg=9, fluff=0.45, ruff=2, jowls=False, snout_len=4, tail="bushy",
                                    tail_len=9, tail_w=4, tail_rot=-70, leg_fluff=0.2)),
    "malinois": ("shepherd", dict(leg=9, hind=8, chest_w=6, rear_w=5, tuck=1, tail="thin", tail_len=8, tail_rot=-60)),
    "kangal": ("molosser", dict(leg=9, jowls=False, ear="folded", ear_w=3, ear_h=3, snout_len=4, tail="curl", tail_w=3)),
    "greyhound": ("sighthound", dict(chest_h=8, deep=3, tuck=4, head_len=6, snout_len=5)),
    "mischling": ("retriever", dict(ear="tipped", ear_w=2, ear_h=3, tail="feather", fluff=0.15)),
}


def params(breed):
    arche, extra = BREEDS[breed]
    p = dict(BASE)
    p.update(ARCHETYPES[arche])
    p.update(extra)
    if p["hind"] is None:
        p["hind"] = p["leg"]
    if p["hind_w"] is None:
        p["hind_w"] = p["leg_w"]
    return p


# ------------------------------------------------------------------ Blender-Bausteine

KIND_COLORS = {
    "HEAD": (0.85, 0.62, 0.38, 1), "SNOUT": (0.55, 0.36, 0.22, 1), "EAR": (0.45, 0.28, 0.18, 1),
    "BODY": (0.80, 0.58, 0.36, 1), "LEG": (0.70, 0.50, 0.30, 1), "TAIL": (0.60, 0.42, 0.25, 1),
    "COLLAR": (0.85, 0.1, 0.1, 1), "NECK": (0.78, 0.55, 0.34, 1), "JAW": (0.50, 0.32, 0.20, 1),
    "UPPER_LEG": (0.74, 0.53, 0.32, 1), "PAW": (0.35, 0.25, 0.18, 1),
    "BRISKET": (0.86, 0.66, 0.44, 1), "THROAT": (0.88, 0.70, 0.50, 1), "BROW": (0.70, 0.48, 0.28, 1),
    "NOSE": (0.08, 0.06, 0.06, 1),
}


def material(kind):
    name = "PF_" + kind
    m = bpy.data.materials.get(name)
    if m is None:
        m = bpy.data.materials.new(name)
        m.use_nodes = True
        bsdf = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
        bsdf.inputs["Base Color"].default_value = KIND_COLORS[kind]
        bsdf.inputs["Roughness"].default_value = 0.9
        m.diffuse_color = KIND_COLORS[kind]
    return m


class Builder:
    def __init__(self, breed, coll, origin):
        self.breed = breed
        self.coll = coll
        self.origin = origin
        self.root = None

    def bone(self, name, parent, loc, rot=(0, 0, 0)):
        e = bpy.data.objects.new(f"{self.breed}.{name}", None)
        e.empty_display_type = "PLAIN_AXES"
        e.empty_display_size = 1.5
        e["pf_bone"] = name
        e.rotation_mode = "XZY"
        self.coll.objects.link(e)
        if parent is None:
            e.parent = self.root
        else:
            e.parent = parent
        e.location = loc
        e.rotation_euler = [math.radians(a) for a in rot]
        return e

    def cube(self, bone, kind, x0, y0, z0, w, d, h, inflate=0.0, len_from=0.0, len_to=1.0, front_leg=False, mane=False,
             inner=False):
        """Würfel in Knochen-Koordinaten: (x0, y0, z0) = Ecke mit kleinstem x/y/z, Größe w (x) × d (y) × h (z)."""
        bpy.ops.mesh.primitive_cube_add(size=1)
        c = bpy.context.active_object
        for col in c.users_collection:
            col.objects.unlink(c)
        self.coll.objects.link(c)
        c.name = f"{self.breed}.{bone['pf_bone']}.{kind}"
        c.parent = bone
        c.scale = (w + 2 * inflate, d + 2 * inflate, h + 2 * inflate)
        c.location = (x0 + w / 2, y0 + d / 2, z0 + h / 2)
        c["pf_kind"] = kind
        c["pf_size"] = [int(w), int(d), int(h)]
        c["pf_min"] = [float(x0), float(y0), float(z0)]
        c["pf_inflate"] = float(inflate)
        c["pf_len"] = [float(len_from), float(len_to)]
        c["pf_front_leg"] = bool(front_leg)
        c["pf_mane"] = bool(mane)
        c["pf_inner"] = bool(inner)   # Ohr-Innenseite zeigt nach vorn (Steh-/Kippohren)
        c.data.materials.append(material(kind))
        return c


def build_dog(breed, origin=(0, 0, 0)):
    p = params(breed)
    coll = bpy.data.collections.get(COLL)
    if coll is None:
        coll = bpy.data.collections.new(COLL)
        bpy.context.scene.collection.children.link(coll)
    b = Builder(breed, coll, origin)
    root = bpy.data.objects.new(f"{breed}.root", None)
    root.empty_display_type = "CUBE"
    root.empty_display_size = 0.5
    root["pf_breed"] = breed
    coll.objects.link(root)
    root.location = origin
    b.root = root

    fl = p["fluff"]
    lf = p["leg_fluff"]
    leg, hind = p["leg"], p["hind"]
    cw, ch, cl = p["chest_w"], p["chest_h"], p["chest_len"]
    rw, rl = p["rear_w"], p["rear_len"]
    deep, tuck, slope = p["deep"], p["tuck"], p["slope"]

    y_front = -(cl + rl) / 2.0          # Brust vorne
    y_mid = y_front + cl
    y_end = y_mid + rl
    chest_bot = leg - deep
    chest_top = chest_bot + ch
    rear_top = chest_top - slope
    rear_bot = max(hind, leg) + tuck - deep if tuck else min(chest_bot + 1, hind)
    rear_bot = min(rear_bot, rear_top - 3)

    hip_y = y_end - p["hind_w"] / 2.0 - 1
    hip = (0, hip_y, hind)
    # Körper-Knochen am Hüftgelenk (für die Sitz-Animation)
    body = b.bone("body", None, hip)
    hx, hy, hz = hip

    def bc(kind, x0, y0, z0, w, d, h, **kw):  # Würfel in Welt-Koordinaten an den Körper hängen
        return b.cube(body, kind, x0 - hx, y0 - hy, z0 - hz, w, d, h, **kw)

    total = cl + rl
    bc("BODY", -cw / 2, y_front, chest_bot, cw, cl, ch, inflate=fl, len_from=0.0, len_to=cl / total, mane=True)
    bc("BODY", -rw / 2, y_mid, rear_bot, rw, rl, rear_top - rear_bot, inflate=fl, len_from=cl / total, len_to=1.0)
    # Vorbrust: Brustbein steht vor, damit Brust und Hals rund ineinander übergehen (kein Kopf "auf dem Block")
    pw = max(2, cw - 2)
    pz0 = chest_bot + max(1, round(ch * 0.3))
    pz1 = chest_top - 1
    bc("BRISKET", -pw / 2, y_front - 1, pz0, pw, 2, max(1, pz1 - pz0), inflate=fl + 0.2 * p["bib"], mane=True)
    if p["ruff"]:
        # Brustfell (Halskrause sitzt zusätzlich am Hals)
        r = p["ruff"]
        bc("BODY", -(cw + r) / 2, y_front - 1 - r / 2, chest_top - 4, cw + r, 3 + r, 3 + r, inflate=fl + 0.2, len_from=0, len_to=0.15, mane=True)

    # Hals: kräftige, nach vorn geneigte Säule (Ansatz + Hals). Kehle vorn, Nackenlinie hinten.
    nh = p["neck_h"]
    nw = max(p["neck_w"] + 1, min(cw, p["head_w"]) - 1)
    nd = max(p["neck_len"] + 1, 4)
    lean = p["neck_lean"]
    base_w = min(nw + 1, cw)
    neck = b.bone("neck", body, (0 - hx, y_front + 1.5 - hy, chest_top - 3 - hz), (lean, 0, 0))
    b.cube(neck, "NECK", -base_w / 2, -(nd + 1) / 2, -1, base_w, nd + 1, 3, inflate=fl * 0.6)
    b.cube(neck, "NECK", -nw / 2, -nd / 2, 1, nw, nd, nh, inflate=fl * 0.6)
    # Kehle unten voller (läuft in die Vorbrust), Nacken unten flach in den Widerrist
    tw_ = max(2, nw - 1)
    b.cube(neck, "THROAT", -tw_ / 2, -nd / 2 - 1, -1, tw_, 1, max(2, round(nh * 0.55)) + 1, inflate=fl * 0.6)
    b.cube(neck, "NECK", -tw_ / 2, nd / 2, -1, tw_, 1, max(2, round(nh * 0.4)) + 1, inflate=fl * 0.6)
    ruff_top = nh - 1.5
    if p["ruff"]:
        r = p["ruff"]
        b.cube(neck, "NECK", -(nw + 1 + r) / 2, -(nd + r) / 2, -0.5, nw + 1 + r, nd + r, max(2, int(ruff_top + 0.5)),
               inflate=fl + 0.25)

    # Halsband oben am Hals, direkt unter dem Kopf
    collar = b.bone("collar", neck, (0, 0, nh - 1))
    b.cube(collar, "COLLAR", -nw / 2, -nd / 2, 0, nw, nd, 1, inflate=fl * 0.6 + 0.35)

    # Kopf: sitzt oben auf dem Hals und hebt dessen Neigung wieder auf
    hw, hh, hl = p["head_w"], p["head_h"], p["head_len"]
    head = b.bone("head", neck, (0, -1.5, nh + 0.5 - p["head_drop"]), (-lean, 0, 0))
    hy0 = -hl + 1
    b.cube(head, "HEAD", -hw / 2, hy0, -1, hw, hl, hh)
    sw, sh, sl = p["snout_w"], p["snout_h"], p["snout_len"]
    sz = -1 + p["snout_z"]
    two = sh >= 3 and sl >= 3            # Oberschnauze + Unterkiefer
    up_h = sh - 1 if two else sh
    up_z = sz + 1 if two else sz
    snout_top = up_z + up_h
    front = hy0 - sl
    tip_w = sw
    if p["muzzle"] == "pointed" and sl >= 3 and sw >= 3:
        # keilförmige Schnauze: das vorderste Stück ist schmaler und etwas flacher
        b.cube(head, "SNOUT", -sw / 2, front + 1, up_z, sw, sl - 1, up_h)
        tip_w = sw - 1
        b.cube(head, "SNOUT", -tip_w / 2, front, up_z, tip_w, 1, up_h, inflate=-0.15)
    else:
        b.cube(head, "SNOUT", -sw / 2, front, up_z, sw, sl, up_h)
    if two:
        jw = max(1, sw - 1)
        b.cube(head, "JAW", -jw / 2, front + 1, sz, jw, sl - 1, 1)
    if p["jowls"]:
        for sx in (-1, 1):
            b.cube(head, "SNOUT", sx * (sw / 2) - (1 if sx < 0 else 0), front + 1, -2 + p["snout_z"], 1, sl - 1, 2)
    if p["nose"]:
        # Nasenkuppe: sitzt vorn oben auf der Schnauze und steht ein wenig vor
        nsw = max(1, min(tip_w, sw - 1 if sw >= 3 else sw))
        b.cube(head, "NOSE", -nsw / 2, front - 0.3, snout_top - 0.85, nsw, 1, 1)
    if p["stop"]:
        # Augenbrauenwülste direkt über der Augenzeile (die Augen liegen in der Reihe über der Schnauze)
        ez = snout_top
        if ez + 2 <= hh - 1:
            inset = 1 if hw >= 8 else 0
            for sx in (-1, 1):
                x0 = -hw / 2 + inset if sx < 0 else hw / 2 - inset - 2
                b.cube(head, "BROW", x0, hy0 - 0.5, ez + 1, 2, 1, 1)
    if p["poodle"]:
        b.cube(head, "HEAD", -(hw - 2) / 2, hy0 + 1, hh - 1, hw - 2, hl - 2, 2, inflate=0.4)
    ears(b, head, p, hy0)

    # Beine: Unterschenkel, kräftiger Oberarm/Oberschenkel, Pfote (steht 1 nach vorn)
    lw, hwid = p["leg_w"], p["hind_w"]
    front_y = y_front + cl / 2.0
    fx = cw / 2 - lw / 2 - 0.5
    bx = rw / 2 - hwid / 2 - 0.25
    for name, sx in (("right_front_leg", -1), ("left_front_leg", 1)):
        bone = b.bone(name, body, (sx * fx - hx, front_y - hy, leg - hz))
        b.cube(bone, "LEG", -lw / 2, -lw / 2, -leg + 1, lw, lw, leg - 1, inflate=lf, front_leg=True)
        if leg >= 5:
            ua = max(2, round(leg * 0.4))
            b.cube(bone, "UPPER_LEG", -(lw + 1) / 2, -(lw + 1) / 2, -ua, lw + 1, lw + 1, ua + 1, inflate=lf, front_leg=True)
        b.cube(bone, "PAW", -lw / 2, -lw / 2 - 1, -leg, lw, lw + 1, 1, inflate=0.1 + lf, front_leg=True)
        if p["poodle"]:
            b.cube(bone, "LEG", -lw / 2, -lw / 2, -leg + 1, lw, lw, 2, inflate=0.7, front_leg=True)
    for name, sx in (("right_hind_leg", -1), ("left_hind_leg", 1)):
        bone = b.bone(name, None, (sx * bx, hip_y, hind))
        hk = p["hock"] if hind >= 6 else 0
        if hk:
            # Winkelung: Unterschenkel unter der Hüfte, Mittelfuß (unter dem Sprunggelenk) steht weiter hinten
            split = round(hind * 0.42)
            n = hind - 1
            b.cube(bone, "LEG", -hwid / 2, -hwid / 2, -hind + split, hwid, hwid, hind - split, inflate=lf,
                   len_from=0.0, len_to=(hind - split) / n)
            b.cube(bone, "LEG", -hwid / 2, -hwid / 2 + hk, -hind + 1, hwid, hwid, split, inflate=lf,
                   len_from=(n - split) / n, len_to=1.0)
        else:
            b.cube(bone, "LEG", -hwid / 2, -hwid / 2, -hind + 1, hwid, hwid, hind - 1, inflate=lf)
        if hind >= 5:
            th = max(2, round(hind * 0.4))
            b.cube(bone, "UPPER_LEG", -(hwid + 1) / 2, -hwid / 2 - 0.5, -th, hwid + 1, hwid + 2, th + 1, inflate=lf)
        b.cube(bone, "PAW", -hwid / 2, -hwid / 2 - 1 + hk, -hind, hwid, hwid + 1, 1, inflate=0.1 + lf)
        if p["poodle"]:
            b.cube(bone, "LEG", -hwid / 2, -hwid / 2, -hind + 1, hwid, hwid, 2, inflate=0.7)

    tail(b, body, p, (0 - hx, y_end - 0.5 - hy, rear_top - 1 - hz))
    return root


def ears(b, head, p, hy0):
    hw, hh, hl = p["head_w"], p["head_h"], p["head_len"]
    ew, eh = p["ear_w"], p["ear_h"]
    t = p["ear"]
    ey = hy0 + hl * 0.45 - ew / 2.0
    for sx in (-1, 1):
        side = "right" if sx < 0 else "left"
        if t == "floppy":
            # Hängeohr: Ansatz knickt über die Schädelkante, Behang hängt leicht abstehend, Spitze abgerundet
            ear = b.bone(f"{side}_ear", head, (sx * hw / 2, ey + 0.5, hh - 1), (0, -sx * p["ear_flare"], 0))
            x0 = -1 if sx < 0 else 0
            b.cube(ear, "EAR", -1, 0, -0.5, 2, ew, 1)
            b.cube(ear, "EAR", x0, 0, -(eh - 1), 1, ew, eh - 1)
            if ew >= 2:
                b.cube(ear, "EAR", x0, 0.5, -eh, 1, ew - 1, 1)
        elif t in ("erect", "huge", "bat", "tipped"):
            out = {"erect": 8, "huge": 22, "bat": 18, "tipped": 6}[t]
            base_x = sx * (hw / 2 - ew / 2 - (0 if t == "huge" else 0.5))
            ear = b.bone(f"{side}_ear", head, (base_x, ey + 0.5, hh - 1), (0, sx * out * -1, 0))
            # Stehohr: 2 tief an der Basis (von der Seite als Dreieck lesbar), Spitze 1 tief
            if t == "tipped":
                b.cube(ear, "EAR", -ew / 2, -1, 0, ew, 2, eh - 1, inner=True)
                b.cube(ear, "EAR", -ew / 2, -2, eh - 1, ew, 2, 1)
            elif t == "bat":
                b.cube(ear, "EAR", -ew / 2, -1, 0, ew, 2, eh - 1, inner=True)
                b.cube(ear, "EAR", -(ew - 1) / 2, -0.5, eh - 1, ew - 1, 1, 1, inner=True)
            else:
                b.cube(ear, "EAR", -ew / 2, -1, 0, ew, 2, max(1, eh - 2), inner=True)
                b.cube(ear, "EAR", -ew / 2, -0.5, max(1, eh - 2), ew, 1, 1, inner=True)
                tip = max(1, ew - 1)
                b.cube(ear, "EAR", -tip / 2 + sx * 0.5 * (ew - tip), -0.5, max(1, eh - 2) + 1, tip, 1, 1)
        elif t == "folded":
            x0 = sx * hw / 2 - (ew if sx < 0 else 0) + (-sx * 0.5)
            b.cube(head, "EAR", x0 + (0.5 if sx < 0 else -0.5), hy0 + 1, hh - 1, ew, 2, 1)
            b.cube(head, "EAR", x0 + (0.5 if sx < 0 else -0.5), hy0, hh - 1 - eh + 1, ew, 1, eh)
        elif t == "rose":
            x0 = sx * (hw / 2 - 1) - 1
            b.cube(head, "EAR", x0, hy0 + hl - 2, hh - 1, 2, 2, 1)


def tail(b, body, p, loc):
    t = p["tail"]
    tw, tl, rot = p["tail_w"], p["tail_len"], p["tail_rot"]
    fl = p["fluff"]

    def two_part(r1, r2, split, inf1, inf2, w2=None):
        tb = b.bone("tail", body, loc, (r1, 0, 0))
        seg = max(2, round(tl * split))
        b.cube(tb, "TAIL", -tw / 2, 0, -tw / 2, tw, seg, tw, inflate=inf1)
        t2 = b.bone("tail_tip", tb, (0, seg - 0.5, 0), (r2, 0, 0))
        w2 = w2 or tw
        b.cube(t2, "TAIL", -w2 / 2, 0, -w2 / 2, w2, max(1, tl - seg + 1), w2, inflate=inf2)
        return tb, t2, seg

    if t == "otter":
        # Otterrute: dicke Wurzel, verjüngt sich, Spitze leicht angehoben
        two_part(rot, 12, 0.55, fl * 0.6 + 0.1, fl * 0.6, max(1, tw - 1))
    elif t == "feather":
        tb, t2, seg = two_part(rot, 14, 0.55, fl * 1.3, fl * 1.2)
        b.cube(tb, "TAIL", -tw / 2, 1, -tw / 2 - 1, tw, seg - 1, 1, inflate=fl)
        b.cube(t2, "TAIL", -tw / 2, 0, -tw / 2 - 1, tw, max(1, tl - seg - 1), 1, inflate=fl)
    elif t == "bushy":
        # buschige Rute, hängt und biegt am Ende hakenförmig nach oben (Säbel)
        two_part(rot, 28, 0.6, fl * 1.3 + 0.1, fl * 1.3 + 0.2)
    elif t == "sickle":
        # Sichelrute (nordisch): steigt auf und krümmt sich über den Rücken
        two_part(rot, 55, 0.5, fl * 1.3, fl * 1.4)
    elif t == "thin":
        tb = b.bone("tail", body, loc, (rot, 0, 0))
        seg = max(3, tl // 2)
        b.cube(tb, "TAIL", -tw / 2, 0, -tw / 2, tw, seg, tw, inflate=-0.25 if tw > 1 else 0)
        t2 = b.bone("tail_tip", tb, (0, seg - 0.5, 0), (25, 0, 0))
        b.cube(t2, "TAIL", -tw / 2, 0, -tw / 2, tw, tl - seg, tw, inflate=-0.35 if tw > 1 else 0)
    elif t == "curl":
        # Ringelrute: steil hoch und auf den Rücken gerollt
        cw_ = min(tw, 3)
        tb = b.bone("tail", body, loc, (75, 0, 0))
        b.cube(tb, "TAIL", -cw_ / 2, 0, -cw_ / 2, cw_, 4, cw_, inflate=fl)
        t2 = b.bone("tail_tip", tb, (0, 3.5, 0), (110, 0, 0))
        b.cube(t2, "TAIL", -cw_ / 2, 0, -cw_ / 2, cw_, 4, cw_, inflate=fl * 1.4)
    elif t == "flag":
        tb = b.bone("tail", body, loc, (rot, 0, 0))
        b.cube(tb, "TAIL", -tw / 2, 0, -tw / 2, tw, tl, tw)
    elif t == "stub":
        tb = b.bone("tail", body, loc, (20, 0, 0))
        b.cube(tb, "TAIL", -1, 0, -1, 2, 2, 2, inflate=fl)
    elif t == "curly":
        tb = b.bone("tail", body, loc, (80, 0, 0))
        b.cube(tb, "TAIL", -tw / 2, 0, -tw / 2, tw, 2, tw)
        t2 = b.bone("tail_tip", tb, (0, 1.5, 0), (120, 0, 0))
        b.cube(t2, "TAIL", -tw / 2, 0, -tw / 2, tw, 2, tw)
    elif t == "pom":
        tb = b.bone("tail", body, loc, (45, 0, 0))
        b.cube(tb, "TAIL", -0.5, 0, -0.5, 1, 4, 1)
        b.cube(tb, "TAIL", -1.5, 3, -1.5, 3, 3, 3, inflate=0.4)


def clear():
    coll = bpy.data.collections.get(COLL)
    if coll:
        for o in list(coll.objects):
            bpy.data.objects.remove(o, do_unlink=True)


def build_all(breeds=None, spacing=(36, 44), per_row=8):
    clear()
    breeds = breeds or list(BREEDS)
    for i, br in enumerate(breeds):
        r, c = divmod(i, per_row)
        build_dog(br, (c * spacing[0], r * spacing[1], 0))
    return breeds


# ------------------------------------------------------------------ Export

def mc_rel(v):
    """Blender-Vektor (x, y nach hinten, z oben) -> Minecraft-Modellraum (x, y nach unten, z nach hinten)."""
    return [round(v[0], 4), round(-v[2], 4), round(v[1], 4)]


def export_dog(breed):
    root = bpy.data.objects[f"{breed}.root"]
    bones = []
    cubes_all = []

    def walk(obj, parent_name):
        for ch in sorted(obj.children, key=lambda o: o.name):
            if "pf_bone" in ch:
                name = ch["pf_bone"]
                if parent_name is None:
                    off = [round(ch.location[0], 4), round(24 - ch.location[2], 4), round(ch.location[1], 4)]
                else:
                    off = mc_rel(ch.location)
                rx, ry, rz = ch.rotation_euler
                entry = {"name": name, "parent": parent_name, "offset": off,
                         "rotation": [round(rx, 5), round(-rz, 5), round(ry, 5)], "cubes": []}
                for cu in sorted(ch.children, key=lambda o: o.name):
                    if "pf_kind" not in cu:
                        continue
                    w, d, h = cu["pf_size"]
                    x0, y0, z0 = cu["pf_min"]
                    c = {"kind": cu["pf_kind"], "origin": [x0, -(z0 + h), y0], "size": [w, h, d],
                         "inflate": round(cu["pf_inflate"], 3), "len": list(cu["pf_len"]),
                         "frontLeg": bool(cu["pf_front_leg"]), "mane": bool(cu["pf_mane"])}
                    if cu.get("pf_inner"):
                        c["inner"] = True
                    entry["cubes"].append(c)
                    cubes_all.append(c)
                bones.append(entry)
                walk(ch, name)

    walk(root, None)
    tw, th = pack_uv([c for c in cubes_all if c["kind"] != "COLLAR"])
    pack_uv([c for c in cubes_all if c["kind"] == "COLLAR"], width=tw, start_v=0, collar=True)
    p = params(breed)
    head = next(b for b in bones if b["name"] == "head")
    snout = next(c for c in head["cubes"] if c["kind"] == "SNOUT")
    mouth = [0.0, round(snout["origin"][1] + snout["size"][1] - 0.5, 3), round(snout["origin"][2] + 1.0, 3)]
    height, length = _measure(breed)
    data = {"breed": breed, "texture": [tw, th], "bones": bones,
            "rig": {"frontLeg": p["leg"], "hindLeg": p["hind"], "mouth": mouth, "height": height, "length": length}}
    # Posen wie im Spiel nachrechnen (dog_rig.py)
    import sys
    if _HERE not in sys.path:
        sys.path.insert(0, _HERE)
    import importlib
    import dog_rig
    importlib.reload(dog_rig)
    dog_rig.fit(data)       # Halskrause/Hängerute minimal versetzen, damit Kopf und Rute frei schwingen
    dog_rig.tune(data)      # Korrekturwerte gegen Clipping (Schnüffeln, Kopf senken/drehen, Sitzen, Wedeln)
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(os.path.join(OUT_DIR, f"{breed}.json"), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=1)
    return data


def _measure(breed):
    """Höhe (Oberkante Kopf) und Länge (Brust/Hals/Kopf bis Hinterteil, ohne Schnauze) in Pixeln, ohne Fell-Aufschlag."""
    import mathutils
    root = bpy.data.objects[f"{breed}.root"]
    top, ys = 0.0, []
    for o in root.children_recursive:
        kind = o.get("pf_kind")
        if kind not in ("HEAD", "BODY", "NECK"):
            continue
        x0, y0, z0 = o["pf_min"]
        w, d, h = o["pf_size"]
        m = o.parent.matrix_world
        for cx in (x0, x0 + w):
            for cy in (y0, y0 + d):
                for cz in (z0, z0 + h):
                    v = m @ mathutils.Vector((cx, cy, cz)) - root.matrix_world.translation
                    ys.append(v.y)
                    if kind == "HEAD":
                        top = max(top, v.z)
    return round(top, 3), round(max(ys) - min(ys), 3)


def pack_uv(cubes, width=64, start_v=0, collar=False):
    """Einfache Regal-Packung der Box-UVs (Netz: Breite 2·(w+d), Höhe d+h)."""
    if not cubes:
        return width, 32
    items = sorted(cubes, key=lambda c: -(c["size"][2] + c["size"][1]))
    while True:
        x = y = 0
        row_h = 0
        ok = True
        for c in items:
            w, h, d = c["size"]
            fw, fh = 2 * (w + d), d + h
            if fw > width:
                ok = False
                break
            if x + fw > width:
                x = 0
                y += row_h
                row_h = 0
            c["uv"] = [x, start_v + y]
            x += fw
            row_h = max(row_h, fh)
        if ok:
            total = y + row_h
            if collar:
                return width, total
            height = 16
            while height < total:
                height *= 2
            if height > width * 2:
                width *= 2
                continue
            return width, height
        width *= 2


def export_all():
    bpy.context.view_layer.update()
    out = []
    for br in BREEDS:
        if bpy.data.objects.get(f"{br}.root"):
            d = export_dog(br)
            out.append(f"{br}:{d['texture'][0]}x{d['texture'][1]}")
    return out


# ------------------------------------------------------------------ Vorschau

def solo(breeds):
    keep = set()
    for br in breeds:
        r = bpy.data.objects[f"{br}.root"]
        keep.add(r.name)
        keep.update(o.name for o in r.children_recursive)
    for o in bpy.data.collections[COLL].objects:
        hide = o.name not in keep
        o.hide_viewport = hide
        o.hide_render = hide


def render_tiles(breeds, out_dir, size=320, views=((1.0, -0.8, 0.45), (1.0, 0.0, 0.05)), color_type="MATERIAL"):
    """Rendert jede Rasse einzeln (Workbench, orthografisch) als PNG: <out_dir>/<rasse>_<n>.png"""
    import mathutils
    os.makedirs(out_dir, exist_ok=True)
    sc = bpy.context.scene
    cam = bpy.data.objects.get("PF_Cam")
    if cam is None:
        cam = bpy.data.objects.new("PF_Cam", bpy.data.cameras.new("PF_Cam"))
        sc.collection.objects.link(cam)
    cam.data.type = "ORTHO"
    sc.camera = cam
    sc.render.engine = "BLENDER_WORKBENCH"
    sc.display.shading.light = "STUDIO"
    sc.display.shading.color_type = color_type
    sc.display.shading.show_shadows = True
    sc.render.resolution_x = size
    sc.render.resolution_y = size
    sc.render.film_transparent = False
    files = []
    for br in breeds:
        solo([br])
        root = bpy.data.objects[f"{br}.root"]
        center = root.matrix_world.translation + mathutils.Vector((0, 0, 10))
        for i, v in enumerate(views):
            d = mathutils.Vector(v).normalized()
            cam.location = center + d * 80
            cam.rotation_euler = (-d).to_track_quat("-Z", "Y").to_euler()
            cam.data.ortho_scale = 34
            sc.render.filepath = os.path.join(out_dir, f"{br}_{i}.png")
            bpy.ops.render.render(write_still=True)
            files.append(sc.render.filepath)
    for o in bpy.data.collections[COLL].objects:
        o.hide_viewport = False
        o.hide_render = False
    return files


# ------------------------------------------------------------------ Textur-Vorschau (prüft UVs + gemalte Texturen)

TEX_DIR = os.path.join(os.path.dirname(OUT_DIR.rstrip("/\\")), "textures", "entity", "dogmodel")


def _cube_objects(breed):
    """Würfel-Objekte in derselben Reihenfolge wie export_dog sie schreibt."""
    out = []

    def walk(obj):
        for ch in sorted(obj.children, key=lambda o: o.name):
            if "pf_bone" in ch:
                for cu in sorted(ch.children, key=lambda o: o.name):
                    if "pf_kind" in cu:
                        out.append(cu)
                walk(ch)

    walk(bpy.data.objects[f"{breed}.root"])
    return out


def _tex_material(path, name, tint=None):
    mat = bpy.data.materials.get(name) or bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    tex = nt.nodes.new("ShaderNodeTexImage")
    img = bpy.data.images.load(path, check_existing=True)
    img.reload()
    tex.image = img
    tex.interpolation = "Closest"
    if tint:
        mix = nt.nodes.new("ShaderNodeMixRGB")
        mix.blend_type = "MULTIPLY"
        mix.inputs[0].default_value = 1.0
        mix.inputs[2].default_value = (*tint, 1)
        nt.links.new(tex.outputs[0], mix.inputs[1])
        nt.links.new(mix.outputs[0], bsdf.inputs[0])
    else:
        nt.links.new(tex.outputs[0], bsdf.inputs[0])
    nt.links.new(bsdf.outputs[0], out.inputs[0])
    return mat


def texture_preview(breed, mood="tame"):
    with open(os.path.join(OUT_DIR, f"{breed}.json"), encoding="utf-8") as f:
        data = json.load(f)
    cubes = [c for b in data["bones"] for c in b["cubes"]]
    objs = _cube_objects(breed)
    assert len(cubes) == len(objs), (len(cubes), len(objs))
    tw, th = data["texture"]
    body_mat = _tex_material(os.path.join(TEX_DIR, f"{breed}_{mood}.png"), f"PF_{breed}_{mood}")
    collar_mat = _tex_material(os.path.join(TEX_DIR, "collar.png"), "PF_collar", tint=(0.75, 0.12, 0.12))
    for c, o in zip(cubes, objs):
        u, v = c["uv"]
        w, h, d = c["size"]
        tw_, th_ = (64, 64) if c["kind"] == "COLLAR" else (tw, th)
        me = o.data.copy()
        o.data = me
        me.materials.clear()
        me.materials.append(collar_mat if c["kind"] == "COLLAR" else body_mat)
        uvl = me.uv_layers.active or me.uv_layers.new()
        for poly in me.polygons:
            n = poly.normal
            for li in poly.loop_indices:
                co = me.vertices[me.loops[li].vertex_index].co
                fx, fy, fz = co.x + 0.5, 0.5 - co.z, co.y + 0.5  # MC-Anteile (x, y nach unten, z nach hinten)
                if n.z > 0.5:
                    pu, pv = u + d + fx * w, v + (1 - fz) * d
                elif n.z < -0.5:
                    pu, pv = u + d + w + fx * w, v + (1 - fz) * d
                elif n.x < -0.5:
                    pu, pv = u + (1 - fz) * d, v + d + fy * h
                elif n.y < -0.5:
                    pu, pv = u + d + fx * w, v + d + fy * h
                elif n.x > 0.5:
                    pu, pv = u + d + w + fz * d, v + d + fy * h
                else:
                    pu, pv = u + 2 * d + w + (1 - fx) * w, v + d + fy * h
                uvl.data[li].uv = (pu / tw_, 1 - pv / th_)
    return len(objs)


def render_textured(breeds, out_dir, size=300, mood="tame"):
    for br in breeds:
        texture_preview(br, mood)
    return render_tiles(breeds, out_dir, size=size, color_type="TEXTURE")


# ------------------------------------------------------------------ Hintergrund-Aufruf

def _main():
    import sys
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    if not argv:
        return
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)
    breeds = build_all()
    if argv[0] == "export":
        print("PF_EXPORT", export_all())
    elif argv[0] == "previews":
        out = argv[1]
        only = argv[2].split(",") if len(argv) > 2 else breeds
        render_textured(only, out, size=int(os.environ.get("PF_SIZE", "420")))
        print("PF_PREVIEWS", out)


if __name__ == "__main__":
    _main()
