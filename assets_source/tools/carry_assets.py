"""
Caixas, bolsa, maletas e prateleira de metal: texturas, modelos (corpo, tampa e item), receitas e estados.
Os .bbmodel editáveis ficam em assets_source/blockbench/blocks.

Uso: python carry_assets.py
"""
import json
import os

from PIL import Image, ImageDraw

import generate_assets as G
from recorder_assets import tex, noise, DATA
from tableware_assets import recipe, emit

CRATES = {"gray": ((122, 126, 130), (214, 176, 44)), "blue": ((52, 92, 150), (228, 226, 214)), "red": ((158, 48, 42), (232, 222, 196)),
          "orange": ((206, 108, 34), (40, 40, 44)), "beige": ((196, 178, 140), (122, 78, 44))}


def path(kind, name):
    return os.path.join(G.ASSETS, "models", kind, name + ".json")


def tint(name, textures):
    """Marca como tingíveis as faces que usam estas texturas."""
    m = json.load(open(path("block", name), encoding="utf-8"))
    keys = {"#" + k for k, v in m["textures"].items() if any(v.endswith(":" + t) for t in textures)}
    for e in m["elements"]:
        for f in e["faces"].values():
            if f["texture"] in keys:
                f["tintindex"] = 0
    G.write_json(path("block", name), m)


def ribbed(rgb, seed):
    """Plástico ou chapa com nervuras verticais."""
    i = noise(rgb, seed, 0.03)
    p = i.load()
    for x in range(16):
        k = 0.86 if x % 4 == 0 else 1.08 if x % 4 == 1 else 1
        for y in range(16):
            p[x, y] = tuple(min(255, int(c * k)) for c in p[x, y][:3]) + (255,)
    return i


def textures():
    for n, (base, stripe) in CRATES.items():
        tex(f"block/cr_{n}", ribbed(base, 1200 + len(n)))
        tex(f"block/cr_{n}_rim", noise(tuple(int(c * 0.78) for c in base), 1210 + len(n), 0.03))
        tex(f"block/cr_{n}_stripe", noise(stripe, 1220 + len(n), 0.03))
    plate = noise((236, 232, 218), 1230, 0.02)
    d = ImageDraw.Draw(plate)
    for y in range(1, 16, 3):
        d.line([(1, y), (14 if y % 2 else 10, y)], fill=(150, 146, 136, 255))
    tex("block/cr_plate", plate)
    tex("block/cr_inner", noise((58, 58, 62), 1231, 0.05))
    # couro claro: a cor vem do tingimento
    leather = noise((226, 226, 226), 1232, 0.05)
    tex("block/cs_leather", leather)
    seam = leather.copy()
    d = ImageDraw.Draw(seam)
    for x in range(0, 16, 2):
        d.point((x, 1), fill=(150, 150, 150, 255))
        d.point((x, 14), fill=(150, 150, 150, 255))
    tex("block/cs_leather_seam", seam)
    tex("block/cs_lining", noise((92, 34, 38), 1233, 0.06))
    tex("block/cs_brass", noise((206, 168, 78), 1234, 0.06))
    tex("block/cs_white", noise((232, 234, 236), 1235, 0.015))
    tex("block/cs_steel", noise((158, 164, 172), 1236, 0.03))
    tex("block/cs_foam", noise((52, 54, 60), 1237, 0.09))
    tex("block/cs_dark", noise((40, 38, 38), 1238, 0.05))
    canvas = noise((214, 214, 214), 1239, 0.05)
    p = canvas.load()
    for x in range(16):
        for y in range(16):
            if (x + y) % 2:
                p[x, y] = tuple(int(c * 0.93) for c in p[x, y][:3]) + (255,)
    tex("block/cs_canvas", canvas)
    tex("block/cs_strap", noise((146, 146, 146), 1240, 0.05))
    teeth = noise((120, 126, 134), 1243, 0.03)
    d = ImageDraw.Draw(teeth)
    for x in range(0, 16, 2):
        d.line([(x, 0), (x, 15)], fill=(214, 220, 226, 255))
    tex("block/cs_zip", teeth)
    tex("block/ms_steel", noise((176, 182, 190), 1241, 0.03))
    tex("block/ms_edge", noise((132, 138, 148), 1242, 0.03))


