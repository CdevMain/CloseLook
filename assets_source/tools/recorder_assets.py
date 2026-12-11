"""
Gravador colocável (bloco tingível com botões e luz que pisca), fitas cassete, copiadora de fitas e controle remoto.
Chamado por generate_extra_assets.py (write_recorder).
"""
import json
import os
import random

from PIL import Image, ImageDraw

import generate_assets as G

DATA = os.path.join(G.ROOT, "src", "main", "resources", "data", "closelook")


def tex(key, img):
    G.TEXTURES[key] = lambda i=img: i.copy()
    path = os.path.join(G.ASSETS, "textures", key + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def noise(rgb, seed, var=0.05, size=(16, 16)):
    rnd = random.Random(seed)
    img = Image.new("RGBA", size)
    px = img.load()
    for y in range(size[1]):
        for x in range(size[0]):
            px[x, y] = G.shade(rgb, 1 + rnd.uniform(-var, var)) + (255,)
    return img


def recorder_textures():
    # corpo claro: a cor vem do tingimento (tintindex 0)
    body = noise((214, 214, 216), 81, 0.04)
    px = body.load()
    for x in range(16):
        px[x, 0] = (236, 236, 238, 255)
        px[x, 15] = (170, 170, 174, 255)
    tex("block/recorder_body", body)
    tex("block/recorder_trim", noise((34, 34, 38), 82, 0.05))
    for name, reels in (("recorder_window_empty", False), ("recorder_window_tape", True)):
        img = noise((22, 22, 26), 83, 0.04)
        d = ImageDraw.Draw(img)
        d.rectangle([0, 0, 15, 15], outline=(70, 70, 76, 255))
        if reels:
            d.rectangle([2, 4, 13, 11], fill=(60, 58, 54, 255))
            for cx in (5, 10):
                d.ellipse([cx - 2, 5, cx + 2, 9], fill=(224, 220, 206, 255))
                d.point((cx, 7), fill=(50, 50, 50, 255))
            d.line([(6, 10), (9, 10)], fill=(120, 84, 50, 255))
        tex("block/" + name, img)
    grille = noise((40, 40, 44), 84, 0.04)
    gp = grille.load()
    for y in range(16):
        for x in range(16):
            if x % 3 == 1 and y % 3 == 1:
                gp[x, y] = (14, 14, 16, 255)
    tex("block/recorder_grille", grille)
    symbols = {
        "rewind": [(4, 8), (8, 5), (8, 11), (8, 8), (12, 5), (12, 11)],
        "play": [(5, 4), (12, 8), (5, 12)],
        "stop": [(5, 5), (11, 11)],
    }
    for name in ("rewind", "play", "stop"):
        img = noise((196, 194, 186), 85, 0.03)
        d = ImageDraw.Draw(img)
        ink = (40, 40, 44, 255)
        if name == "rewind":
            d.polygon([(3, 8), (8, 4), (8, 12)], fill=ink)
            d.polygon([(8, 8), (13, 4), (13, 12)], fill=ink)
        elif name == "play":
            d.polygon([(5, 3), (12, 8), (5, 13)], fill=ink)
        else:
            d.rectangle([5, 5, 11, 11], fill=ink)
        tex("block/recorder_btn_" + name, img)
    red = noise((196, 40, 34), 86, 0.05)
    d = ImageDraw.Draw(red)
    d.ellipse([5, 5, 11, 11], fill=(240, 220, 214, 255))
    tex("block/recorder_btn_record", red)
    tex("block/recorder_lamp_off", noise((70, 20, 18), 87, 0.04))
    tex("block/recorder_lamp_play", noise((70, 220, 96), 88, 0.04))
    # luz piscando: textura animada (vermelho aceso / apagado)
    blink = Image.new("RGBA", (16, 32))
    blink.paste(noise((255, 50, 40), 89, 0.03), (0, 0))
    blink.paste(noise((70, 20, 18), 87, 0.04), (0, 16))
    blink.save(os.path.join(G.ASSETS, "textures", "block", "recorder_lamp_rec.png"))
    G.TEXTURES["block/recorder_lamp_rec"] = lambda: blink.crop((0, 0, 16, 16))
    G.write_json(os.path.join(G.ASSETS, "textures", "block", "recorder_lamp_rec.png.mcmeta"),
                 {"animation": {"frametime": 10, "interpolate": False}})


# Botões no topo (u esquerda→direita vista de frente, v frente→fundo), iguais aos de RecorderBlock.BUTTON_U
BUTTONS = [("rewind", 3.5, 5.5), ("play", 5.75, 7.75), ("stop", 8.0, 10.0), ("record", 10.25, 12.5)]
V0, V1, TOP = 8.5, 11.0, 5.0


def ux(u):
    """Coordenada x do modelo (frente para o norte) a partir de u."""
    return 16 - u


def recorder_base():
    B, T = "block/recorder_body", "block/recorder_trim"
    els = [
        G.cube("corpo", (3, 0, 4), (13, TOP, 12), B, {"down": T}),
        G.cube("faixa", (2.9, 0, 3.9), (13.1, 0.6, 12.1), T),
        G.cube("grade", (ux(12.5), TOP, 5), (ux(8), TOP + 0.05, 7.5), "block/recorder_grille",
               {"north": None, "south": None, "east": None, "west": None, "down": None}, full_uv=["up"]),
    ]
    for name, u0, u1 in BUTTONS:
        k = "block/recorder_btn_" + name
        els.append(G.cube("botao_" + name, (ux(u1), TOP, V0), (ux(u0), TOP + 1, V1), T, {"up": k}, full_uv=["up"]))
    return els


def recorder_window(kind):
    return [G.cube("janela", (4.5, 1, 3.85), (11.5, 4, 4), "block/recorder_window_" + kind,
                   {"east": None, "west": None, "up": None, "down": None, "south": None}, full_uv=["north"])]


def recorder_lamp(kind):
    return [G.cube("luz", (ux(5.5), TOP, 5), (ux(4), TOP + 0.6, 6.5), "block/recorder_lamp_" + kind,
                   {"down": None}, full_uv=["up", "north", "south", "east", "west"])]


def tint(model_path, names=("corpo",)):
    d = json.load(open(model_path, encoding="utf-8"))
    for e in d["elements"]:
        if e["name"] in names:
            for face, f in e["faces"].items():
                if face != "down":
                    f["tintindex"] = 0
    G.write_json(model_path, d)


RECORDER_ITEM_DISPLAY = {
    "gui": {"rotation": [30, 200, 0], "translation": [0, 3, 0], "scale": [1.15, 1.15, 1.15]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 3, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [75, 180, 0], "translation": [0, 2, 1], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_lefthand": {"rotation": [75, 180, 0], "translation": [0, 2, 1], "scale": [0.5, 0.5, 0.5]},
    "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [0, 3, 0], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [0, 3, 0], "scale": [0.6, 0.6, 0.6]},
}


def write_recorder(only):
    recorder_textures()
    base = recorder_base()
    G.emit("block", "portable_recorder", base, "block/recorder_body", "blocks", only=only)
    tint(os.path.join(G.ASSETS, "models", "block", "portable_recorder.json"))
    for k in ("empty", "tape"):
        G.emit("block", "portable_recorder_window_" + k, recorder_window(k), "block/recorder_trim", "blocks", only=only)
    for k in ("off", "rec", "play"):
        G.emit("block", "portable_recorder_lamp_" + k, recorder_lamp(k), "block/recorder_trim", "blocks", only=only)
    G.emit("item", "portable_recorder", base + recorder_window("empty") + recorder_lamp("off"), "block/recorder_body",
           "items", RECORDER_ITEM_DISPLAY, only=only)
    tint(os.path.join(G.ASSETS, "models", "item", "portable_recorder.json"))
    parts = []
    for facing, y in {"north": 0, "east": 90, "south": 180, "west": 270}.items():
        def m(name):
            v = {"model": "closelook:block/" + name}
            if y:
                v["y"] = y
            return v
        parts.append({"when": {"facing": facing}, "apply": m("portable_recorder")})
        for has, k in (("false", "empty"), ("true", "tape")):
            parts.append({"when": {"facing": facing, "has_tape": has}, "apply": m("portable_recorder_window_" + k)})
        for mode, k in (("idle", "off"), ("recording", "rec"), ("playing", "play")):
            parts.append({"when": {"facing": facing, "mode": mode}, "apply": m("portable_recorder_lamp_" + k)})
    G.write_json(os.path.join(G.ASSETS, "blockstates", "portable_recorder.json"), {"multipart": parts})


# ----------------------------------------------------------------------------- copiadora

def write_tape_deck(only):
    tex("block/tape_deck_body", noise((58, 58, 64), 91, 0.05))
    front = noise((58, 58, 64), 92, 0.05)
    d = ImageDraw.Draw(front)
    for x0 in (1, 9):
        d.rectangle([x0, 3, x0 + 5, 9], fill=(22, 22, 26, 255), outline=(90, 90, 96, 255))
        d.point((x0 + 1, 6), fill=(210, 206, 194, 255))
        d.point((x0 + 4, 6), fill=(210, 206, 194, 255))
    d.rectangle([6, 11, 9, 13], fill=(196, 40, 34, 255))
    d.line([(1, 12), (4, 12)], fill=(150, 150, 156, 255))
    d.line([(11, 12), (14, 12)], fill=(150, 150, 156, 255))
    tex("block/tape_deck_front", front)
    top = noise((50, 50, 56), 93, 0.05)
    tp = top.load()
    for x in range(2, 14):
        tp[x, 8] = (30, 30, 34, 255)
    tex("block/tape_deck_top", top)
    B = "block/tape_deck_body"
    els = [G.cube("corpo", (1, 0, 3), (15, 7, 13), B, {"north": "block/tape_deck_front", "up": "block/tape_deck_top"},
                  full_uv=["north", "up"]),
           G.cube("pes", (1.5, 0, 3.5), (14.5, 0.5, 12.5), "block/recorder_trim")]
    G.emit("block", "tape_deck", els, B, "blocks", only=only)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "tape_deck.json"), {"parent": "closelook:block/tape_deck"})
    G.write_json(os.path.join(G.ASSETS, "blockstates", "tape_deck.json"), {"variants": {
        f"facing={f}": ({"model": "closelook:block/tape_deck", "y": y} if y else {"model": "closelook:block/tape_deck"})
        for f, y in {"north": 0, "east": 90, "south": 180, "west": 270}.items()}})


