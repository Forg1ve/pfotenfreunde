"""
Pfotenfreunde – Posen der Würfel-Hundemodelle genau wie im Spiel nachrechnen (ohne Blender).

Spiegelt DogModel.java: Knochen = ModelPart (Versatz in Modellpixeln, Drehung ZYX wie JOML rotationZYX,
Skalierung), Modellraum y nach unten, Kopf bei -z, Boden bei y = 24. Wird von dog_shapes.py (Schnüffel-Winkel
beim Export) und pose_check.py (Durchdringungs-Prüfung aller Posen) benutzt.
"""
import json
import math
import os

import numpy as np

GROUND = 24.0


def rot_zyx(x, y, z):
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return rz @ ry @ rx


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


class Rig:
    """Ein exportiertes Modell mit allen Knochen; pose() liefert die Würfel als orientierte Quader im Modellraum."""

    def __init__(self, data):
        self.data = data
        self.bones = {b["name"]: b for b in data["bones"]}
        self.order = [b["name"] for b in data["bones"]]
        rig = data["rig"]
        self.front_leg, self.hind_leg = rig["frontLeg"], rig["hindLeg"]
        body = self.bones.get("body")
        fl = self.bones.get("right_front_leg")
        # Sitzen: dieselben Formeln wie im Konstruktor von DogModel
        self.sit_drop = max(0.0, self.hind_leg - 2.5)
        fl_y = fl["offset"][1] if fl else 0.0
        fl_z = fl["offset"][2] if fl else -8.0
        dz = max(3.0, -fl_z)
        sin_t = min(max(self.sit_drop / dz, 0.0), 0.78)
        self.sit_pitch = math.asin(sin_t)
        body_y = body["offset"][1] if body else 24 - self.hind_leg
        y_rot = fl_y * math.cos(self.sit_pitch) + fl_z * math.sin(self.sit_pitch)
        shoulder = 24 - (body_y + self.sit_drop + y_rot)
        self.front_tilt = math.acos(min(max(shoulder / max(1.0, self.front_leg), 0.0), 1.0))
        self.hind_fold = min(max(5.5 / max(1.0, self.hind_leg), 0.45), 1.0)

    def base_pose(self):
        """Ruhepose: je Knochen [x, y, z, xRot, yRot, zRot, xScale, yScale, zScale]."""
        return {n: [*b["offset"], *b["rotation"], 1.0, 1.0, 1.0] for n, b in self.bones.items()}

    def apply(self, pose, run=None, wag=0.0, head=(0.0, 0.0), sit=False, sniff=0.0, roll=0.0):
        """
        Bewegungen wie DogModel.setupAnim. run = Schrittphase (Bogenmaß) bei voller Geschwindigkeit, wag = Wedeln,
        head = (Nicken, Drehen) in Bogenmaß, sniff = 0..1. Modelle ab 1.3 bringen Korrekturwerte im "rig" mit
        (headDown, sitTail, sitLift, wagLift, sniff, yawLift, sitNeck, earSwing); ältere Modelle laufen mit dem alten
        Verhalten.
        """
        rig = self.data["rig"]
        new = "sitTail" in rig

        def add(n, i, v):
            if n in pose:
                pose[n][i] += v
        tail_wag = wag
        if run is not None and not sit:
            amp = 1.2
            for n, ph in (("right_hind_leg", 0), ("left_hind_leg", math.pi), ("right_front_leg", math.pi), ("left_front_leg", 0)):
                if n in pose:
                    pose[n][3] = math.cos(run + ph) * amp
            tail_wag += math.cos(run) * 1.4
        add("tail", 4, tail_wag)
        wag_amp = 1.4 if (run is not None and not sit) else abs(wag)     # wie DogModel: nach Ausschlag, nicht je Schwung
        if new and wag_amp:
            add("tail", 3, rig["wagLift"] * min(1.0, wag_amp / 0.45))
        pitch, yaw = head
        if new:
            pitch = min(pitch, rig["headDownSit"] if sit else rig["headDown"]) * (1 - sniff)
            if pitch > 0 and "neck" in pose:
                add("neck", 3, pitch * 0.5)
                add("head", 3, pitch * 0.5)
            else:
                add("head", 3, pitch)
        else:
            add("head", 3, pitch)
        yaw *= 1 - 0.6 * sniff
        add("head", 4, yaw)
        if new:
            add("head", 1, -rig["yawLift"] * abs(yaw))     # Hals streckt sich beim Umschauen etwas
            for n, k in zip(("left_ear", "right_ear"), rig["earSwing"]):
                add(n, 5, k * abs(yaw))
        add("body", 5, roll)
        if sniff and "neck" in pose:
            s = rig.get("sniff", [0.5, 0.3])
            add("neck", 3, s[0] * sniff)
            add("head", 3, s[1] * sniff)
        if sit:
            add("body", 1, self.sit_drop)
            add("body", 3, -self.sit_pitch)
            lift = rig.get("sitLift", [0.0, 0.0]) if new else [0.0, 0.0]
            for n in ("right_hind_leg", "left_hind_leg"):
                if n in pose:
                    pose[n][1] += self.sit_drop - lift[1]
                    pose[n][3] = -1.45
                    pose[n][2] -= 1.0
                    pose[n][7] = self.hind_fold
            for n in ("right_front_leg", "left_front_leg"):
                if n in pose:
                    pose[n][3] = self.sit_pitch - self.front_tilt
                    pose[n][1] -= lift[0]
            add("head", 3, self.sit_pitch * 0.85)
            if new and "neck" in pose:
                add("neck", 3, rig["sitNeck"])
                add("head", 3, -rig["sitNeck"])
            add("tail", 3, rig["sitTail"] if new else self.sit_pitch * 0.4 - 0.25)
        return pose

    def world(self, pose):
        """Welt-Matrizen (4×4) aller Knochen."""
        out = {}
        for n in self.order:
            b = self.bones[n]
            x, y, z, rx, ry, rz, sx, sy, sz = pose[n]
            m = np.eye(4)
            m[:3, :3] = rot_zyx(rx, ry, rz) @ np.diag([sx, sy, sz])
            m[:3, 3] = [x, y, z]
            parent = b.get("parent")
            out[n] = (out[parent] @ m) if parent else m
        return out

    def boxes(self, pose):
        """Alle Würfel als (Knochen, Art, Mittelpunkt, Achsen 3×3 (Spalten), halbe Kantenlängen)."""
        w = self.world(pose)
        res = []
        for n in self.order:
            m = w[n]
            for c in self.bones[n]["cubes"]:
                o = np.array(c["origin"], float)
                s = np.array(c["size"], float)
                inf = float(c.get("inflate", 0.0))
                center_local = o + s / 2
                half = s / 2 + inf
                center = m[:3, :3] @ center_local + m[:3, 3]
                axes = m[:3, :3]
                # Skalierung steckt in den Achsen: auf Einheitslänge bringen, in die halben Längen übernehmen
                lens = np.linalg.norm(axes, axis=0)
                res.append((n, c["kind"], center, axes / lens, half * lens))
        return res