def crate(n):
    B, R, S, P, I = f"block/cr_{n}", f"block/cr_{n}_rim", f"block/cr_{n}_stripe", "block/cr_plate", "block/cr_inner"
    c = G.cube
    body = [c("fundo", (2.5, 0, 4), (13.5, 0.6, 12), R, faces={"up": I}),
            c("frente", (2.5, 0.6, 4), (13.5, 6.5, 4.6), B, faces={"south": I}), c("tras", (2.5, 0.6, 11.4), (13.5, 6.5, 12), B, faces={"north": I}),
            c("lado_o", (2.5, 0.6, 4.6), (3.1, 6.5, 11.4), B, faces={"east": I}), c("lado_l", (12.9, 0.6, 4.6), (13.5, 6.5, 11.4), B, faces={"west": I}),
            c("faixa", (2.45, 3.9, 3.95), (13.55, 5.1, 12.05), S, faces={"up": None, "down": None}),
            c("placa", (6, 1.4, 3.85), (10, 3.6, 4), P, full_uv=["north"]),
            c("placa_o", (2.35, 1.2, 6.4), (2.5, 3.4, 9.6), P, full_uv=["west"]), c("placa_l", (13.5, 1.2, 6.4), (13.65, 3.4, 9.6), P, full_uv=["east"]),
            c("pega_o", (2, 4.6, 6.4), (2.5, 5.4, 9.6), R), c("pega_l", (13.5, 4.6, 6.4), (14, 5.4, 9.6), R)]
    # cantoneiras
    for x in (2.3, 13):
        for z in (3.8, 11.5):
            body.append(c(f"canto_{x}_{z}", (x, 0, z), (x + 0.7, 6.5, z + 0.7), R))
    lid = [c("tampa", (2.2, 6.5, 3.7), (13.8, 7.5, 12.3), R, faces={"down": I}), c("tampa_alto", (3.2, 7.5, 4.7), (12.8, 8, 11.3), B),
           c("trinco_1", (4.2, 5.6, 3.5), (5.2, 7, 3.8), "block/cs_steel"), c("trinco_2", (10.8, 5.6, 3.5), (11.8, 7, 3.8), "block/cs_steel")]
    return body, lid, B


def shell(side, lining, metal, code=True):
    """Maleta deitada: fundo até 2, tampa de 2 a 4, alça e fechos na frente (norte)."""
    c = G.cube
    body = [c("fundo", (1.5, 0, 3.5), (14.5, 0.5, 12.5), side, faces={"up": lining}),
            c("frente", (1.5, 0.5, 3.5), (14.5, 2, 4), side, faces={"south": lining}), c("tras", (1.5, 0.5, 12), (14.5, 2, 12.5), side, faces={"north": lining}),
            c("lado_o", (1.5, 0.5, 4), (2, 2, 12), side, faces={"east": lining}), c("lado_l", (14, 0.5, 4), (14.5, 2, 12), side, faces={"west": lining}),
            c("friso", (1.4, 1.75, 3.4), (14.6, 2, 3.5), metal), c("alca_1", (5.6, 1.1, 2.6), (6.2, 1.7, 3.5), metal), c("alca_2", (9.8, 1.1, 2.6), (10.4, 1.7, 3.5), metal),
            c("alca", (5.6, 1, 1.9), (10.4, 1.8, 2.6), "block/cs_dark")]
    lid = [c("topo", (1.5, 3.5, 3.5), (14.5, 4, 12.5), side, faces={"down": lining}),
           c("t_frente", (1.5, 2, 3.5), (14.5, 3.5, 4), side, faces={"south": lining}), c("t_tras", (1.5, 2, 12), (14.5, 3.5, 12.5), side, faces={"north": lining}),
           c("t_lado_o", (1.5, 2, 4), (2, 3.5, 12), side, faces={"east": lining}), c("t_lado_l", (14, 2, 4), (14.5, 3.5, 12), side, faces={"west": lining}),
           c("fecho_1", (3, 1.3, 3.2), (4.4, 2.8, 3.5), metal), c("fecho_2", (11.6, 1.3, 3.2), (13, 2.8, 3.5), metal),
           c("segredo", (7, 2, 3.25), (9, 2.7, 3.5), metal), c("rodinhas", (7.2, 2.15, 3.15), (8.8, 2.55, 3.25), "block/cs_dark")]
    for x in (1.35, 13.9):
        for z in (3.35, 11.9):
            body.append(c(f"canto_{x}_{z}", (x, -0.0, z), (x + 0.75, 0.9, z + 0.75), metal))
            lid.append(c(f"tcanto_{x}_{z}", (x, 3.2, z), (x + 0.75, 4.08, z + 0.75), metal))
    return body, lid, side