# ----------------------------------------------------------------------------- fitas e controle

def write_cassettes():
    shell = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(shell)
    d.rectangle([1, 3, 14, 12], fill=(205, 205, 208, 255), outline=(150, 150, 154, 255))
    d.rectangle([3, 5, 12, 9], fill=(120, 120, 124, 255))   # janela (o rolo é desenhado na camada 1)
    d.polygon([(4, 12), (5, 10), (10, 10), (11, 12)], fill=(170, 170, 174, 255))
    d.line([(3, 4), (12, 4)], fill=(235, 235, 238, 255))
    tex("item/cassette_shell", shell)
    reel = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = ImageDraw.Draw(reel)
    for cx in (5, 10):
        r.ellipse([cx - 2, 5, cx + 2, 9], fill=(255, 255, 255, 255))
        r.point((cx, 7), fill=(0, 0, 0, 0))
    tex("item/cassette_reel", reel)
    for name in ("cassette", "cassette_extended", "cassette_large"):
        G.write_json(os.path.join(G.ASSETS, "models", "item", name + ".json"), {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": "closelook:item/cassette_shell", "layer1": "closelook:item/cassette_reel"}})
    remote = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(remote)
    d.rectangle([5, 2, 10, 14], fill=(44, 44, 48, 255), outline=(24, 24, 26, 255))
    d.rectangle([6, 4, 9, 6], fill=(196, 40, 34, 255))
    d.rectangle([6, 8, 7, 9], fill=(180, 180, 184, 255))
    d.rectangle([8, 8, 9, 9], fill=(180, 180, 184, 255))
    d.rectangle([6, 11, 9, 12], fill=(80, 80, 86, 255))
    d.point((7, 1), fill=(90, 90, 96, 255))
    tex("item/recorder_remote", remote)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "recorder_remote.json"), {
        "parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/recorder_remote"}})


