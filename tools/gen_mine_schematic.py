#!/usr/bin/env python3
"""Generate the polished 'Mine' Sponge v3 schematic bundled with Last Stand.

Run from the project root:
    python tools/gen_mine_schematic.py

Output: src/main/resources/structures/mine.schem.gz

The layout is inspired by the Underground map from Final Stand 2 (three lanes,
one elevated centre lane with drop-downs, converging side paths, a tall ceiling
shaft over the shop, barricaded main tunnels and side/secret tunnel alcoves),
rebuilt as a clean, connected, well-lit Minecraft mine.

Coordinates below are world coordinates; the schematic stores local coordinates
relative to ORIGIN = (-48, 96, -64), matching dev.laststand.map.MineSchematic.
"""

from __future__ import annotations

import gzip
import math
import os
import struct
from collections import deque

W, H, L = 96, 48, 128
OX, OY, OZ = -48, 96, -64
MIN_X, MAX_X = OX, OX + W - 1
MIN_Y, MAX_Y = OY, OY + H - 1
MIN_Z, MAX_Z = OZ, OZ + L - 1
DATA_VERSION = 5023  # matches the source underground.schem (Paper 26.3)

AIR = "minecraft:air"
BEDROCK = "minecraft:bedrock"
DEEPSLATE = "minecraft:deepslate"
STONE = "minecraft:stone"
ANDESITE = "minecraft:andesite"
GRANITE = "minecraft:granite"
DIORITE = "minecraft:diorite"
TUFF = "minecraft:tuff"
GRAVEL = "minecraft:gravel"
SMOOTH_STONE = "minecraft:smooth_stone"
STONE_BRICKS = "minecraft:stone_bricks"
MOSSY_BRICKS = "minecraft:mossy_stone_bricks"
STONE_BRICK_SLAB = "minecraft:stone_brick_slab[type=bottom,waterlogged=false]"
MOSSY_SLAB = "minecraft:mossy_stone_brick_slab[type=bottom,waterlogged=false]"
DEEPSLATE_TILES = "minecraft:deepslate_tiles"
DEEPSLATE_BRICKS = "minecraft:deepslate_bricks"
ORANGE_TERRACOTTA = "minecraft:orange_terracotta"
RED_TERRACOTTA = "minecraft:red_terracotta"
SMOOTH_SANDSTONE = "minecraft:smooth_sandstone"
BLACK_CONCRETE = "minecraft:black_concrete"
YELLOW_GLASS = "minecraft:yellow_stained_glass"
GLOWSTONE = "minecraft:glowstone"
SEA_LANTERN = "minecraft:sea_lantern"
LANTERN = "minecraft:lantern[hanging=true,waterlogged=false]"
CHAIN = "minecraft:iron_chain"
SPRUCE_PLANKS = "minecraft:spruce_planks"
OAK_PLANKS = "minecraft:oak_planks"
SPRUCE_LOG_Y = "minecraft:spruce_log[axis=y]"
SPRUCE_LOG_X = "minecraft:spruce_log[axis=x]"
SPRUCE_LOG_Z = "minecraft:spruce_log[axis=z]"
SPRUCE_SLAB_B = "minecraft:spruce_slab[type=bottom,waterlogged=false]"
SPRUCE_SLAB_T = "minecraft:spruce_slab[type=top,waterlogged=false]"
SPRUCE_STAIRS_N = "minecraft:spruce_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]"
SPRUCE_STAIRS_S = "minecraft:spruce_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]"
SPRUCE_STAIRS_E = "minecraft:spruce_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]"
SPRUCE_STAIRS_W = "minecraft:spruce_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]"
RAIL_NS = "minecraft:rail[shape=north_south,waterlogged=false]"
RAIL_EW = "minecraft:rail[shape=east_west,waterlogged=false]"
DRIP_TIP = "minecraft:pointed_dripstone[thickness=tip,vertical_direction=down,waterlogged=false]"
DRIP_MID = "minecraft:pointed_dripstone[thickness=middle,vertical_direction=down,waterlogged=false]"
DRIP_BASE = "minecraft:pointed_dripstone[thickness=base,vertical_direction=down,waterlogged=false]"
WATER = "minecraft:water[level=0]"
COAL_ORE = "minecraft:coal_ore"
IRON_ORE = "minecraft:iron_ore"
COPPER_ORE = "minecraft:copper_ore"
GOLD_ORE = "minecraft:gold_ore"
DEEPSLATE_IRON = "minecraft:deepslate_iron_ore"
DEEPSLATE_LAPIS = "minecraft:deepslate_lapis_ore"
DEEPSLATE_REDSTONE = "minecraft:deepslate_redstone_ore[lit=false]"
BARREL = "minecraft:barrel"
BOOKSHELF = "minecraft:bookshelf"
ORANGE_CARPET = "minecraft:orange_carpet"


def h(x: int, y: int, z: int) -> int:
    return ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 0xFFFFFFFF