def corners(box):
    _, _, c, ax, h = box
    out = []
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                out.append(c + ax @ (h * np.array([sx, sy, sz])))
    return np.array(out)


def penetration(a, b):
    """Eindringtiefe zweier orientierter Quader (Trennachsen-Test); 0 = berühren sich nicht."""
    _, _, ca, aa, ha = a
    _, _, cb, ab, hb = b
    t = cb - ca
    axes = [aa[:, i] for i in range(3)] + [ab[:, i] for i in range(3)]
    for i in range(3):
        for j in range(3):
            v = np.cross(aa[:, i], ab[:, j])
            if np.linalg.norm(v) > 1e-6:
                axes.append(v / np.linalg.norm(v))
    depth = 1e9
    for ax in axes:
        ra = np.sum(np.abs(aa.T @ ax) * ha)
        rb = np.sum(np.abs(ab.T @ ax) * hb)
        o = ra + rb - abs(t @ ax)
        if o <= 0:
            return 0.0
        depth = min(depth, o)
    return depth


def sniff_angles(data, clearance=1.0, head_share=0.45, limit=0.95, tol=0.6):
    """
    Hals-/Kopfwinkel fürs Schnüffeln: Nase bis knapp über den Boden (clearance Pixel), höchstens `limit` rad am Hals,
    und nur so weit, wie Kopf/Ohren nicht in Brust oder Vorderbeine tauchen.
    """
    rig = Rig(data)
    if "neck" not in rig.bones:
        return [0.0, 0.0]
    base = _head_clip(rig)
    best = 0.0
    for i in range(1, int(limit * 100) + 1):
        d = i / 100.0
        data["rig"]["sniff"] = [d, d * head_share]
        p = rig.apply(rig.base_pose(), sniff=1.0)
        bx = rig.boxes(p)
        low = max(corners(b)[:, 1].max() for b in bx if b[0] == "head" and b[1] in ("SNOUT", "JAW", "NOSE", "HEAD"))
        if low > GROUND - clearance or (i % 5 == 0 and _head_clip(rig, sniff=1.0) > max(tol, base + 0.15)):
            break
        best = d
    return [round(best, 3), round(best * head_share, 3)]