def recipes():
    R = os.path.join(DATA, "recipes")
    G.write_json(os.path.join(R, "cassette.json"), {
        "type": "minecraft:crafting_shaped", "pattern": ["NSN", "NRN"],
        "key": {"N": {"item": "minecraft:iron_nugget"}, "S": {"item": "minecraft:string"}, "R": {"item": "minecraft:redstone"}},
        "result": {"item": "closelook:cassette", "count": 2}})
    G.write_json(os.path.join(R, "cassette_extended.json"), {
        "type": "minecraft:crafting_shapeless",
        "ingredients": [{"item": "closelook:cassette"}, {"item": "minecraft:string"}, {"item": "minecraft:string"}],
        "result": {"item": "closelook:cassette_extended"}})
    G.write_json(os.path.join(R, "cassette_large.json"), {
        "type": "minecraft:crafting_shapeless",
        "ingredients": [{"item": "closelook:cassette_extended"}, {"item": "minecraft:string"}, {"item": "minecraft:string"},
                        {"item": "minecraft:iron_nugget"}],
        "result": {"item": "closelook:cassette_large"}})
    G.write_json(os.path.join(R, "tape_deck.json"), {
        "type": "minecraft:crafting_shaped", "pattern": ["IRI", "SNS", "III"],
        "key": {"I": {"item": "minecraft:iron_ingot"}, "R": {"item": "minecraft:redstone"}, "S": {"item": "minecraft:string"},
                "N": {"item": "minecraft:note_block"}},
        "result": {"item": "closelook:tape_deck"}})
    G.write_json(os.path.join(R, "recorder_remote.json"), {
        "type": "minecraft:crafting_shaped", "pattern": ["T", "B", "I"],
        "key": {"T": {"item": "minecraft:redstone_torch"}, "B": {"item": "minecraft:stone_button"}, "I": {"item": "minecraft:iron_ingot"}},
        "result": {"item": "closelook:recorder_remote"}})