class Schematic:
    def __init__(self):
        self.palette: dict[str, int] = {AIR: 0}
        self.names: list[str] = [AIR]
        self.data = bytearray(W * H * L)

    def idx(self, x: int, y: int, z: int) -> int | None:
        lx, ly, lz = x - OX, y - OY, z - OZ
        if 0 <= lx < W and 0 <= ly < H and 0 <= lz < L:
            return lx + W * (lz + L * ly)
        return None

    def set(self, x: int, y: int, z: int, mat: str):
        i = self.idx(x, y, z)
        if i is None:
            return
        p = self.palette.get(mat)
        if p is None:
            p = len(self.names)
            self.palette[mat] = p
            self.names.append(mat)
        self.data[i] = p

    def get(self, x: int, y: int, z: int) -> str:
        i = self.idx(x, y, z)
        return self.names[self.data[i]] if i is not None else BEDROCK

    def is_air(self, x: int, y: int, z: int) -> bool:
        i = self.idx(x, y, z)
        return i is None or self.data[i] == 0

    def fill(self, x0, x1, y0, y1, z0, z1, mat: str, only_air=False, only_solid=False):
        for z in range(max(z0, MIN_Z), min(z1, MAX_Z) + 1):
            for y in range(max(y0, MIN_Y), min(y1, MAX_Y) + 1):
                for x in range(max(x0, MIN_X), min(x1, MAX_X) + 1):
                    if only_air and not self.is_air(x, y, z):
                        continue
                    if only_solid and self.is_air(x, y, z):
                        continue
                    self.set(x, y, z, mat)

    def floor(self, x0, x1, y, z0, z1, mat=SMOOTH_STONE):
        self.fill(x0, x1, y, y, z0, z1, mat)

    def clear(self, x0, x1, y0, y1, z0, z1):
        self.fill(x0, x1, y0, y1, z0, z1, AIR)


def strata(s: Schematic):
    """Solid rock shell with geological banding, ore veins and bedrock floor."""
    for z in range(MIN_Z, MAX_Z + 1):
        for y in range(MIN_Y, MAX_Y + 1):
            for x in range(MIN_X, MAX_X + 1):
                if y == MIN_Y:
                    s.set(x, y, z, BEDROCK)
                    continue
                n = h(x, y, z)
                band = y + (n % 5) - 2
                if band < 108:
                    base = DEEPSLATE
                elif band < 122:
                    base = STONE if (n >> 8) % 3 else DEEPSLATE
                else:
                    base = STONE
                r = (n >> 16) % 100
                if r < 8:
                    base = ANDESITE
                elif r < 12:
                    base = TUFF
                elif r < 15:
                    base = GRANITE
                elif r < 18:
                    base = DIORITE
                s.set(x, y, z, base)


def arch_z(s: Schematic, xc, halfw, z0, z1, fy, height, floor_mat=SMOOTH_STONE, rail=False):
    """Carve a vaulted tunnel running along Z with a flat floor at fy."""
    for z in range(z0, z1 + 1):
        for dx in range(-halfw, halfw + 1):
            x = xc + dx
            t = abs(dx) / max(1, halfw)
            top = fy + height - round(2.2 * t * t)
            s.set(x, fy, z, floor_mat)
            for y in range(fy + 1, top + 1):
                s.set(x, y, z, AIR)
        if rail and not s.is_air(xc, fy, z) and s.get(xc, fy + 1, z) == AIR:
            s.set(xc, fy + 1, z, RAIL_NS)


def arch_x(s: Schematic, zc, halfw, x0, x1, fy, height, floor_mat=SMOOTH_STONE, rail=False):
    for x in range(x0, x1 + 1):
        for dz in range(-halfw, halfw + 1):
            z = zc + dz
            t = abs(dz) / max(1, halfw)
            top = fy + height - round(2.0 * t * t)
            s.set(x, fy, z, floor_mat)
            for y in range(fy + 1, top + 1):
                s.set(x, y, z, AIR)
        if rail and not s.is_air(x, fy, zc) and s.get(x, fy + 1, zc) == AIR:
            s.set(x, fy + 1, zc, RAIL_EW)


def ramp_z(s: Schematic, x0, x1, z0, z1, fy0, fy1, headroom=6, floor_mat=STONE_BRICKS):
    """Walkable staircase along Z (1-block rise per 2 blocks)."""
    span = max(1, z1 - z0)
    for z in range(z0, z1 + 1):
        t = (z - z0) / span
        fy = round(fy0 + (fy1 - fy0) * t)
        for x in range(x0, x1 + 1):
            s.set(x, fy, z, floor_mat)
            for y in range(fy + 1, fy + 1 + headroom):
                s.set(x, y, z, AIR)


def timber_arch_z(s: Schematic, xc, halfw, z, fy, height, with_lantern=True):
    """Spruce timber support frame across a Z-running tunnel."""
    ys = fy + 1
    ye = fy + height - 2
    s.set(xc - halfw, ys, z, SPRUCE_LOG_Y)
    s.set(xc - halfw, ye, z, SPRUCE_LOG_Y)
    s.set(xc + halfw, ys, z, SPRUCE_LOG_Y)
    s.set(xc + halfw, ye, z, SPRUCE_LOG_Y)
    for x in range(xc - halfw + 1, xc + halfw):
        s.set(x, ye + 1, z, SPRUCE_LOG_X)
    # diagonal knee braces
    s.set(xc - halfw + 1, ye, z, SPRUCE_STAIRS_E)
    s.set(xc + halfw - 1, ye, z, SPRUCE_STAIRS_W)
    if with_lantern:
        s.set(xc, ye, z, CHAIN)
        s.set(xc, ye - 1, z, LANTERN)


