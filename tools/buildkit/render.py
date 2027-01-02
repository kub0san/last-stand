#!/usr/bin/env python3
"""Offline preview renderer for Last Stand blueprint exports.

Reads the JSON written by BlueprintExportTest (build/blueprints/<name>.json) and renders:
  * an isometric view (hidden blocks culled, optional --max-y cutaway to expose interiors)
  * a top-down floor-plan slice (--top MIN MAX) with path/spawn/core overlays

Usage:
  python tools/buildkit/render.py build/blueprints/warehouse.json --out build/blueprints/renders
  python tools/buildkit/render.py build/blueprints/warehouse.json --max-y 108 --suffix _cutaway
  python tools/buildkit/render.py build/blueprints/warehouse.json --top 99 108 --suffix _plan
"""
import argparse
import json
import os
import sys

from PIL import Image, ImageDraw

# Material -> RGB. Colours are chosen to read like the real block at small scale.
COLORS = {
    # stone family
    "STONE": (125, 125, 125), "STONE_BRICKS": (132, 132, 132), "CRACKED_STONE_BRICKS": (110, 110, 110),
    "MOSSY_STONE_BRICKS": (110, 126, 98), "CHISELED_STONE_BRICKS": (142, 142, 142),
    "SMOOTH_STONE": (162, 162, 162), "SMOOTH_STONE_SLAB": (150, 150, 150),
    "STONE_BRICK_SLAB": (126, 126, 126), "STONE_BRICK_WALL": (116, 116, 116),
    "COBBLESTONE": (112, 112, 112), "COBBLED_DEEPSLATE": (70, 70, 76), "DEEPSLATE_BRICKS": (72, 72, 80),
    "DEEPSLATE_TILES": (58, 58, 66), "POLISHED_DEEPSLATE": (86, 86, 94),
    "CRACKED_DEEPSLATE_BRICKS": (64, 64, 70), "CRACKED_DEEPSLATE_TILES": (52, 52, 58),
    "DEEPSLATE_TILE_WALL": (60, 60, 68), "ANDESITE": (136, 136, 136), "POLISHED_ANDESITE": (152, 152, 152),
    "ANDESITE_WALL": (124, 124, 124), "TUFF": (108, 109, 102), "GRANITE": (152, 106, 90),
    "POLISHED_ANDESITE_STAIRS": (146, 146, 146), "BASALT": (80, 80, 86),
    "ORANGE_TERRACOTTA": (162, 84, 46), "BROWN_TERRACOTTA": (78, 52, 36),
    "COARSE_DIRT": (120, 86, 60),
    # concrete
    "GRAY_CONCRETE": (56, 59, 64), "LIGHT_GRAY_CONCRETE": (126, 126, 116),
    "YELLOW_CONCRETE": (240, 175, 22), "BLACK_CONCRETE": (10, 12, 18), "RED_CONCRETE": (142, 32, 32),
    # copper / metal
    "COPPER_BLOCK": (192, 107, 79), "EXPOSED_COPPER": (161, 125, 103), "WEATHERED_COPPER": (108, 153, 110),
    "OXIDIZED_COPPER": (82, 162, 132),
    "WAXED_COPPER_BLOCK": (192, 107, 79), "WAXED_EXPOSED_COPPER": (166, 122, 94),
    "WAXED_WEATHERED_COPPER": (106, 148, 112), "WAXED_OXIDIZED_COPPER": (80, 160, 130),
    "WAXED_EXPOSED_CUT_COPPER": (162, 118, 92), "WAXED_WEATHERED_CUT_COPPER": (100, 142, 106),
    "WAXED_OXIDIZED_CUT_COPPER": (78, 150, 122),
    "WAXED_WEATHERED_CUT_COPPER_SLAB": (96, 138, 102), "WAXED_EXPOSED_CUT_COPPER_SLAB": (156, 114, 90),
    "WAXED_EXPOSED_COPPER_GRATE": (140, 108, 92), "WAXED_WEATHERED_COPPER_GRATE": (96, 136, 104),
    "WAXED_OXIDIZED_COPPER_GRATE": (76, 144, 118),
    "RAW_IRON_BLOCK": (166, 135, 107), "IRON_BLOCK": (218, 218, 220), "IRON_BARS": (176, 176, 182),
    "IRON_CHAIN": (150, 150, 156), "IRON_TRAPDOOR": (188, 188, 194),
    # wood
    "SPRUCE_PLANKS": (114, 84, 48), "SPRUCE_SLAB": (104, 76, 44), "SPRUCE_TRAPDOOR": (100, 72, 42),
    "SPRUCE_LOG": (70, 50, 30), "SPRUCE_FENCE": (108, 80, 46), "SPRUCE_STAIRS": (112, 82, 46),
    "STRIPPED_SPRUCE_LOG": (140, 108, 70), "OAK_PLANKS": (162, 130, 78), "OAK_FENCE": (150, 120, 72),
    "OAK_TRAPDOOR": (140, 110, 65), "DARK_OAK_DOOR": (66, 43, 22), "DARK_OAK_TRAPDOOR": (60, 40, 20),
    "STRIPPED_BIRCH_WOOD": (196, 179, 123), "NOTE_BLOCK": (112, 86, 56), "BARREL": (122, 92, 56),
    "BOOKSHELF": (142, 112, 76), "CARTOGRAPHY_TABLE": (130, 100, 70), "SMITHING_TABLE": (100, 80, 60),
    "BLAST_FURNACE": (92, 92, 98), "SMOKER": (102, 92, 82), "HOPPER": (72, 72, 78), "ANVIL": (62, 62, 68),
    "BREWING_STAND": (160, 140, 80), "CAULDRON": (72, 72, 78), "WATER_CAULDRON": (60, 90, 150),
    "COMPOSTER": (110, 80, 50), "LADDER": (150, 120, 70), "HAY_BLOCK": (170, 140, 40),
    # wool / carpets
    "WHITE_WOOL": (233, 236, 236), "LIGHT_GRAY_WOOL": (142, 142, 134), "GREEN_WOOL": (84, 109, 27),
    "BROWN_WOOL": (114, 71, 40), "BLACK_WOOL": (26, 26, 32), "RED_WOOL": (160, 39, 34),
    "WHITE_CARPET": (235, 235, 235), "LIGHT_GRAY_CARPET": (160, 160, 155), "BROWN_CARPET": (110, 70, 40),
    # glass / light
    "GLASS": (170, 210, 225), "LIGHT_BLUE_STAINED_GLASS": (120, 180, 220),
    "LIGHT_GRAY_STAINED_GLASS": (150, 155, 160), "GRAY_STAINED_GLASS": (80, 90, 100),
    "LANTERN": (242, 200, 90), "SEA_LANTERN": (172, 232, 226), "GLOWSTONE": (240, 220, 130),
    # sandstone / blackstone / props
    "SMOOTH_SANDSTONE": (225, 215, 175), "SMOOTH_SANDSTONE_SLAB": (215, 205, 165),
    "SANDSTONE_WALL": (210, 200, 160), "POLISHED_BLACKSTONE_BRICKS": (48, 44, 52),
    "POLISHED_BLACKSTONE_WALL": (40, 36, 44), "CHISELED_POLISHED_BLACKSTONE": (56, 52, 60),
    "DEAD_BUSH": (120, 90, 50), "COBWEB": (222, 222, 222), "CAMPFIRE": (210, 120, 40),
    "LIGHTNING_ROD": (180, 110, 80), "STONE_SLAB": (128, 128, 128), "SMOOTH_STONE_SLAB ": (150, 150, 150),
}
TRANSPARENT = {"GLASS", "LIGHT_BLUE_STAINED_GLASS", "LIGHT_GRAY_STAINED_GLASS", "GRAY_STAINED_GLASS",
               "IRON_BARS", "IRON_CHAIN", "LANTERN", "COBWEB", "DEAD_BUSH", "LADDER",
               "OAK_FENCE", "SPRUCE_FENCE", "ANDESITE_WALL", "DEEPSLATE_TILE_WALL", "STONE_BRICK_WALL",
               "SANDSTONE_WALL", "POLISHED_BLACKSTONE_WALL", "IRON_TRAPDOOR", "OAK_TRAPDOOR", "SPRUCE_TRAPDOOR",
               "SPRUCE_SLAB", "WAXED_WEATHERED_CUT_COPPER_SLAB", "SMOOTH_STONE_SLAB", "SMOOTH_SANDSTONE_SLAB",
               "STONE_BRICK_SLAB"}