def model_dir():
    here = os.path.dirname(os.path.abspath(__file__))
    return os.path.normpath(os.path.join(here, "..", "..", "src", "main", "resources", "assets", "pfotenfreunde", "dogmodels"))


HEAD_GROUP = ("head", "left_ear", "right_ear")
LIMBS_FRONT = ("right_front_leg", "left_front_leg")
LIMBS_HIND = ("right_hind_leg", "left_hind_leg")


def _lowest(boxes, bones):
    return max(corners(b)[:, 1].max() for b in boxes if b[0] in bones) - GROUND


def _head_clip(rig, **kw):
    bx = rig.boxes(rig.apply(rig.base_pose(), **kw))
    head = [b for b in bx if b[0] in HEAD_GROUP]
    other = [b for b in bx if (b[0] == "body" and b[1] in ("BODY", "BRISKET")) or b[0] in LIMBS_FRONT]
    return max((penetration(a, b) for a in head for b in other), default=0.0)


def _tail_clip(rig, **kw):
    bx = rig.boxes(rig.apply(rig.base_pose(), **kw))
    tail = [b for b in bx if b[0] in ("tail", "tail_tip")]
    legs = [b for b in bx if b[0] in LIMBS_HIND]
    return max((penetration(a, b) for a in tail for b in legs), default=0.0)


def fit(data, tol=0.3):
    """
    Kleine Proportions-Korrekturen an Aufsätzen, bevor die Animationswerte bestimmt werden (UVs bleiben gleich):
    die Halskrause rutscht so weit tiefer, dass der Kopf beim Umschauen nicht hineinschwenkt (höchstens 2 Pixel),
    und buschige Hängeruten hängen etwas weiter hinten, statt zwischen den Keulen zu stecken (höchstens 0,35 rad).
    """
    r = Rig(data)
    body = r.bones.get("body")
    ruffs = [c for c in body["cubes"] if c["kind"] == "BODY" and c.get("mane")][1:] if body else []
    if ruffs and "neck" in r.bones:
        rig = data["rig"]
        keep = {k: rig.get(k) for k in ("sitTail",)}
        rig.pop("sitTail", None)                       # alte Bewegungen: ohne Korrekturwerte rechnen
        for c in ruffs:
            y0 = c["origin"][1]
            for i in range(5):
                c["origin"][1] = y0 + i * 0.5
                if max(_head_clip(r, head=(0.0, y)) for y in (-1.05, 0.0, 1.05)) <= tol:
                    break
        for k, v in keep.items():
            if v is not None:
                rig[k] = v
    tail = r.bones.get("tail")
    if tail:
        x0 = tail["rotation"][0]
        for i in range(8):
            tail["rotation"][0] = round(x0 + i * 0.05, 5)
            if _tail_clip(r) <= tol:
                break
    return data