def timber_arch_x(s: Schematic, zc, halfw, x, fy, height, with_lantern=True):
    ys = fy + 1
    ye = fy + height - 2
    s.set(x, ys, zc - halfw, SPRUCE_LOG_Y)
    s.set(x, ye, zc - halfw, SPRUCE_LOG_Y)
    s.set(x, ys, zc + halfw, SPRUCE_LOG_Y)
    s.set(x, ye, zc + halfw, SPRUCE_LOG_Y)
    for z in range(zc - halfw + 1, zc + halfw):
        s.set(x, ye + 1, z, SPRUCE_LOG_Z)
    if with_lantern:
        s.set(x, ye, zc, CHAIN)
        s.set(x, ye - 1, zc, LANTERN)


def torches_and_props(s: Schematic, x, y, z):
    """Small crates / barrels beside a wall."""
    s.set(x, y, z, SPRUCE_PLANKS)
    s.set(x + 1, y, z, SPRUCE_PLANKS)
    s.set(x, y + 1, z, SPRUCE_PLANKS)
    s.set(x + 1, y + 1, z, BARREL)
    s.set(x, y + 2, z, SPRUCE_SLAB_B)


def floor_texture(s: Schematic, x0, x1, y, z0, z1, seed=0):
    for z in range(z0, z1 + 1):
        for x in range(x0, x1 + 1):
            if s.get(x, y, z) in (AIR, DEEPSLATE, STONE, ANDESITE, TUFF, GRANITE, DIORITE):
                r = (h(x + seed, y, z) >> 24) % 100
                if r < 12:
                    s.set(x, y, z, GRAVEL)
                elif r < 22:
                    s.set(x, y, z, STONE_BRICKS)
                elif r < 26:
                    s.set(x, y, z, MOSSY_BRICKS)


def ore_veins(s: Schematic, zones):
    """Scatter compact ore veins on exposed rock walls/ceilings of carved zones."""
    ores = [COAL_ORE, IRON_ORE, DEEPSLATE_IRON, COPPER_ORE, DEEPSLATE_LAPIS, DEEPSLATE_REDSTONE, GOLD_ORE]
    rock = (DEEPSLATE, STONE, ANDESITE, TUFF, GRANITE, DIORITE)
    for (x0, x1, y0, y1, z0, z1, count, seed) in zones:
        for i in range(count):
            n = h(i + seed, seed, i * 31 + 7)
            x = x0 + (n % max(1, x1 - x0 + 1))
            z = z0 + ((n >> 8) % max(1, z1 - z0 + 1))
            y = y0 + ((n >> 16) % max(1, y1 - y0 + 1))
            mat = ores[(n >> 24) % len(ores)]
            # Only cluster where the vein is visible from a carved corridor/room
            exposed = any(s.get(x + dx, y + dy, z + dz) == AIR
                          for dx, dy, dz in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1)))
            if not exposed:
                continue
            for dx, dy, dz in ((0, 0, 0), (1, 0, 0), (0, 1, 0), (0, 0, 1)):
                px, py, pz = x + dx, y + dy, z + dz
                if s.get(px, py, pz) in rock:
                    s.set(px, py, pz, mat)


def dripstone(s: Schematic, zones):
    for (x0, x1, y0, y1, z0, z1, count, seed) in zones:
        for i in range(count):
            n = h(i + seed * 17, seed, i * 13 + 5)
            x = x0 + (n % max(1, x1 - x0 + 1))
            z = z0 + ((n >> 8) % max(1, z1 - z0 + 1))
            y = y1
            # find ceiling: first solid from y1 downward
            while y >= y0 and s.is_air(x, y, z):
                y -= 1
            if y < y0 or s.is_air(x, y, z):
                continue
            if not s.is_air(x, y - 1, z):
                continue
            s.set(x, y - 1, z, DRIP_BASE)
            if s.is_air(x, y - 2, z):
                s.set(x, y - 2, z, DRIP_MID)
            if s.is_air(x, y - 3, z):
                s.set(x, y - 3, z, DRIP_TIP)