def bag():
    c = G.cube
    K, T, I = "block/cs_canvas", "block/cs_strap", "block/cs_dark"
    body = [c("fundo", (2, 0, 5), (14, 0.5, 11), T, faces={"up": I}), c("frente", (2, 0.5, 4.8), (14, 5.2, 5.4), K, faces={"south": I}),
            c("tras", (2, 0.5, 10.6), (14, 5.2, 11.2), K, faces={"north": I}), c("ponta_o", (1.6, 0.4, 5.2), (2.4, 5.6, 10.8), K, faces={"east": I}),
            c("ponta_l", (13.6, 0.4, 5.2), (14.4, 5.6, 10.8), K, faces={"west": I}), c("bolso", (5, 1, 4.4), (11, 3.8, 4.8), K),
            c("bolso_aba", (4.8, 3.4, 4.3), (11.2, 4.1, 4.8), T), c("tira_1", (4, 0, 4.6), (4.8, 5.2, 4.8), T), c("tira_2", (11.2, 0, 4.6), (12, 5.2, 4.8), T)]
    for i, e in enumerate(body):
        if e["name"] in ("frente", "tras"):
            e["to"][1] = 5.6
    front = [e for i in range(8) for e in flap(i, True)]
    back = [e for i in range(8) for e in flap(i, False)]
    lid = front + back + handle(True) + handle(False) + slider()
    return body, lid, K


def flap(i, front):
    """Uma tira de um lado da boca da bolsa, com a fileira de dentes do zíper."""
    c = G.cube
    x0, x1 = 2 + 1.5 * i, 3.5 + 1.5 * i
    z0, z1, t0, t1 = (4.8, 7.8, 7.8, 8) if front else (8.2, 11.2, 8, 8.2)
    side = "south" if front else "north"
    n = "f" if front else "t"
    return [c(f"aba_{n}{i}", (x0, 5.6, z0), (x1, 6.2, z1), "block/cs_canvas", faces={"down": "block/cs_dark", side: "block/cs_strap"}),
            c(f"dentes_{n}{i}", (x0, 5.85, t0), (x1, 6.28, t1), "block/cs_zip", faces={"down": "block/cs_dark"})]


def handle(front):
    c = G.cube
    z, n = (6.2, "f") if front else (9.2, "t")
    T = "block/cs_strap"
    return [c(f"alca_{n}1", (4.5, 6.1, z), (5.1, 7.6, z + 0.6), T), c(f"alca_{n}2", (10.9, 6.1, z), (11.5, 7.6, z + 0.6), T), c(f"alca_{n}", (4.5, 7.4, z), (11.5, 8, z + 0.6), T)]


def slider():
    """O cursor, parado na ponta em que o zíper está fechado."""
    c = G.cube
    return [c("cursor", (13, 6.2, 7.65), (13.7, 6.55, 8.35), "block/cs_steel"), c("puxador", (13.2, 6.3, 8.3), (13.5, 6.45, 9.5), "block/cs_brass")]


# Pose na mão: a caixa na frente do corpo (o braço direito sustenta, a conta é feita para ela ficar entre os dois).
BOX_DISPLAY = {"gui": {"rotation": [30, 225, 0], "translation": [0, 3, 0], "scale": [0.78] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.5] * 3},
               "fixed": {"rotation": [0, 180, 0], "translation": [0, 4, 0], "scale": [0.9] * 3},
               "thirdperson_righthand": {"rotation": [-31.5, 0, 0], "translation": [-6, 1.5, -2], "scale": [0.85] * 3},
               "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3},
               "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4] * 3}}
