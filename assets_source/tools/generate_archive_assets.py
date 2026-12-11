"""
Gera os recursos do Bloco de Arquivo e das pastas (Fase 7), reaproveitando as funções de
generate_assets.py:
  * textures/block/archive_body.png, archive_drawer.png, archive_top.png, archive_label.png
  * models/block/archive.json + assets_source/blockbench/blocks/archive.bbmodel (fonte editável)
  * models/item/archive.json, blockstates/archive.json
  * textures/item/archive_folder.png e archive_folder_blank.png, models/item/archive_folder*.json

Uso: python assets_source/tools/generate_archive_assets.py
Depois de editar o arquivo no Blockbench, exporte por lá e não rode este script de novo para o modelo.
"""
import importlib.util
import os
import random

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("ga", os.path.join(HERE, "generate_assets.py"))
ga = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ga)

STEEL = (88, 96, 92)
WALNUT = ga.WALNUT


def tex_archive_body(seed):
    return ga.tex_desk_side(WALNUT, seed)


def tex_archive_top(seed):
    return ga.tex_wood(ga.shade(WALNUT, 1.05), seed)


def tex_archive_drawer(seed):
    """Frente de gaveta: moldura, porta-etiqueta de latão com etiqueta clara e puxador."""
    img = ga.tex_desk_side(ga.shade(WALNUT, 1.08), seed)
    px = img.load()
    dark = ga.shade(WALNUT, 0.55) + (255,)
    for i in range(16):
        px[i, 0] = dark
        px[i, 15] = dark
        px[0, i] = dark
        px[15, i] = dark
    brass = (196, 160, 78)
    for x in range(4, 12):
        px[x, 3] = brass + (255,)
        px[x, 7] = ga.shade(brass, 0.7) + (255,)
    for y in range(3, 8):
        px[4, y] = brass + (255,)
        px[11, y] = ga.shade(brass, 0.7) + (255,)
    rnd = random.Random(seed)
    for x in range(5, 11):
        for y in range(4, 7):
            px[x, y] = ga.shade((236, 229, 210), 1 + rnd.uniform(-0.03, 0.03)) + (255,)
    for x in range(6, 10):
        px[x, 5] = (90, 84, 76, 255)
    for x in range(6, 10):
        px[x, 11] = brass + (255,)
        px[x, 12] = ga.shade(brass, 0.65) + (255,)
    return img


def tex_folder_item(filled):
    img = ga.new()
    px = img.load()
    kraft = (176, 140, 92)
    edge = (120, 92, 58)
    for x in range(1, 15):
        for y in range(4, 15):
            px[x, y] = ga.shade(kraft, 1.0 if (x + y) % 5 else 0.95) + (255,)
    for x in range(1, 7):
        for y in range(2, 4):
            px[x, y] = ga.shade(kraft, 0.92) + (255,)
    for x in range(1, 15):
        px[x, 14] = edge + (255,)
        px[x, 4] = ga.shade(kraft, 1.1) + (255,)
    for y in range(2, 15):
        px[1, y] = edge + (255,)
        px[14, y] = edge + (255,)
    if filled:
        for x in range(3, 13):
            px[x, 5] = (236, 229, 210, 255)
            px[x, 6] = (236, 229, 210, 255)
        for x in range(4, 11):
            px[x, 9] = (90, 70, 46, 255)
        for x in range(4, 8):
            px[x, 11] = (90, 70, 46, 255)
        px[12, 9] = (176, 70, 56, 255)
        px[12, 10] = (176, 70, 56, 255)
    return img


ga.TEXTURES.update({
    "block/archive_body": lambda: tex_archive_body(61),
    "block/archive_top": lambda: tex_archive_top(62),
    "block/archive_drawer": lambda: tex_archive_drawer(63),
})


def archive():
    """Arquivo de gavetas (frente para o norte): corpo, tampo, três gavetas com puxador e rodapé."""
    B, T, D = "block/archive_body", "block/archive_top", "block/archive_drawer"
    els = [
        ga.cube("corpo", (1, 1, 1.5), (15, 15, 15), B, {"up": T, "down": T}),
        ga.cube("tampo", (0.5, 15, 1), (15.5, 16, 15.5), B, {"up": T, "down": T}),
        ga.cube("rodape", (1.5, 0, 2), (14.5, 1, 14.5), B),
    ]
    for i, (y0, y1) in enumerate(((1.5, 5.8), (6.0, 10.3), (10.5, 14.8))):
        els.append(ga.cube(f"gaveta_{i + 1}", (1.5, y0, 0.8), (14.5, y1, 1.5), B, {"north": D}, full_uv=["north"]))
    return els


def main():
    for key in ("block/archive_body", "block/archive_top", "block/archive_drawer"):
        path = os.path.join(ga.ASSETS, "textures", key + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        ga.texture_png(key).save(path)
    ga.emit("block", "archive", archive(), "block/archive_body", "blocks")
    ga.write_json(os.path.join(ga.ASSETS, "models", "item", "archive.json"), {"parent": "closelook:block/archive"})
    rot_y = {"north": 0, "east": 90, "south": 180, "west": 270}
    states = {"variants": {}}
    for facing, y in rot_y.items():
        v = {"model": "closelook:block/archive"}
        if y:
            v["y"] = y
        states["variants"][f"facing={facing}"] = v
    ga.write_json(os.path.join(ga.ASSETS, "blockstates", "archive.json"), states)
    tex = os.path.join(ga.ASSETS, "textures", "item")
    tex_folder_item(True).save(os.path.join(tex, "archive_folder.png"))
    tex_folder_item(False).save(os.path.join(tex, "archive_folder_blank.png"))
    ga.write_json(os.path.join(ga.ASSETS, "models", "item", "archive_folder_filled.json"),
                  {"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/archive_folder"}})
    ga.write_json(os.path.join(ga.ASSETS, "models", "item", "archive_folder.json"),
                  {"parent": "minecraft:item/generated", "textures": {"layer0": "closelook:item/archive_folder_blank"},
                   "overrides": [{"predicate": {"closelook:filled": 1}, "model": "closelook:item/archive_folder_filled"}]})
    print("ok")


if __name__ == "__main__":
    main()