def build_hall(s: Schematic):
    """Survivor base hall: warm sandstone/terracotta walls, jagged ceiling and tall skylight shaft."""
    # Octagonal hall footprint x=-26..26, z=-62..-34, floor y=100, ceiling y=124
    for z in range(-61, -34):
        for x in range(-25, 26):
            if abs(x) + abs(z + 48) > 38:
                continue
            s.floor(x, x, 100, z, z, SMOOTH_STONE)
            for y in range(101, 124):
                s.set(x, y, z, AIR)
    floor_texture(s, -24, 24, 100, -60, -35, 1)
    # Warm wall cladding along the hollowed rim
    for z in range(-62, -33):
        for x in range(-27, 28):
            if abs(x) + abs(z + 48) > 39 or abs(x) + abs(z + 48) < 36:
                continue
            if s.is_air(x, 108, z):
                continue
            for y in range(101, 122):
                t = (h(x, y, z) >> 20) % 100
                if y in (101, 102):
                    mat = SMOOTH_SANDSTONE
                elif y == 112:
                    mat = SMOOTH_SANDSTONE if (x + z) % 5 else DEEPSLATE_TILES
                elif (x + z) % 9 == 0:
                    mat = DEEPSLATE_TILES
                elif t < 70:
                    mat = ORANGE_TERRACOTTA
                elif t < 85:
                    mat = SMOOTH_SANDSTONE
                else:
                    mat = RED_TERRACOTTA
                s.set(x, y, z, mat)
            # Warm glowing wall slots (like the reference lobby/shop hall)
            if (x in (-21, 21) and -55 <= z <= -39 and (z + 60) % 6 == 0) or (
                z == -61 and x in (-16, -10, 10, 16)
            ):
                for y in (106, 107):
                    s.set(x, y, z, GLOWSTONE)
                    s.set(x + (1 if x < 0 else -1), y, z, YELLOW_GLASS)
    # Dark jagged ceiling facets around the hall
    for z in range(-61, -34):
        for x in range(-25, 26):
            if abs(x) + abs(z + 48) > 38:
                continue
            n = h(x, 122, z)
            depth = 1 + (n % 4)
            for y in range(124 - depth, 124):
                if n % 3 == 0:
                    s.set(x, y, z, DEEPSLATE_TILES)
                elif n % 3 == 1:
                    s.set(x, y, z, DEEPSLATE)
    # Gigantic ceiling shaft above the spawn/shop area (open to sky at y=143)
    for y in range(118, MAX_Y + 1):
        radius = 13 - int((y - 118) / 5)
        radius = max(8, radius)
        for z in range(-56, -38):
            for x in range(-16, 17):
                d = math.hypot(x * 0.9, z + 47)
                jag = ((h(x, y, z) >> 24) % 5 - 2) * 0.6
                if d <= radius + jag:
                    s.set(x, y, z, AIR)
                elif d <= radius + 2.4 + jag and y < 138:
                    s.set(x, y, z, DEEPSLATE_TILES if (h(x, y, z) % 3) else ANDESITE)
    # Sea lanterns / glowstone lining the upper shaft for dramatic down-light
    for y in range(132, 142, 3):
        for angle in range(0, 360, 30):
            rad = math.radians(angle)
            r = 10 - int((y - 132) / 4)
            x = round(math.cos(rad) * r)
            z = round(-47 + math.sin(rad) * r)
            if s.get(x, y, z) != AIR and h(x, y, z) % 2 == 0:
                s.set(x, y, z, SEA_LANTERN if angle % 60 == 0 else GLOWSTONE)
    # Decorative wall lanterns and floor detail
    for z in (-52, -44, -37):
        for x in (-21, 21):
            if s.is_air(x, 109, z):
                s.set(x, 110, z, SPRUCE_LOG_Z)
                s.set(x, 109, z, LANTERN)
    torches_and_props(s, -22, 101, -58)
    torches_and_props(s, 20, 101, -57)


def build_shop(s: Schematic):
    """Shop facade and lit interior at the north end of the hall."""
    # Interior behind facade
    s.clear(-8, 8, 101, 107, -60, -54)
    s.floor(-8, 8, 100, -60, -54, OAK_PLANKS)
    s.fill(-8, 8, 107, 107, -60, -54, GLOWSTONE)
    s.floor(-7, 7, 101, -60, -60, BOOKSHELF)
    s.fill(-6, -5, 101, 102, -59, -59, BARREL)
    s.fill(5, 6, 101, 102, -59, -59, BARREL)
    s.floor(-5, 5, 101, -57, -57, ORANGE_CARPET)
    # Facade plane at z=-53, facing south into the hall
    s.floor(-15, 15, 101, -53, -53, SMOOTH_STONE)
    s.floor(-15, 15, 102, -53, -53, BLACK_CONCRETE)
    s.floor(-15, 15, 107, -53, -53, BLACK_CONCRETE)
    s.floor(-15, 15, 108, -53, -53, SMOOTH_SANDSTONE)
    for x in range(-14, 15):
        s.set(x, 106, -53, ORANGE_TERRACOTTA)
        if x in (-12, -10, 10, 12):
            s.set(x, 106, -53, BLACK_CONCRETE)
            s.set(x, 106, -54, YELLOW_GLASS)
            s.set(x, 106, -55, GLOWSTONE)
    for x in (-15, -8, -3, 3, 8, 15):
        s.fill(x, x, 102, 107, -53, -53, BLACK_CONCRETE)
    for x in list(range(-14, -8)) + list(range(9, 15)):
        s.fill(x, x, 103, 105, -53, -53, RED_TERRACOTTA)
    # Glowing horizontal window bands (left and right of doorway)
    for x in list(range(-13, -8)) + list(range(9, 14)):
        s.set(x, 104, -53, GLOWSTONE)
        s.set(x, 104, -52, YELLOW_GLASS)
        s.set(x, 103, -52, SMOOTH_STONE)
        s.set(x, 105, -52, BLACK_CONCRETE)
    # Central doorway x=-2..2
    s.clear(-2, 2, 101, 105, -53, -53)
    s.floor(-2, 2, 106, -53, -53, BLACK_CONCRETE)
    s.set(-3, 101, -52, SPRUCE_PLANKS)
    s.set(3, 101, -52, SPRUCE_PLANKS)
    # Small warm lanterns flanking doorway
    s.set(-4, 104, -52, LANTERN)
    s.set(4, 104, -52, LANTERN)
    # Ammo dump / supply shelves to the right of the shop
    torches_and_props(s, 9, 101, -47)
    torches_and_props(s, -11, 101, -47)