# a alça aponta para o norte (deitada): na mão, para cima
CASE_DISPLAY = {"gui": {"rotation": [112, 24, 0], "translation": [0, 0, 0], "scale": [0.95] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.5] * 3},
                "fixed": {"rotation": [90, 0, 180], "translation": [0, 0, -5], "scale": [0.95] * 3},
                "thirdperson_righthand": {"rotation": [180, 0, -90], "translation": [5.28, -2, -3.6], "scale": [0.8] * 3},
                "thirdperson_lefthand": {"rotation": [180, 0, -90], "translation": [5.28, -2, -3.6], "scale": [0.8] * 3},
                "firstperson_righthand": {"rotation": [90, 0, 78], "translation": [-4.5, -0.5, 0], "scale": [0.7] * 3},
                "firstperson_lefthand": {"rotation": [90, 0, 78], "translation": [-4.5, -0.5, 0], "scale": [0.7] * 3}}
BAG_DISPLAY = {"gui": {"rotation": [24, 205, 0], "translation": [0, 2.5, 0], "scale": [0.85] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.5] * 3},
               "fixed": {"rotation": [0, 180, 0], "translation": [0, 4, 0], "scale": [0.95] * 3},
               "thirdperson_righthand": {"rotation": [90, 90, 0], "translation": [1, -2, 1.25], "scale": [0.85] * 3},
               "thirdperson_lefthand": {"rotation": [90, 90, 0], "translation": [1, -2, 1.25], "scale": [0.85] * 3},
               "firstperson_righthand": {"rotation": [0, 75, 0], "translation": [-2, 5, 0], "scale": [0.6] * 3},
               "firstperson_lefthand": {"rotation": [0, 75, 0], "translation": [-2, 5, 0], "scale": [0.6] * 3}}