def write_all(only, loot, pickaxe):
    write_recorder(only)
    write_tape_deck(only)
    write_cassettes()
    write_signature_and_magnifier(only)
    recipes()
    loot("tape_deck")
    pickaxe.extend(["closelook:portable_recorder", "closelook:tape_deck"])


# ----------------------------------------------------------------------------- carimbo de assinatura e lupa

SIGNATURE_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 2, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.5, 0.5, 0.5]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 2, 0], "scale": [0.6, 0.6, 0.6]},
}


def write_signature_and_magnifier(only):
    H, R, B = "item/stamp_handle", "item/stamp_rubber", "item/stamp_brass"
    els = [
        G.cube("borracha", (1, 0, 6.5), (15, 1, 9.5), R),
        G.cube("base", (0.5, 1, 6), (15.5, 2.5, 10), H),
        G.cube("anel", (6.5, 2.5, 7), (9.5, 3.5, 9), B),
        G.cube("cabo", (7, 3.5, 7.25), (9, 8.5, 8.75), H),
        G.cube("pomo", (5.5, 8.5, 6.75), (10.5, 10.5, 9.25), H),
    ]
    G.emit("item", "signature_stamp", els, H, "items", SIGNATURE_DISPLAY, only=only)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([1, 1, 10, 10], outline=(150, 110, 56, 255), width=2)
    d.ellipse([3, 3, 8, 8], fill=(170, 210, 230, 200))
    d.point((4, 4), fill=(240, 250, 255, 255))
    d.point((5, 4), fill=(240, 250, 255, 255))
    d.line([(9, 9), (14, 14)], fill=(80, 52, 28, 255), width=2)
    tex("item/magnifier", img)
    G.write_json(os.path.join(G.ASSETS, "models", "item", "magnifier.json"), {
        "parent": "minecraft:item/handheld", "textures": {"layer0": "closelook:item/magnifier"}})
    R_ = os.path.join(DATA, "recipes")
    G.write_json(os.path.join(R_, "signature_stamp.json"), {
        "type": "minecraft:crafting_shaped", "pattern": [" S ", "PPP", " I "],
        "key": {"S": {"item": "minecraft:stick"}, "P": {"tag": "minecraft:planks"}, "I": {"item": "minecraft:ink_sac"}},
        "result": {"item": "closelook:signature_stamp"}})
    G.write_json(os.path.join(R_, "magnifier.json"), {
        "type": "minecraft:crafting_shaped", "pattern": ["G", "S"],
        "key": {"G": {"item": "minecraft:glass_pane"}, "S": {"item": "minecraft:stick"}},
        "result": {"item": "closelook:magnifier"}})