def color_for(name):
    key = name.upper()
    if key in COLORS:
        return COLORS[key]
    h = 0
    for ch in key:
        h = (h * 131 + ord(ch)) & 0xFFFFFF
    return (80 + (h & 0x7F), 80 + ((h >> 8) & 0x7F), 80 + ((h >> 16) & 0x7F))


def shade(rgb, factor):
    return tuple(max(0, min(255, int(c * factor))) for c in rgb)


def load(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def render_iso(data, out_path, max_y=None, min_y=None, tile_h=8, title=None):
    blocks = [b for b in data["blocks"]
              if (max_y is None or b["y"] <= max_y) and (min_y is None or b["y"] >= min_y)]
    occupied = {(b["x"], b["y"], b["z"]): b["m"] for b in blocks}
    xs = [b["x"] for b in blocks]
    ys = [b["y"] for b in blocks]
    zs = [b["z"] for b in blocks]
    min_x, max_x = min(xs), max(xs) + 1
    min_z, max_z = min(zs), max(zs) + 1
    min_yv, max_yv = min(ys), max(ys) + 1
    tile_w = tile_h * 2

    def proj(x, y, z):
        return ((x - z) * tile_h, (x + z) * (tile_h // 2) - (y - min_yv) * tile_h)

    # bounding box in screen space
    corners = [proj(min_x, max_yv, min_z), proj(max_x, max_yv, min_z), proj(min_x, max_yv, max_z),
               proj(max_x, max_yv, max_z), proj(min_x, min_yv, min_z), proj(max_x, min_yv, min_z),
               proj(min_x, min_yv, max_z), proj(max_x, min_yv, max_z)]
    min_sx = min(c[0] for c in corners)
    min_sy = min(c[1] for c in corners)
    max_sx = max(c[0] for c in corners)
    max_sy = max(c[1] for c in corners)
    pad = 16
    width = max_sx - min_sx + pad * 2
    height = max_sy - min_sy + pad * 2
    img = Image.new("RGB", (width, height), (24, 26, 32))
    draw = ImageDraw.Draw(img)

    def sp(x, y, z):
        sx, sy = proj(x, y, z)
        return (sx - min_sx + pad, sy - min_sy + pad)

    # visible surface only
    def visible(x, y, z):
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            if (x + dx, y + dy, z + dz) not in occupied:
                return True
        return False

    order = sorted(blocks, key=lambda b: (b["x"] + b["y"] + b["z"], b["y"], b["x"]))
    drawn = 0
    for b in order:
        x, y, z, m = b["x"], b["y"], b["z"], b["m"].upper()
        if not visible(x, y, z):
            continue
        base = color_for(m)
        top = [sp(x, y + 1, z), sp(x + 1, y + 1, z), sp(x + 1, y + 1, z + 1), sp(x, y + 1, z + 1)]
        left = [sp(x, y, z + 1), sp(x + 1, y, z + 1), sp(x + 1, y + 1, z + 1), sp(x, y + 1, z + 1)]
        right = [sp(x + 1, y, z), sp(x + 1, y, z + 1), sp(x + 1, y + 1, z + 1), sp(x + 1, y + 1, z)]
        if m in TRANSPARENT:
            # light, semi-opaque props: skip side faces for thin things, keep silhouette readable
            draw.polygon(left, fill=shade(base, 0.72))
            draw.polygon(right, fill=shade(base, 0.58))
            draw.polygon(top, fill=base)
        else:
            draw.polygon(left, fill=shade(base, 0.78))
            draw.polygon(right, fill=shade(base, 0.62))
            draw.polygon(top, fill=base)
        drawn += 1
    if title:
        draw.rectangle([0, 0, width, 18], fill=(16, 18, 22))
        draw.text((6, 4), title, fill=(230, 230, 230))
    img.save(out_path)
    print(f"iso  {out_path}: {width}x{height}, {drawn}/{len(blocks)} blocks drawn")
    return out_path


def render_top(data, out_path, y_min, y_max, scale=7, title=None):
    blocks = data["blocks"]
    xs = [b["x"] for b in blocks]
    zs = [b["z"] for b in blocks]
    min_x, max_x = min(xs), max(xs) + 1
    min_z, max_z = min(zs), max(zs) + 1
    width = (max_x - min_x) * scale
    height = (max_z - min_z) * scale
    img = Image.new("RGB", (width, height), (20, 22, 28))
    draw = ImageDraw.Draw(img)

    # highest block per column inside the slice
    top = {}
    for b in blocks:
        if y_min <= b["y"] <= y_max:
            key = (b["x"], b["z"])
            if key not in top or b["y"] > top[key][0]:
                top[key] = (b["y"], b["m"])
    for (x, z), (y, m) in top.items():
        px = (x - min_x) * scale
        pz = (z - min_z) * scale
        c = color_for(m)
        draw.rectangle([px, pz, px + scale - 1, pz + scale - 1], fill=c)

    # overlays: paths, spawns, core
    palette = [(255, 90, 90), (90, 200, 255), (255, 220, 80), (180, 120, 255)]
    for i, path in enumerate(data.get("paths", [])):
        col = palette[i % len(palette)]
        pts = [((w[0] - min_x) * scale + scale // 2, (w[2] - min_z) * scale + scale // 2) for w in path["waypoints"]]
        for a, b in zip(pts, pts[1:]):
            draw.line([a, b], fill=col, width=2)
        for p in pts:
            draw.ellipse([p[0] - 2, p[1] - 2, p[0] + 2, p[1] + 2], fill=col)
    for s in data.get("spawns", []):
        cx = (s[0] - min_x) * scale + scale // 2
        cz = (s[2] - min_z) * scale + scale // 2
        draw.rectangle([cx - 4, cz - 4, cx + 4, cz + 4], fill=(255, 60, 60), outline=(255, 255, 255))
    core = data.get("core")
    if core:
        cx = (core[0] - min_x) * scale + scale // 2
        cz = (core[2] - min_z) * scale + scale // 2
        draw.ellipse([cx - 6, cz - 6, cx + 6, cz + 6], fill=(255, 215, 0), outline=(255, 255, 255))
    if title:
        draw.rectangle([0, 0, width, 16], fill=(16, 18, 22))
        draw.text((4, 3), title, fill=(230, 230, 230))
    img.save(out_path)
    print(f"plan {out_path}: {width}x{height}, slice y {y_min}..{y_max}, {len(top)} columns")
    return out_path


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("blueprint")
    ap.add_argument("--out", default="build/blueprints/renders")
    ap.add_argument("--suffix", default="")
    ap.add_argument("--max-y", type=int, default=None)
    ap.add_argument("--min-y", type=int, default=None)
    ap.add_argument("--top", nargs=2, type=int, metavar=("MIN_Y", "MAX_Y"), default=None)
    ap.add_argument("--tile", type=int, default=8)
    args = ap.parse_args()

    data = load(args.blueprint)
    name = data.get("name", os.path.splitext(os.path.basename(args.blueprint))[0])
    os.makedirs(args.out, exist_ok=True)
    if args.top:
        title = f"{name} floor plan y {args.top[0]}..{args.top[1]} (red=spawns, gold=core, lines=paths)"
        render_top(data, os.path.join(args.out, f"{name}{args.suffix}_plan.png"), args.top[0], args.top[1], title=title)
    else:
        title = f"{name} isometric" + (f" (y<={args.max_y})" if args.max_y is not None else "")
        render_iso(data, os.path.join(args.out, f"{name}{args.suffix}.png"), max_y=args.max_y,
                   min_y=args.min_y, tile_h=args.tile, title=title)


if __name__ == "__main__":
    main()
