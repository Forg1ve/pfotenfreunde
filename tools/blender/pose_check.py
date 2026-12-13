"""
Pfotenfreunde – alle Würfel-Hundemodelle in den Spiel-Posen auf Durchdringungen prüfen.

    python pose_check.py [Modellordner] [Schwelle in Pixeln]

Posen wie DogModel.java: Stehen, Rennen (4 Schrittphasen, volle Geschwindigkeit, Rute schwingt mit), Wedeln,
Kopf drehen/heben/senken, Sitzen, Schnüffeln. Geprüft wird Kopf gegen Vorderbeine und Rumpf, Ohren gegen Hals,
Rute gegen Hinterbeine und alles gegen den Boden. Ausgabe: größte Eindringtiefe je Rasse und Paar (in Modellpixeln).
"""
import json
import math
import os
import sys

from dog_rig import GROUND, Rig, corners, load, model_dir, penetration

HEAD = {"head", "left_ear", "right_ear"}
NECK = {"neck", "collar"}
FRONT = {"right_front_leg", "left_front_leg"}
HIND = {"right_hind_leg", "left_hind_leg"}
TAIL = {"tail", "tail_tip"}


def poses():
    out = {"stehen": {}}
    for deg in (0, 90, 180, 270):
        out[f"rennen_{deg}"] = dict(run=math.radians(deg))
    out["wedeln_l"] = dict(wag=0.45)
    out["wedeln_r"] = dict(wag=-0.45)
    for yaw in (-1.05, 1.05):
        for pitch in (-0.5, 0.6):
            out[f"kopf_{yaw:+.1f}_{pitch:+.1f}"] = dict(head=(pitch, yaw))
    out["sitzen"] = dict(sit=True)
    out["sitzen_kopf"] = dict(sit=True, head=(0.6, 1.05))
    out["schnueffeln"] = dict(sniff=1.0)
    out["schnueffeln_kopf"] = dict(sniff=1.0, head=(0.0, 0.6))
    return out


def check(data):
    rig = Rig(data)
    worst = {}

    def note(key, depth, pose):
        if depth > worst.get(key, (0, ""))[0]:
            worst[key] = (round(float(depth), 2), pose)
        if pose == "stehen" and depth > worst.get(key + "@stehen", (0, ""))[0]:
            worst[key + "@stehen"] = (round(float(depth), 2), pose)

    for name, kw in poses().items():
        boxes = rig.boxes(rig.apply(rig.base_pose(), **kw))
        head = [b for b in boxes if b[0] in HEAD and b[1] != "COLLAR"]
        ears = [b for b in boxes if b[1] == "EAR"]
        neck = [b for b in boxes if b[0] in NECK and b[1] != "COLLAR"]
        front = [b for b in boxes if b[0] in FRONT]
        hind = [b for b in boxes if b[0] in HIND]
        body = [b for b in boxes if b[0] == "body" and b[1] in ("BODY", "BRISKET")]
        tail = [b for b in boxes if b[0] in TAIL]
        for a in head:
            for b in front:
                note("kopf-vorderbein", penetration(a, b), name)
            for b in body:
                note("kopf-rumpf", penetration(a, b), name)
        for a in ears:
            for b in neck:
                note("ohr-hals", penetration(a, b), name)
        for a in tail:
            for b in hind:
                note("rute-hinterbein", penetration(a, b), name)
        low = max(corners(b)[:, 1].max() for b in boxes if b[1] != "COLLAR")
        note("boden", low - GROUND, name)
    return worst


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else model_dir()
    limit = float(sys.argv[2]) if len(sys.argv) > 2 else 0.5
    res = {}
    for f in sorted(os.listdir(folder)):
        if f.endswith(".json"):
            res[f[:-5]] = check(load(os.path.join(folder, f)))
    keys = ["kopf-vorderbein", "kopf-rumpf", "ohr-hals", "rute-hinterbein", "boden"]
    print("Werte: größte Eindringtiefe in Modellpixeln (+ Zuwachs gegenüber dem Stehen), ! = Zuwachs über der Schwelle")
    print("%-13s" % "rasse" + "".join("%24s" % k for k in keys))
    bad = 0
    for br, w in res.items():
        row = ""
        for k in keys:
            d, pose = w.get(k, (0, ""))
            rest = w.get(k + "@stehen", (0, ""))[0] if k != "boden" else 0.0
            grow = d - rest
            flag = "!" if grow > limit else " "
            bad += grow > limit
            row += "%24s" % (f"{d:.2f}(+{grow:.2f}){flag}{pose[:9]}" if d else "-")
        print("%-13s" % br + row)
    print(f"Zuwachs über {limit} px: {bad}")
    json.dump(res, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pose_check_last.json"), "w"), indent=1)


if __name__ == "__main__":
    main()