def build_confluence(s: Schematic):
    """Wide kill-zone chamber connecting the base hall to the three lanes."""
    for z in range(-35, -21):
        for x in range(-22, 23):
            if abs(x) + abs(z + 28) > 33:
                continue
            s.floor(x, x, 100, z, z, STONE_BRICKS)
            s.clear(x, x, 101, 114, z, z)
    floor_texture(s, -20, 20, 100, -34, -22, 7)
    # Drain channel through the middle
    s.fill(-2, 2, 100, 100, -33, -23, BLACK_CONCRETE)
    s.fill(-1, 1, 101, 101, -33, -23, GRAVEL)
    # Defensive firing-line parapets at the hall mouth, with lane openings
    for x in list(range(-20, -6)) + list(range(7, 21)):
        if x % 4 != 0:
            s.set(x, 101, -34, STONE_BRICK_SLAB)
            if x % 3 == 0:
                s.set(x, 102, -34, MOSSY_SLAB)
    # Stone arch pillars framing the three lane mouths at z=-22
    for x in (-21, -11, -6, 6, 11, 21):
        s.fill(x, x, 101, 110, -22, -22, DEEPSLATE_BRICKS)
        s.set(x, 111, -22, STONE_BRICK_SLAB)
    s.fill(-21, 21, 112, 112, -22, -22, STONE_BRICKS)
    for x in (-16, 0, 16):
        s.set(x, 111, -22, LANTERN)


def build_side_lanes(s: Schematic):
    """West and east side lanes (floor y=100), timber arches, rails and alcoves."""
    for xc in (-16, 16):
        arch_z(s, xc, 4, -22, 36, 100, 12, SMOOTH_STONE, rail=True)
        floor_texture(s, xc - 4, xc + 4, 100, -22, 36, 3)
        for z in range(-18, 37, 8):
            timber_arch_z(s, xc, 4, z, 100, 12, with_lantern=(z % 16 == -2 or z % 16 == 6))
        # Wall niches / warm lamp sconces
        outer = xc - 5 if xc < 0 else xc + 5
        for z in range(-16, 36, 10):
            if s.get(outer, 105, z) not in (AIR,):
                s.set(outer, 105, z, GLOWSTONE)
                s.set(outer + (1 if xc > 0 else -1), 105, z, YELLOW_GLASS)
        dripstone(s, [(xc - 4, xc + 4, 106, 113, -20, 34, 12, abs(xc))])


def build_secret_shop(s: Schematic):
    """Secret shop tucked into the west wall off the left pathway (Underground nod)."""
    s.clear(-30, -21, 101, 109, -14, -6)
    s.floor(-30, -21, 100, -14, -6, OAK_PLANKS)
    for z in range(-14, -5):
        s.fill(-30, -30, 101, 108, z, z, ORANGE_TERRACOTTA)
    s.fill(-30, -30, 109, 109, -14, -6, SMOOTH_SANDSTONE)
    # Counter and lit window
    s.fill(-26, -24, 101, 101, -12, -8, RED_TERRACOTTA)
    s.fill(-26, -24, 102, 102, -12, -8, SPRUCE_SLAB_T)
    for z in (-12, -11, -9, -8):
        s.set(-30, 104, z, GLOWSTONE)
        s.set(-29, 104, z, YELLOW_GLASS)
    s.set(-27, 108, -10, CHAIN)
    s.set(-27, 107, -10, LANTERN)
    s.set(-28, 101, -13, BARREL)
    s.set(-28, 101, -7, BARREL)
    s.floor(-23, -22, 101, -12, -8, ORANGE_CARPET)


def build_secondary_tunnels(s: Schematic):
    """Four secondary tunnel alcoves branching off the side lanes."""
    for side in (-1, 1):
        outer = 20 if side > 0 else -20
        far = 30 if side > 0 else -30
        x0, x1 = (outer, far) if side > 0 else (far, outer)
        xc = 27 * side
        for zc in (5, 25):
            arch_x(s, zc, 3, x0, x1, 100, 8, SMOOTH_STONE, rail=True)
            timber_arch_x(s, zc, 3, 22 * side, 100, 8, with_lantern=True)
            timber_arch_x(s, zc, 3, 29 * side, 100, 8, with_lantern=False)
            # Ore-rich dead-end and small water pool
            s.fill(xc - 1, xc + 1, 100, 100, zc + 3, zc + 4, WATER)
            s.set(xc, 100 - 1, zc, DEEPSLATE_IRON)
            floor_texture(s, x0, x1, 100, zc - 3, zc + 3, 11)
            torches_and_props(s, xc, 101, zc - 3)


