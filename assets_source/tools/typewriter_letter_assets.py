"""Gera texturas, modelos e sons da máquina de escrever, da carta e do sinete de lacre.

Uso: python typewriter_letter_assets.py [--sounds]
"""
import json
import math
import os
import random
import subprocess
import sys
import wave

from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "closelook")
TEX = os.path.join(ASSETS, "textures")


def save(img, *parts):
    p = os.path.join(*parts)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def dump(obj, *parts):
    p = os.path.join(*parts)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2)


def noise(w, h, base, amt, seed):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            f = 1 + rnd.uniform(-amt, amt)
            px[x, y] = tuple(max(0, min(255, int(c * f))) for c in base) + (255,)
    return img


def pattern(img, rows, ox, oy, colors):
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in colors:
                px[ox + x, oy + y] = colors[ch]


# ---------------------------------------------------------------- máquina de escrever
def typewriter_textures():
    body = noise(16, 16, (34, 34, 38), 0.08, 1)
    d = ImageDraw.Draw(body)
    d.line([(0, 12), (15, 12)], fill=(176, 140, 60, 255))  # filete dourado
    body.load()[2, 4] = (70, 70, 78, 255)
    save(body, TEX, "block", "typewriter_body.png")
    keys = noise(16, 16, (22, 22, 24), 0.05, 2)
    px = keys.load()
    for row, y in enumerate((1, 6, 11)):
        for x in range(1 + (row % 2) * 2, 15, 4):
            for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1)):
                if x + dx < 16:
                    px[x + dx, y + dy] = (236, 228, 204, 255) if (dx, dy) != (1, 1) else (190, 182, 160, 255)
            if x + 1 < 16:
                px[x, y + 2] = (110, 110, 116, 255)
    save(keys, TEX, "block", "typewriter_keys.png")
    roller = noise(16, 16, (18, 18, 18), 0.1, 3)
    d = ImageDraw.Draw(roller)
    for y in (3, 8, 13):
        d.line([(0, y), (15, y)], fill=(40, 40, 40, 255))
    save(roller, TEX, "block", "typewriter_roller.png")
    metal = Image.new("RGBA", (16, 16))
    px = metal.load()
    for y in range(16):
        for x in range(16):
            v = int(150 + 80 * math.sin((x + y) / 5.0))
            px[x, y] = (v, v, min(255, v + 8), 255)
    save(metal, TEX, "block", "typewriter_metal.png")
    paper = noise(16, 16, (248, 246, 238), 0.015, 4)
    px = paper.load()
    rnd = random.Random(5)
    for y in range(3, 15, 2):
        for x in range(2, 2 + rnd.randint(7, 12)):
            if rnd.random() > 0.2:
                px[x, y] = (60, 58, 56, 255)
    save(paper, TEX, "block", "typewriter_paper.png")


def box(frm, to, tex, faces="nsewud", uv=None):
    f = {}
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
    for c in faces:
        face = {"texture": "#" + tex}
        if uv:
            face["uv"] = uv
        f[names[c]] = face
    return {"from": frm, "to": to, "faces": f}


def typewriter_models():
    els = [
        box([2, 0, 3], [14, 3, 13], "body"),
        box([3, 3, 3], [13, 4, 6], "keys"),
        box([3, 3, 6], [13, 5, 8], "keys"),
        box([2, 3, 8], [14, 7, 13], "body"),
        box([3, 7, 9], [13, 7.5, 13], "metal"),
        box([1, 7, 10], [15, 9, 12], "roller"),
        box([0, 7.5, 10.5], [1, 8.5, 11.5], "metal"),
        box([15, 7.5, 10.5], [16, 8.5, 11.5], "metal"),
        box([13, 9, 10.5], [15.5, 9.5, 11.2], "metal"),
        box([4, 4.5, 7.6], [12, 6.5, 8], "metal"),
    ]
    base = {"parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"particle": "closelook:block/typewriter_body", "body": "closelook:block/typewriter_body",
                         "keys": "closelook:block/typewriter_keys", "roller": "closelook:block/typewriter_roller",
                         "metal": "closelook:block/typewriter_metal", "paper": "closelook:block/typewriter_paper"},
            "elements": els,
            "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.7, 0.7, 0.7]},
                        "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]},
                        "fixed": {"scale": [0.6, 0.6, 0.6]},
                        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.4, 0.4, 0.4]},
                        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.45, 0.45, 0.45]}}}
    dump(base, ASSETS, "models", "block", "typewriter.json")
    paper = dict(base)
    paper["elements"] = els + [box([3.5, 8, 10.8], [12.5, 15.5, 11.2], "paper", uv=[0, 0, 16, 16])]
    dump(paper, ASSETS, "models", "block", "typewriter_paper.json")
    variants = {}
    for facing, rot in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for p in ("false", "true"):
            m = {"model": "closelook:block/typewriter" + ("_paper" if p == "true" else "")}
            if rot:
                m["y"] = rot
            variants[f"facing={facing},paper={p}"] = m
    dump({"variants": variants}, ASSETS, "blockstates", "typewriter.json")
    dump({"parent": "closelook:block/typewriter"}, ASSETS, "models", "item", "typewriter.json")
    dump({"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "closelook:typewriter"}],
                                                "conditions": [{"condition": "minecraft:survives_explosion"}]}]},
         RES, "data", "closelook", "loot_tables", "blocks", "typewriter.json")