def models():
    all_ = {f"{n}_crate": (*crate(n), BOX_DISPLAY, []) for n in CRATES}
    leather = ["block/cs_leather", "block/cs_leather_seam"]
    all_["briefcase"] = (*shell("block/cs_leather_seam", "block/cs_lining", "block/cs_brass"), CASE_DISPLAY, leather)
    all_["secure_case"] = (*shell("block/cs_white", "block/cs_foam", "block/cs_steel"), CASE_DISPLAY, [])
    all_["duffel_bag"] = (*bag(), BAG_DISPLAY, ["block/cs_canvas", "block/cs_strap"])
    for name, (body, lid, main, display, dyed) in all_.items():
        body, lid = [[{**e, "faces": {k: f for k, f in e["faces"].items()}} for e in part] for part in (body, lid)]
        for part, els in (("_body", body), ("_lid", lid), ("_item", body + lid)):
            emit(name + part, els, main)
            if dyed:
                tint(name + part, dyed)
        G.write_json(path("item", name), {"parent": f"closelook:block/{name}_item", "display": display})
        G.write_json(os.path.join(G.ASSETS, "blockstates", name + ".json"), {"variants": {"": {"model": f"closelook:block/{name}_body"}}})

    for part, els in (("flap_f", flap(0, True)), ("flap_b", flap(0, False)), ("handle_f", handle(True)), ("handle_b", handle(False)), ("slider", slider())):
        emit("duffel_bag_" + part, els, "block/cs_canvas")
        tint("duffel_bag_" + part, ["block/cs_canvas", "block/cs_strap"])

    c = G.cube
    S, E = "block/ms_steel", "block/ms_edge"
    els = []
    for x in (0, 15):
        for z in (4, 15):
            els.append(c(f"coluna_{x}_{z}", (x, 0, z), (x + 1, 16, z + 1), E))
    for i, y in enumerate((0, 8)):
        els += [c(f"chapa_{i}", (0.2, y + 0.4, 4.2), (15.8, y + 1, 15.8), S), c(f"borda_f_{i}", (1, y, 4), (15, y + 1, 4.4), E), c(f"borda_t_{i}", (1, y, 15.6), (15, y + 1, 16), E)]
    for x in (0.3, 15.3):
        els.append(c(f"trava_{x}", (x, 12.5, 5), (x + 0.4, 13, 15), E))
    els.append(c("trava_t", (1, 12.5, 15.3), (15, 13, 15.7), E))
    emit("metal_shelf", els, S)
    G.write_json(path("item", "metal_shelf"), {"parent": "closelook:block/metal_shelf", "display": {
        "gui": {"rotation": [30, 225, 0], "scale": [0.62] * 3}, "ground": {"translation": [0, 3, 0], "scale": [0.3] * 3}, "fixed": {"rotation": [0, 180, 0], "scale": [0.6] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375] * 3}}})
    G.write_json(os.path.join(G.ASSETS, "blockstates", "metal_shelf.json"), {"variants": {
        "facing=" + f: {"model": "closelook:block/metal_shelf", **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    G.write_json(os.path.join(DATA, "loot_tables", "blocks", "metal_shelf.json"), {
        "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:metal_shelf"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def zipper():
    """O som do zíper: um chiado feito dos dentes passando, cada vez mais agudo."""
    import random
    import struct
    import subprocess
    import tempfile
    import wave
    rate, secs, r, low, out = 44100, 0.55, random.Random(7), 0.0, []
    phase = 0.0
    for i in range(int(rate * secs)):
        t = i / rate / secs
        phase += (95 + 170 * t) / rate
        tooth = max(0, 1 - (phase % 1) * 3.2)
        n = r.uniform(-1, 1)
        low += (n - low) * 0.35
        env = min(1, t * 14) * min(1, (1 - t) * 9)
        out.append((n - low) * (0.22 + 0.9 * tooth) * env * 0.5)
    with tempfile.TemporaryDirectory() as tmp:
        src = os.path.join(tmp, "z.wav")
        with wave.open(src, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(rate)
            w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x)) * 32000)) for x in out))
        dst = os.path.join(G.ASSETS, "sounds", "case", "zipper.ogg")
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", src, "-c:a", "libvorbis", "-q:a", "5", dst], check=True)


def recipes():
    i = lambda x: {"item": "minecraft:" + x}
    shaped = lambda name, pattern, key, count=1: recipe(name, {"type": "minecraft:crafting_shaped", "pattern": pattern, "key": key, "result": {"item": "closelook:" + name, "count": count}})
    for n, dye in (("gray", "gray_dye"), ("blue", "blue_dye"), ("red", "red_dye"), ("orange", "orange_dye"), ("beige", "brown_dye")):
        shaped(n + "_crate", ["NDN", "PCP", "PPP"], {"N": i("iron_nugget"), "D": i(dye), "C": {"tag": "forge:chests/wooden"}, "P": {"tag": "minecraft:planks"}})
    shaped("duffel_bag", ["S S", "WCW", "WWW"], {"S": i("string"), "W": {"tag": "minecraft:wool"}, "C": {"tag": "forge:chests/wooden"}})
    shaped("briefcase", ["LIL", "LCL", "LLL"], {"L": i("leather"), "I": i("iron_ingot"), "C": {"tag": "forge:chests/wooden"}})
    shaped("secure_case", ["IQI", "ICI", "III"], {"I": i("iron_ingot"), "Q": i("white_dye"), "C": {"tag": "forge:chests/wooden"}})
    shaped("metal_shelf", ["NIN", "NIN"], {"N": i("iron_nugget"), "I": i("iron_ingot")}, 2)
    p = os.path.join(os.path.dirname(DATA), "minecraft", "tags", "blocks", "mineable", "pickaxe.json")
    t = json.load(open(p, encoding="utf-8"))
    t["values"] += [x for x in ["closelook:metal_shelf", "closelook:secure_case"] + [f"closelook:{n}_crate" for n in CRATES] if x not in t["values"]]
    G.write_json(p, t)


if __name__ == "__main__":
    textures()
    models()
    recipes()
    zipper()
    print("ok")