def build_center_lane(s: Schematic):
    """Elevated centre viaduct with ramps, drop-down stair bays and lower cross-passages."""
    # Lower chasm beneath the viaduct
    for z in range(-30, 36):
        for x in range(-10, 11):
            s.floor(x, x, 100, z, z, STONE_BRICKS)
            s.clear(x, x, 101, 116, z, z)
    floor_texture(s, -9, 9, 100, -30, 34, 21)
    # Elevated deck y=105 (feet y=106)
    s.fill(-5, 5, 105, 105, -20, 24, SPRUCE_PLANKS)
    for z in range(-20, 25):
        if z % 5 == 0:
            s.fill(-5, 5, 105, 105, z, z, STONE_BRICKS)
        s.clear(-5, 5, 106, 114, z, z)
        s.set(0, 106, z, RAIL_NS)
    # Parapets with two drop-down bays
    drop_z = set(range(-10, -5)) | set(range(12, 17))
    for z in range(-20, 25):
        if z not in drop_z:
            for x in (-5, 5):
                s.set(x, 106, z, SPRUCE_SLAB_B)
                if z % 4 == 0:
                    s.set(x, 107, z, SPRUCE_LOG_Y)
                s.set(x, 105, z, SPRUCE_PLANKS)  # reinforce deck edge
    # Hanging lights along the viaduct ceiling
    for z in range(-18, 24, 8):
        s.set(0, 114, z, CHAIN)
        s.set(0, 113, z, LANTERN)
        for x in (-7, 7):
            s.set(x, 114, z, SPRUCE_STAIRS_S if x < 0 else SPRUCE_STAIRS_E)
    # North ramp down into confluence: feet 106 at z=-20 -> 101 at z=-30
    for z in range(-30, -19):
        fy = 100 + max(0, min(5, round((z + 30) / 2)))
        s.fill(-4, 4, fy, fy, z, z, STONE_BRICKS)
        s.clear(-4, 4, fy + 1, min(114, fy + 7), z, z)
        if z in (-30, -28, -26, -24, -22, -20):
            s.set(-4, fy + 1, z, SPRUCE_SLAB_B)
            s.set(4, fy + 1, z, SPRUCE_SLAB_B)
    # South ramp down to front ground tunnel: feet 106 at z=24 -> 101 at z=34
    for z in range(24, 35):
        fy = 105 - max(0, min(5, round((z - 24) / 2)))
        s.fill(-4, 4, fy, fy, z, z, STONE_BRICKS)
        s.clear(-4, 4, fy + 1, min(114, fy + 7), z, z)
        if z in (24, 26, 28, 30, 32, 34):
            s.set(-4, fy + 1, z, SPRUCE_SLAB_B)
            s.set(4, fy + 1, z, SPRUCE_SLAB_B)
    # Lateral drop-down stairs from the viaduct to the lower level
    for side, z in ((-1, -8), (1, 14)):
        for step, x in enumerate(range(6, 11)):
            wx = side * x
            fy = 104 - step
            s.set(wx, fy, z, SPRUCE_PLANKS)
            s.clear(wx, wx, fy + 1, fy + 5, z, z)
    # Lower-level cross-passages linking side lanes and chasm
    for z in (-8, 14, 30):
        arch_x(s, z, 2, -12, -9, 100, 6)
        arch_x(s, z, 2, 9, 12, 100, 6)
    dripstone(s, [(-9, 9, 108, 116, -20, 24, 18, 33)])


def build_main_tunnels(s: Schematic):
    """Three barricaded main tunnel portals: front ground, west/east elevated."""
    # Front ground-level tunnel (z=34..60, floor y=100)
    arch_z(s, 0, 5, 34, 60, 100, 10, SMOOTH_STONE, rail=True)
    floor_texture(s, -5, 5, 100, 34, 60, 41)
    for z in range(36, 61, 6):
        timber_arch_z(s, 0, 5, z, 100, 10, with_lantern=(z % 12 == 0))
    # Timber barricade planks around the front portal (z=58..59)
    for z in (58, 59):
        for x in (-5, -4, -3, 3, 4, 5):
            s.set(x, 101, z, SPRUCE_PLANKS)
            if z == 59:
                s.set(x, 102, z, SPRUCE_SLAB_B)
    s.set(0, 105, 59, SPRUCE_LOG_X)
    s.set(-2, 104, 59, SPRUCE_SLAB_T)
    s.set(2, 104, 59, SPRUCE_SLAB_T)
    # West / east elevated main tunnels (floor y=103, z=42..58)
    for side in (-1, 1):
        xc = 27 * side
        arch_z(s, xc, 4, 42, 58, 103, 9, STONE_BRICKS, rail=True)
        floor_texture(s, xc - 4, xc + 4, 103, 42, 58, 53 if side > 0 else 59)
        for z in range(44, 59, 5):
            timber_arch_z(s, xc, 4, z, 103, 9, with_lantern=(z % 10 == 4))
        # Ramp down from elevated portal to side lane: floor 100..103 over z=36..42
        for z in range(36, 43):
            fy = 100 + min(3, round((z - 36) / 2))
            s.fill(xc - 4, xc + 4, fy, fy, z, z, STONE_BRICKS)
            s.clear(xc - 4, xc + 4, fy + 1, min(113, fy + 7), z, z)
        # Connector from ramp bottom to the side lane at z=32..38
        lane_x = 16 * side
        x0, x1 = min(xc, lane_x), max(xc, lane_x)
        for x in range(x0, x1 + 1):
            s.fill(x, x, 100, 100, 34, 36, SMOOTH_STONE)
            s.clear(x, x, 101, 107, 33, 36)
        for x in range(xc - 4, xc + 5):
            s.set(x, 101, 34, RAIL_EW)
        # Barricade at elevated portal
        for z in (57, 58):
            for dx in (-4, -3, -2, 2, 3, 4):
                s.set(xc + dx, 104, z, SPRUCE_PLANKS)
                if z == 58:
                    s.set(xc + dx, 105, z, SPRUCE_SLAB_T)
        s.set(xc, 108, 58, SPRUCE_LOG_X)
        dripstone(s, [(xc - 4, xc + 4, 108, 112, 44, 56, 8, xc)])