# ---------------------------------------------------------------- carta
CLEAR = (0, 0, 0, 0)
HEART = [".XX.XX.", "XHXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."]
FIRE = ["...X...", "..XX...", "..XXX..", ".XXOXX.", ".XOYOX.", ".XOYOX.", "..XXX.."]
HEART_C = {"X": (236, 104, 156, 255), "H": (255, 186, 214, 255)}
FIRE_C = {"X": (214, 62, 30, 255), "O": (250, 142, 34, 255), "Y": (255, 222, 90, 255)}


def letter_textures():
    base = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(base)
    d.rectangle([1, 3, 14, 12], fill=(240, 240, 240, 255), outline=(150, 150, 150, 255))
    d.line([(2, 4), (7, 8)], fill=(196, 196, 196, 255))
    d.line([(13, 4), (8, 8)], fill=(196, 196, 196, 255))
    d.line([(2, 11), (5, 9)], fill=(214, 214, 214, 255))
    d.line([(13, 11), (10, 9)], fill=(214, 214, 214, 255))
    save(base, TEX, "item", "letter.png")
    save(Image.new("RGBA", (16, 16), CLEAR), TEX, "item", "letter_none.png")
    h = Image.new("RGBA", (16, 16), CLEAR)
    pattern(h, HEART, 4, 5, HEART_C)
    save(h, TEX, "item", "letter_heart.png")
    f = Image.new("RGBA", (16, 16), CLEAR)
    pattern(f, FIRE, 4, 4, FIRE_C)
    save(f, TEX, "item", "letter_fire.png")
    wax = {"R": (168, 28, 34, 255), "L": (214, 70, 70, 255), "D": (116, 14, 20, 255)}
    s = Image.new("RGBA", (16, 16), CLEAR)
    pattern(s, [".RR.", "RLDR", "RDRR", ".RR."], 6, 8, wax)
    save(s, TEX, "item", "letter_seal.png")
    b = Image.new("RGBA", (16, 16), CLEAR)
    pattern(b, [".R...R.", "RL...RR", "RD..RR.", ".R...R."], 4, 8, wax)
    save(b, TEX, "item", "letter_seal_broken.png")
    st = Image.new("RGBA", (16, 16), CLEAR)
    pattern(st, ["xxxx", "xooo", "xoxo", "xooo"], 10, 4, {"x": (236, 236, 236, 255), "o": (150, 150, 150, 255)})
    save(st, TEX, "item", "letter_stamp.png")
    # Sinete de lacre: cabo de madeira e ponta de latão
    w = Image.new("RGBA", (16, 16), CLEAR)
    d = ImageDraw.Draw(w)
    for i in range(7):
        d.point((3 + i, 12 - i), fill=(122, 78, 44, 255))
        d.point((4 + i, 12 - i), fill=(150, 98, 58, 255))
    d.ellipse([1, 0, 6, 5], fill=(110, 70, 40, 255), outline=(80, 50, 28, 255))
    d.rectangle([9, 9, 13, 13], fill=(196, 154, 72, 255), outline=(140, 104, 40, 255))
    d.rectangle([10, 13, 14, 15], fill=(168, 28, 34, 255))
    d.point((12, 11), fill=(240, 210, 130, 255))
    save(w, TEX, "item", "wax_seal.png")
    # Carta aberta (tela do documento): 96x96, em tons de cinza para receber a cor
    o = Image.new("RGBA", (96, 96), CLEAR)
    d = ImageDraw.Draw(o)
    d.polygon([(4, 38), (48, 4), (92, 38)], fill=(222, 222, 222, 255), outline=(150, 150, 150, 255))
    d.rectangle([4, 38, 92, 92], fill=(240, 240, 240, 255), outline=(150, 150, 150, 255))
    d.rectangle([6, 38, 90, 44], fill=(196, 196, 196, 255))
    d.line([(4, 92), (48, 62), (92, 92)], fill=(205, 205, 205, 255))
    save(o, TEX, "gui", "letter_open.png")
    for name, pat, cols in (("heart", HEART, HEART_C), ("fire", FIRE, FIRE_C)):
        img = Image.new("RGBA", (96, 96), CLEAR)
        small = Image.new("RGBA", (7, 7), CLEAR)
        pattern(small, pat, 0, 0, cols)
        img.alpha_composite(small.resize((28, 28), Image.NEAREST), (34, 54))
        save(img, TEX, "gui", "letter_open_" + name + ".png")
    bs = Image.new("RGBA", (96, 96), CLEAR)
    big = Image.new("RGBA", (7, 4), CLEAR)
    pattern(big, [".R...R.", "RL...RR", "RD..RR.", ".R...R."], 0, 0, wax)
    bs.alpha_composite(big.resize((28, 16), Image.NEAREST), (34, 30))
    save(bs, TEX, "gui", "letter_open_seal_broken.png")