def tune(data, tol=0.3, fur_tol=0.6):
    """
    Korrekturwerte gegen Clipping in den Spiel-Animationen, in data["rig"] eingetragen:
    sniff (Hals/Kopf beim Schnüffeln), headDown/headDownSit (wie weit der Kopf nach unten nicken darf),
    sitTail (Rute im Sitzen auf den Boden statt hinein), sitLift (Vorder-/Hinterpfoten im Sitzen auf den Boden),
    wagLift (Rute hebt sich beim Wedeln, damit sie nicht in die Oberschenkel schlägt).
    """
    rig = data["rig"]
    rig["sniff"] = sniff_angles(data)
    r = Rig(data)
    rig.update({"headDown": 0.7, "headDownSit": 0.7, "sitTail": r.sit_pitch * 0.4 - 0.25, "sitLift": [0.0, 0.0],
                "wagLift": 0.0, "yawLift": 0.0, "sitNeck": 0.0, "earSwing": [0.0, 0.0]})
    has_neck = "neck" in r.bones
    yaws = (-1.05, 1.05)
    # Kopf drehen: breite Köpfe schwenken mit der Hinterkante in die Schultern – der Hals streckt sich dabei etwas
    # (höchstens ~1,5 Pixel bei 60°)
    if has_neck:
        for i in range(8):
            rig["yawLift"] = round(i * 0.2, 2)
            if max(_head_clip(r, head=(p, y)) for y in yaws for p in (0.0, -0.5)) <= tol:
                break
    # Sitzen: Hals etwas nach vorn, Kopf bleibt waagerecht – sonst rückt der Kopf beim Hochkippen der Brust zu nah
    # an die Schultern
    if has_neck:
        stand = max(_head_clip(r, head=(0.0, y)) for y in (0.0,) + yaws)
        best = (1e9, 0.0)
        for i in range(11):
            rig["sitNeck"] = round(i * 0.05, 3)
            c = max(_head_clip(r, sit=True, head=(0.0, y)) for y in (0.0,) + yaws)
            if c < best[0] - 0.05:
                best = (c, rig["sitNeck"])
            if c <= max(tol, stand + 0.1):
                break
        rig["sitNeck"] = best[1]
    # Hängeohren schwingen beim Kopfdrehen etwas nach außen, statt in den Hals zu tauchen
    ears = []
    for n in ("left_ear", "right_ear"):
        b = r.bones.get(n)
        if not b or not b["cubes"]:
            ears.append(0.0)
            continue
        hang = sum(c["origin"][1] + c["size"][1] / 2 for c in b["cubes"]) / len(b["cubes"])
        ears.append(0.0 if hang <= 0 else (-1.0 if b["offset"][0] > 0 else 1.0))
    if any(ears):
        def ear_clip():
            out = 0.0
            for y in yaws:
                bx = r.boxes(r.apply(r.base_pose(), head=(0.0, y)))
                e = [b for b in bx if b[1] == "EAR"]
                o = [b for b in bx if b[0] in ("neck", "collar", "body") and b[1] != "COLLAR"]
                out = max([out] + [penetration(a, b) for a in e for b in o])
            return out
        for k in (0.0, 0.1, 0.2, 0.3, 0.4, 0.5):
            rig["earSwing"] = [round(s * k, 3) for s in ears]
            if ear_clip() <= tol:
                break
    has_tail = "tail" in r.bones
    # Rute im Sitzen: so wenig wie möglich anheben, bis sie knapp über dem Boden liegt
    if has_tail:
        d = rig["sitTail"]
        for _ in range(60):
            rig["sitTail"] = round(d, 3)
            if _lowest(r.boxes(r.apply(r.base_pose(), sit=True)), ("tail", "tail_tip")) <= -0.15:
                break
            d += 0.05
    # Pfoten im Sitzen genau auf den Boden
    bx = r.boxes(r.apply(r.base_pose(), sit=True))
    rig["sitLift"] = [round(float(max(0.0, _lowest(bx, LIMBS_FRONT) + 0.02)), 3),
                      round(float(max(0.0, _lowest(bx, LIMBS_HIND) + 0.02)), 3)]
    # Rute beim Wedeln und Rennen anheben, bis sie die Hinterbeine nicht mehr trifft
    if has_tail:
        # beim Wedeln hebt sich die Rute (wie beim echten Hund) – höchstens 0,7 rad
        for i in range(15):
            rig["wagLift"] = round(i * 0.05, 3)
            worst = max([_tail_clip(r, wag=w) for w in (0.45, -0.45)] + [_tail_clip(r, run=math.radians(a)) for a in (0, 180)])
            if worst <= tol:
                break
    # Kopf nach unten: so weit, bis Kinn/Ohren in Brust oder Vorderbeine tauchen würden
    for key, sit in (("headDown", False), ("headDownSit", True)):
        base = max(_head_clip(r, sit=sit, head=(0.0, y)) for y in (0.0, -1.05, 1.05))
        best = 0.0
        for i in range(1, 36):
            p = i * 0.02
            rig[key] = p
            if max(_head_clip(r, sit=sit, head=(p, y)) for y in (0.0, -1.05, 1.05)) > max(fur_tol, base + 0.15):
                break
            best = p
        rig[key] = round(float(best), 3)
    return rig