def decorate(s: Schematic):
    """Ore veins, dripstone, gravel pools and mining props across the whole mine."""
    ore_veins(s, [
        (-26, 26, 102, 122, -61, -35, 140, 101),
        (-31, -10, 101, 113, -22, 36, 110, 202),
        (10, 31, 101, 113, -22, 36, 110, 303),
        (-10, 10, 101, 116, -30, 34, 60, 404),
        (-6, 6, 101, 110, 34, 60, 60, 505),
        (-32, -22, 104, 111, 42, 58, 45, 606),
        (22, 32, 104, 111, 42, 58, 45, 707),
    ])
    dripstone(s, [
        (-24, 24, 114, 123, -60, -36, 30, 808),
        (-6, 6, 104, 109, 36, 58, 12, 909),
    ])
    # Small water pools in quiet corners
    for (x0, x1, z0, z1, y) in [(-24, -22, -40, -38, 100), (22, 24, -40, -38, 100),
                                 (-24, -22, 38, 40, 100), (22, 24, 38, 40, 100)]:
        s.fill(x0, x1, y, y, z0, z1, GRAVEL)
        s.fill(x0, x1, y + 1, y + 1, z0, z1, WATER)
    # Extra crates / barrels near base and lane mouths (kept clear of routes)
    for (x, z) in [(-20, -26), (20, -26), (-19, 30), (19, 30)]:
        torches_and_props(s, x, 101, z)


# ---- path waypoints (feet coordinates), mirrored by maps/mine/map.yml ----
PATHS = {
    "front": [
        (0, 101, 56), (0, 101, 48), (0, 101, 40), (0, 101, 34),
        (0, 102, 32), (0, 103, 30), (0, 104, 28), (0, 105, 26), (0, 106, 24),
        (0, 106, 12), (0, 106, 0), (0, 106, -12), (0, 106, -20),
        (0, 105, -22), (0, 104, -24), (0, 103, -26), (0, 102, -28),
        (0, 101, -30), (0, 101, -38), (0, 101, -46), (0, 101, -50),
    ],
    "west": [
        (-27, 104, 54), (-27, 104, 46), (-27, 104, 42), (-27, 103, 40),
        (-27, 102, 38), (-27, 101, 36), (-16, 101, 34), (-16, 101, 24),
        (-16, 101, 12), (-16, 101, 0), (-16, 101, -12), (-16, 101, -24),
        (-16, 101, -28), (-8, 101, -32), (0, 101, -38), (0, 101, -50),
    ],
    "east": [( -x, y, z) for (x, y, z) in PATHS["west"]] if False else None,
}
PATHS["east"] = [(abs(x), y, z) for (x, y, z) in PATHS["west"]]
for key, zc in (("sec-west-1", 5), ("sec-west-2", 25)):
    PATHS[key] = [
        (-27, 101, zc), (-24, 101, zc), (-20, 101, zc), (-16, 101, zc),
        (-16, 101, -12), (-16, 101, -24), (-16, 101, -28),
        (-8, 101, -32), (0, 101, -38), (0, 101, -50),
    ]
    PATHS[key.replace("west", "east")] = [(abs(x), y, z) for (x, y, z) in PATHS[key]]

PLAYER_SPAWNS = [
    (-6, 101, -43), (-3, 101, -43), (0, 101, -43), (3, 101, -43), (6, 101, -43),
    (-2, 101, -45), (2, 101, -45),
]
CORE = (0, 101, -50)
AMMO = (4, 101, -49)
SPAWN_GROUPS = {
    "main-front": (0, 101, 56),
    "main-west": (-27, 104, 54),
    "main-east": (27, 104, 54),
    "sec-west-1": (-27, 101, 5),
    "sec-west-2": (-27, 101, 25),
    "sec-east-1": (27, 101, 5),
    "sec-east-2": (27, 101, 25),
}