def letter_world():
    """Carta fechada no mundo (64x45), em cinza para receber a cor, e as sobreposições."""
    W, H = 64, 45
    o = Image.new("RGBA", (W, H), CLEAR)
    d = ImageDraw.Draw(o)
    d.rectangle([0, 0, W - 1, H - 1], fill=(240, 240, 240, 255), outline=(150, 150, 150, 255))
    d.line([(1, 1), (32, 24), (62, 1)], fill=(190, 190, 190, 255), width=1)
    d.line([(1, 43), (24, 27)], fill=(212, 212, 212, 255))
    d.line([(62, 43), (40, 27)], fill=(212, 212, 212, 255))
    save(o, TEX, "entity", "letter", "closed.png")
    for name, pat, cols in (("heart", HEART, HEART_C), ("fire", FIRE, FIRE_C)):
        img = Image.new("RGBA", (W, H), CLEAR)
        small = Image.new("RGBA", (7, 7), CLEAR)
        pattern(small, pat, 0, 0, cols)
        img.alpha_composite(small.resize((21, 21), Image.NEAREST), (22, 16))
        save(img, TEX, "entity", "letter", name + ".png")
    wax = {"R": (168, 28, 34, 255), "L": (214, 70, 70, 255), "D": (116, 14, 20, 255)}
    for name, rows, w in (("seal", [".RR.", "RLDR", "RDRR", ".RR."], 4), ("seal_broken", [".R...R.", "RL...RR", "RD..RR.", ".R...R."], 7)):
        img = Image.new("RGBA", (W, H), CLEAR)
        small = Image.new("RGBA", (w, 4), CLEAR)
        pattern(small, rows, 0, 0, wax)
        big = small.resize((w * 3, 12), Image.NEAREST)
        img.alpha_composite(big, (32 - w * 3 // 2, 19))
        save(img, TEX, "entity", "letter", name + ".png")
    st = Image.new("RGBA", (W, H), CLEAR)
    d = ImageDraw.Draw(st)
    d.rectangle([48, 4, 59, 15], fill=(236, 236, 236, 255))
    for i in range(48, 60, 2):
        st.load()[i, 4] = CLEAR
        st.load()[i, 15] = CLEAR
    d.rectangle([50, 6, 57, 13], outline=(150, 150, 150, 255))
    d.point((53, 9), fill=(150, 150, 150, 255))
    save(st, TEX, "entity", "letter", "stamp.png")


STYLES = ["plain", "heart", "fire"]
SEALS = ["none", "seal", "seal_broken"]


def letter_models():
    overrides = []
    i = 0
    for st in range(3):
        for se in range(3):
            for sp in range(2):
                i += 1
                name = f"letter_{STYLES[st]}_{SEALS[se]}_{'stamp' if sp else 'none'}"
                layers = {"layer0": "closelook:item/letter",
                          "layer1": "closelook:item/" + ("letter_" + STYLES[st] if st else "letter_none"),
                          "layer2": "closelook:item/" + ("letter_" + SEALS[se] if se else "letter_none"),
                          "layer3": "closelook:item/" + ("letter_stamp" if sp else "letter_none")}
                dump({"parent": "minecraft:item/generated", "textures": layers}, ASSETS, "models", "item", "letter", name + ".json")
                overrides.append({"predicate": {"closelook:letter": i / 32}, "model": "closelook:item/letter/" + name})
    dump({"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/letter", "layer1": "closelook:item/letter_none",
                                                              "layer2": "closelook:item/letter_none", "layer3": "closelook:item/letter_none"},
          "overrides": overrides}, ASSETS, "models", "item", "letter.json")
    dump({"parent": "minecraft:item/handheld", "textures": {"layer0": "closelook:item/wax_seal"}}, ASSETS, "models", "item", "wax_seal.json")


def recipes():
    rec = os.path.join(RES, "data", "closelook", "recipes")
    dump({"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["BBB", "IPI", "III"],
          "key": {"B": {"item": "minecraft:stone_button"}, "I": {"item": "minecraft:iron_ingot"}, "P": {"item": "minecraft:paper"}},
          "result": {"item": "closelook:typewriter"}}, rec, "typewriter.json")
    dump({"type": "minecraft:crafting_shapeless", "category": "misc",
          "ingredients": [{"item": "minecraft:paper"}, {"item": "minecraft:paper"}], "result": {"item": "closelook:letter"}},
         rec, "letter.json")
    dump({"type": "minecraft:crafting_shapeless", "category": "misc",
          "ingredients": [{"item": "minecraft:honeycomb"}, {"item": "minecraft:red_dye"}, {"item": "minecraft:stick"}],
          "result": {"item": "closelook:wax_seal"}}, rec, "wax_seal.json")
    dump({"type": "closelook:letter_style", "category": "misc"}, rec, "letter_style.json")


# ---------------------------------------------------------------- sons
RATE = 44100


def write_ogg(samples, name):
    out = os.path.join(ASSETS, "sounds", "typewriter", name + ".ogg")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    tmp = out[:-4] + ".wav"
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        peak = max(1e-9, max(abs(s) for s in samples))
        w.writeframes(b"".join(int(max(-1, min(1, s / peak * 0.9)) * 32767).to_bytes(2, "little", signed=True) for s in samples))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", out], check=True)
    os.remove(tmp)


def key_click(seed):
    rnd = random.Random(seed)
    n = int(RATE * 0.11)
    f1, f2 = rnd.uniform(1800, 2600), rnd.uniform(3800, 5200)
    out = []
    for i in range(n):
        t = i / RATE
        s = 0.0
        if t < 0.004:
            s += rnd.uniform(-1, 1) * (1 - t / 0.004)  # golpe da haste
        s += 0.55 * math.sin(2 * math.pi * f1 * t) * math.exp(-t * 90)
        s += 0.25 * math.sin(2 * math.pi * f2 * t) * math.exp(-t * 140)
        s += 0.5 * math.sin(2 * math.pi * 140 * t) * math.exp(-t * 45)  # baque na plataforma
        t2 = t - 0.035  # tecla voltando
        if t2 > 0:
            s += 0.18 * rnd.uniform(-1, 1) * math.exp(-t2 * 300)
        out.append(s)
    return out


def bell():
    n = int(RATE * 1.2)
    out = []
    for i in range(n):
        t = i / RATE
        s = sum(a * math.sin(2 * math.pi * f * t) * math.exp(-t * dmp) for f, a, dmp in
                ((2480, 1.0, 3.2), (4960, 0.35, 5.0), (6230, 0.22, 7.0), (1240, 0.12, 4.0)))
        out.append(s)
    return out


def carriage():
    rnd = random.Random(9)
    n = int(RATE * 0.55)
    out = [0.0] * n
    # catraca: cliques rápidos acelerando e um baque no fim
    t = 0.0
    k = 0
    while t < 0.42:
        start = int(t * RATE)
        for i in range(int(RATE * 0.01)):
            if start + i < n:
                out[start + i] += rnd.uniform(-1, 1) * 0.5 * math.exp(-i / RATE * 600)
        k += 1
        t += max(0.012, 0.035 - k * 0.0012)
    hit = int(0.43 * RATE)
    for i in range(int(RATE * 0.1)):
        tt = i / RATE
        if hit + i < n:
            out[hit + i] += 0.9 * math.sin(2 * math.pi * 120 * tt) * math.exp(-tt * 40) + 0.3 * rnd.uniform(-1, 1) * math.exp(-tt * 200)
    return out


def sounds():
    for i in range(1, 5):
        write_ogg(key_click(i * 31), f"key{i}")
    write_ogg(bell(), "bell")
    write_ogg(carriage(), "carriage")
    path = os.path.join(ASSETS, "sounds.json")
    data = json.load(open(path, encoding="utf-8")) if os.path.exists(path) else {}
    data["typewriter.key"] = {"subtitle": "closelook.subtitle.typewriter_key",
                              "sounds": [f"closelook:typewriter/key{i}" for i in range(1, 5)]}
    data["typewriter.bell"] = {"subtitle": "closelook.subtitle.typewriter_bell", "sounds": ["closelook:typewriter/bell"]}
    data["typewriter.carriage"] = {"subtitle": "closelook.subtitle.typewriter_carriage", "sounds": ["closelook:typewriter/carriage"]}
    dump(data, path)


if __name__ == "__main__":
    typewriter_textures()
    typewriter_models()
    letter_textures()
    letter_models()
    letter_world()
    recipes()
    if "--sounds" in sys.argv:
        sounds()
    print("ok")