def validate(s: Schematic):
    """Check every spawn, objective and waypoint has a walkable surface and headroom."""
    errors = []

    def passable(mat: str) -> bool:
        return mat == AIR or mat.startswith("minecraft:rail[") or mat == ORANGE_CARPET

    def check(pt, label, headroom=3):
        x, y, z = pt
        mat_below = s.get(x, y - 1, z)
        if mat_below == AIR or mat_below == WATER or not mat_below.strip():
            errors.append(f"{label} {pt}: no solid floor below (found {mat_below})")
        for dy in range(0, headroom):
            mat = s.get(x, y + dy, z)
            if not passable(mat):
                errors.append(f"{label} {pt}: blocked at +{dy} by {mat}")

    check(CORE, "core", 3)
    check(AMMO, "ammo-box", 2)
    for i, pt in enumerate(PLAYER_SPAWNS):
        check(pt, f"player-spawn[{i}]", 3)
    for gid, pt in SPAWN_GROUPS.items():
        check(pt, f"spawn-group {gid}", 3)
    for pid, pts in PATHS.items():
        for i, pt in enumerate(pts):
            check(pt, f"path {pid}[{i}]", 3)
        for a, b in zip(pts, pts[1:]):
            if abs(a[1] - b[1]) > 1:
                errors.append(f"path {pid}: vertical jump {a} -> {b}")

    # Flood-fill walkable cells from the core (horizontal + up/down 1-block steps)
    def walkable(x, y, z):
        return (passable(s.get(x, y, z)) and passable(s.get(x, y + 1, z))
                and s.get(x, y - 1, z) not in (AIR, WATER)
                and not s.get(x, y - 1, z).startswith("minecraft:rail["))

    cx, cy, cz = CORE
    seen = {(cx, cy, cz)}
    q = deque([(cx, cy, cz)])
    while q:
        x, y, z = q.popleft()
        moves = [(x+1,y,z),(x-1,y,z),(x,y,z+1),(x,y,z-1),
                 (x,y+1,z),(x,y-1,z)]
        # 1-block stair steps: Minecraft entities step up while moving horizontally
        for dx, dz in ((1,0),(-1,0),(0,1),(0,-1)):
            moves.append((x+dx, y+1, z+dz))
            moves.append((x+dx, y-1, z+dz))
        for nx, ny, nz in moves:
            p = (nx, ny, nz)
            if p in seen:
                continue
            if MIN_X <= nx <= MAX_X and MIN_Y + 1 <= ny <= MAX_Y - 2 and MIN_Z <= nz <= MAX_Z:
                if walkable(nx, ny, nz):
                    seen.add(p)
                    q.append(p)
    for gid, pt in SPAWN_GROUPS.items():
        if pt not in seen:
            errors.append(f"spawn-group {gid} {pt} not reachable from core (walkable cells: {len(seen)})")
    if errors:
        raise AssertionError("Mine schematic validation failed:\n  " + "\n  ".join(errors[:40]))
    print(f"Validation OK: {len(seen)} connected walkable cells, "
          f"{sum(1 for v in s.data if v == 0)} air blocks, {len(s.names)} block states")


def write_nbt(path: str, s: Schematic):
    def tag(t, name, payload):
        nb = name.encode("utf-8")
        return bytes([t]) + struct.pack(">H", len(nb)) + nb + payload

    def compound(entries):
        return b"".join(entries) + b"\x00"

    def int_tag(name, val):
        return tag(3, name, struct.pack(">i", val))

    def short_tag(name, val):
        return tag(2, name, struct.pack(">h", val))

    def str_tag(name, val):
        b = val.encode("utf-8")
        return tag(8, name, struct.pack(">H", len(b)) + b)

    def int_array(name, vals):
        return tag(11, name, struct.pack(">i", len(vals)) + struct.pack(">" + "i" * len(vals), *vals))

    def byte_array(name, data):
        return tag(7, name, struct.pack(">i", len(data)) + data)

    palette = compound([int_tag(name, idx) for name, idx in s.palette.items()])
    blocks = compound([tag(10, "Palette", palette), byte_array("Data", bytes(s.data))])
    origin = int_array("Origin", [0, 0, 0])
    we = compound([str_tag("Version", "2.16.3"),
                   str_tag("EditingPlatform", "intellectualsites:bukkit"),
                   origin])
    # Version 3 Sponge schematic uses a root compound containing "Schematic"
    schematic = compound([
        int_tag("Version", 3),
        int_tag("DataVersion", DATA_VERSION),
        tag(10, "Metadata", compound([tag(10, "WorldEdit", we)])),
        short_tag("Width", W),
        short_tag("Height", H),
        short_tag("Length", L),
        int_array("Offset", [0, 0, 0]),
        tag(10, "Blocks", blocks),
    ])
    root = b"\x0a\x00\x00" + compound([tag(10, "Schematic", schematic)])
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as raw, gzip.GzipFile(filename="", mode="wb", fileobj=raw,
                                               compresslevel=9, mtime=0) as f:
        f.write(root)
    print(f"Wrote {path} ({os.path.getsize(path)} bytes gzipped)")


def main():
    s = Schematic()
    strata(s)
    build_hall(s)
    build_shop(s)
    build_confluence(s)
    build_side_lanes(s)
    build_secret_shop(s)
    build_secondary_tunnels(s)
    build_center_lane(s)
    build_main_tunnels(s)
    decorate(s)
    validate(s)
    out = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                       "structures", "mine.schem.gz")
    write_nbt(os.path.abspath(out), s)


if __name__ == "__main__":
    main()
