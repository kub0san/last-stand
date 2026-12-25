#!/usr/bin/env python3
"""Generates Last Stand weapon textures + item models. Run from the repo root: python3 tools/gen_weapon_assets.py"""
import json, os, random, sys
from PIL import Image, ImageDraw
ROOT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else ".", "resourcepack/assets/laststand")
TEX, MOD, ITM = (os.path.join(ROOT, p) for p in ("textures/item", "models/item", "items"))
for d in (TEX, MOD, ITM): os.makedirs(d, exist_ok=True)

# ---- atlas: 4x4 tiles of 8px (each tile = 4x4 UV units) ----
MATS = ["gunmetal", "steel", "dark", "olive", "orange", "brass", "red", "grip",
        "muzzle", "hazard", "glass", "flame"]
BASE = {"gunmetal": (74, 80, 92), "steel": (138, 146, 158), "dark": (38, 41, 48), "olive": (86, 98, 58),
        "orange": (240, 130, 40), "brass": (200, 158, 70), "red": (172, 46, 38), "grip": (60, 46, 36),
        "muzzle": (30, 30, 34), "hazard": (232, 180, 40), "glass": (90, 190, 200), "flame": (255, 170, 50)}
def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c) + (255,)
def atlas():
    rng = random.Random(17)
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    for i, m in enumerate(MATS):
        ox, oy = (i % 4) * 8, (i // 4) * 8
        for y in range(8):
            for x in range(8):
                f = 1.0 + rng.uniform(-.06, .06)
                if x == 0 or y == 0: f *= 1.22          # top/left highlight
                elif x == 7 or y == 7: f *= 0.70        # bottom/right shadow
                if m == "grip" and (x + y) % 3 == 0: f *= 0.75
                if m == "hazard" and ((x + y) // 2) % 2: f *= 0.22
                if m == "muzzle" and 2 <= x <= 5 and 2 <= y <= 5: f *= 0.35
                if m == "glass" and x == y: f *= 1.5
                if m in ("gunmetal", "steel", "olive", "red") and (x, y) in ((1, 1), (6, 6)): f *= 1.35  # rivets
                img.putpixel((ox + x, oy + y), shade(BASE[m], f))
    img.save(f"{TEX}/weapon_atlas.png")
def lamp(name, core, edge):
    img = Image.new("RGBA", (8, 8), edge + (255,))
    d = ImageDraw.Draw(img); d.rectangle([1, 1, 6, 6], fill=core + (255,)); d.point((2, 2), fill=(255, 250, 225, 255))
    img.save(f"{TEX}/{name}.png")

def box(frm, to, mat, lamp_key=None):
    size = [to[i] - frm[i] for i in range(3)]
    dims = {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2), "down": (0, 2)}
    faces = {}
    for face, (a, b) in dims.items():
        if lamp_key:
            faces[face] = {"uv": [0, 0, 16, 16], "texture": "#" + lamp_key}
        else:
            i = MATS.index(mat); u, v = (i % 4) * 4, (i // 4) * 4
            faces[face] = {"uv": [u, v, u + min(4, max(1, size[a])), v + min(4, max(1, size[b]))], "texture": "#a"}
    return {"from": frm, "to": to, "faces": faces}

def disp(gui_scale, gui_shift, hand_scale=0.85, fp=(1.5, 3.0, 0.0)):
    def t(r, tr, s): return {"rotation": r, "translation": tr, "scale": [s, s, s]}
    return {"gui": t([25, -55, 0], gui_shift, gui_scale),
            "fixed": t([0, -90, 0], [0, 0, 0], gui_scale),
            "ground": t([0, 0, 0], [0, 3, 0], 0.5),
            "thirdperson_righthand": t([0, 0, 0], [0, 2.5, 1], hand_scale),
            "thirdperson_lefthand": t([0, 0, 0], [0, 2.5, 1], hand_scale),
            "firstperson_righthand": t([0, 4, 0], list(fp), hand_scale),
            "firstperson_lefthand": t([0, 4, 0], list(fp), hand_scale)}

def dump(path, obj):
    with open(path, "w", newline="\n") as f: json.dump(obj, f, indent=1); f.write("\n")

# ---- weapons point north (-Z) ----
def launcher():
    e = [box([6, 7, -3], [10, 11, 7], "gunmetal"),      # barrel
         box([5.5, 6.5, -5], [10.5, 11.5, -3], "steel"),   # muzzle collar
         box([6.5, 7.5, -5.2], [9.5, 10.5, -5], "muzzle"),
         box([5.5, 6.5, 0], [10.5, 11.5, 1], "orange"),    # accent bands
         box([5.5, 6.5, 4], [10.5, 11.5, 5], "brass"),
         box([4.5, 5, 7], [11.5, 12, 13], "olive"),        # revolving drum
         box([5.5, 12, 8], [10.5, 12.5, 12], "dark"),
         box([5.5, 4.5, 8], [10.5, 5, 12], "dark"),
         box([6, 6, 13], [10, 11, 17], "gunmetal"),        # receiver
         box([6.5, 7, 17], [9.5, 10, 22], "olive"),        # stock
         box([6, 4, 21], [10, 11, 23], "grip"),
         box([7, 0, 14], [9, 6, 16.5], "grip"),            # pistol grip
         box([7, 3, 2], [9, 7, 4], "grip"),                # foregrip
         box([7.5, 11, 2], [8.5, 13, 3], "steel"),         # sights
         box([7.5, 11, 14], [8.5, 13.5, 15], "steel")]
    for n in range(4):                                     # ammo lamps on both drum sides
        z = 7.5 + n * 1.35
        e.append(box([4.2, 9, z], [4.5, 10.5, z + 1], None, f"l{n+1}"))
        e.append(box([11.5, 9, z], [11.8, 10.5, z + 1], None, f"l{n+1}"))
    return e
def flamer():
    e = [box([7, 8, -5], [9, 10, 8], "steel"),             # lance
         box([6.5, 7.5, -7], [9.5, 10.5, -5], "dark"),     # nozzle
         box([7.25, 8.25, -7.2], [8.75, 9.75, -7], "flame"),
         box([7.5, 6, -6], [8.5, 7.5, -5], "brass"),       # pilot light
         box([7.6, 7.5, -6.2], [8.4, 8, -5.8], "flame"),
         box([6.5, 7.5, -1], [9.5, 10.5, 0], "brass"),
         box([6.5, 7.5, 2], [9.5, 10.5, 3], "hazard"),
         box([5.5, 7, 8], [10.5, 11.5, 17], "gunmetal"),   # body
         box([6.5, 11.5, 10], [9.5, 12.5, 15], "dark"),
         box([5, 2, 6], [11, 7, 15], "red"),               # fuel tank
         box([5.5, 2.5, 5], [10.5, 6.5, 6], "brass"),
         box([5.5, 2.5, 15], [10.5, 6.5, 16], "brass"),
         box([6.8, 3.5, 4], [9.2, 5.5, 5], "steel"),
         box([6, 4, 3.5], [7, 8, 4.5], "dark"),            # hose
         box([7, 1, 17], [9, 7, 19.5], "grip"),            # grip
         box([6.5, 7.5, 17], [9.5, 10.5, 21], "grip")]
    for n in range(4):                                     # fuel gauge on both tank sides
        z = 7 + n * 1.9
        e.append(box([4.7, 3.5, z], [5, 5.5, z + 1.4], None, f"l{n+1}"))
        e.append(box([11, 3.5, z], [11.3, 5.5, z + 1.4], None, f"l{n+1}"))
    return e
def m9():
    e = [box([7.4, 9.2, -4.5], [8.6, 10.6, 3], "gunmetal"),      # slide
         box([7.6, 8.4, -5.5], [8.4, 9.6, -4.5], "muzzle"),      # barrel tip
         box([7.3, 8.2, -1], [8.7, 9.2, 3.5], "dark"),            # frame
         box([7.3, 3.0, 2.2], [8.7, 8.2, 4.8], "grip"),           # grip
         box([7.6, 7.2, -0.2], [8.4, 8.2, 2.2], "dark"),          # trigger guard
         box([7.7, 10.6, -4.2], [8.3, 11.1, -3.6], "steel"),      # front sight
         box([7.6, 10.6, 2.2], [8.4, 11.2, 2.8], "steel")]        # rear sight
    for n in range(4):
        z = 0.2 + n * 0.7
        e.append(box([7.15, 9.5, z], [7.4, 10.3, z + 0.45], None, f"l{n+1}"))
        e.append(box([8.6, 9.5, z], [8.85, 10.3, z + 0.45], None, f"l{n+1}"))
    return e
def m1911():
    e = [box([7.2, 9.2, -4.5], [8.8, 10.9, 3.5], "steel"),       # slide
         box([7.5, 8.2, -5.8], [8.5, 9.6, -4.5], "gunmetal"),    # barrel tip
         box([7.3, 8.1, -1], [8.7, 9.2, 4], "dark"),              # frame
         box([7.2, 2.6, 2.6], [8.8, 8.1, 5.4], "grip"),           # grip
         box([7.3, 3.2, 2.9], [8.7, 4.2, 5.1], "brass"),          # grip band
         box([7.5, 7.0, -0.3], [8.5, 8.1, 2.6], "dark"),          # trigger guard
         box([7.7, 10.9, -4.2], [8.3, 11.5, -3.6], "steel"),      # front sight
         box([7.5, 10.9, 2.6], [8.5, 11.6, 3.2], "steel")]        # rear sight
    for n in range(4):
        z = 0.2 + n * 0.75
        e.append(box([6.95, 9.5, z], [7.2, 10.4, z + 0.5], None, f"l{n+1}"))
        e.append(box([8.8, 9.5, z], [9.05, 10.4, z + 0.5], None, f"l{n+1}"))
    return e
def skorpion():
    e = [box([7.5, 8.8, -8], [8.5, 9.8, -2.5], "gunmetal"),      # barrel
         box([7.3, 8.6, -8.4], [8.7, 10.0, -8], "muzzle"),
         box([6.8, 9.2, -2.5], [9.2, 11.2, 6.5], "dark"),         # receiver
         box([7.0, 7.4, -2.0], [9.0, 9.2, 4.5], "gunmetal"),      # lower
         box([7.3, 2.4, 0.2], [8.7, 7.4, 2.2], "steel"),          # magazine
         box([7.2, 5.4, 2.2], [8.8, 6.0, 4.4], "dark"),
         box([7.1, 3.0, 4.2], [8.9, 7.4, 7.0], "grip"),           # grip
         box([7.4, 9.6, 6.5], [8.6, 10.6, 11.5], "dark"),         # folded wire stock
         box([7.0, 8.6, 11.0], [9.0, 11.4, 12.0], "grip"),
         box([7.7, 11.2, -2.2], [8.3, 11.8, -1.6], "steel"),      # front sight
         box([7.4, 11.2, 5.0], [8.6, 11.8, 5.8], "steel")]        # rear sight
    for n in range(4):
        z = 0.6 + n * 1.1
        e.append(box([6.55, 9.8, z], [6.8, 10.6, z + 0.6], None, f"l{n+1}"))
        e.append(box([9.2, 9.8, z], [9.45, 10.6, z + 0.6], None, f"l{n+1}"))
    return e
def m203():
    e = [box([6.8, 8.4, -5], [9.2, 10.6, 5], "dark"),          # single-shot tube
         box([6.2, 7.8, -6], [9.8, 11.2, -5], "steel"),        # muzzle ring
         box([7, 8.6, -6.2], [9, 10.4, -6], "muzzle"),
         box([6.2, 8.0, -2], [9.8, 11.0, 0], "olive"),         # handguard
         box([6.4, 8.2, -1.8], [9.6, 10.8, -1.2], "hazard"),   # warning band
         box([6.5, 8.2, 3.5], [9.5, 10.8, 5], "gunmetal"),     # breech
         box([5.8, 7.6, 5], [10.2, 11.4, 6.5], "brass"),       # breech ring
         box([6.8, 4.6, 6.5], [9.2, 10.8, 9.5], "gunmetal"),   # receiver
         box([7.2, 3.0, 8.0], [8.8, 8.0, 11.0], "grip"),       # pistol grip
         box([6.5, 11.0, -4.5], [9.5, 11.8, -3.5], "steel"),   # leaf sight
         box([7.8, 11.8, -4.3], [8.2, 13.0, -3.7], "steel"),
         box([6.4, 6.4, 6.8], [9.6, 7.2, 8.0], "dark")]        # trigger guard
    for n in range(4):                                         # loaded-round lamps
        z = 7.0 + n * 0.65
        e.append(box([5.9, 8.6, z], [6.2, 10.0, z + 0.45], None, f"l{n+1}"))
    return e
def shell():
    return [box([6, 6, 5], [10, 10, 10], "olive"), box([6.5, 6.5, 3], [9.5, 9.5, 5], "steel"),
            box([7, 7, 2], [9, 9, 3], "orange"), box([5.8, 5.8, 8], [10.2, 10.2, 9], "brass"),
            box([6.5, 6.5, 10], [9.5, 9.5, 11], "dark")]

def item_json(base, stages):
    model = {"type": "minecraft:model", "model": f"laststand:item/{base}"}
    if stages:
        model = {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                 "entries": [{"threshold": s, "model": {"type": "minecraft:model", "model": f"laststand:item/{base}_{s}"}}
                             for s in range(5)],
                 "fallback": model}
    # without this the hand dips every time the fuel/ammo lore changes
    dump(f"{ITM}/{base}.json", {"hand_animation_on_swap": False, "model": model})

def weapon(base, elements, lit, display):
    textures = {"a": "laststand:item/weapon_atlas", "particle": "laststand:item/weapon_atlas"}
    textures.update({f"l{n}": f"laststand:item/{lit}" for n in range(1, 5)})
    dump(f"{MOD}/{base}.json", {"gui_light": "front", "texture_size": [32, 32], "textures": textures,
                                "elements": elements, "display": display})
    for s in range(5):
        dump(f"{MOD}/{base}_{s}.json", {"parent": f"laststand:item/{base}", "textures":
             {f"l{n}": f"laststand:item/{lit if n <= s else 'lamp_off'}" for n in range(1, 5)}})
    item_json(base, True)
def simple(base, elements, display):
    dump(f"{MOD}/{base}.json", {"texture_size": [32, 32], "textures": {"a": "laststand:item/weapon_atlas",
         "particle": "laststand:item/weapon_atlas"}, "elements": elements, "display": display})
    item_json(base, False)

atlas()
lamp("lamp_orange", (255, 160, 45), (120, 60, 15))
lamp("lamp_green", (90, 230, 130), (25, 100, 55))
lamp("lamp_off", (45, 46, 52), (22, 23, 27))
weapon("grenade_launcher", launcher(), "lamp_orange", disp(0.55, [0.5, 0.5, 0]))
weapon("m203", m203(), "lamp_orange", disp(0.62, [0.5, 0.8, 0]))
weapon("flamethrower", flamer(), "lamp_green", disp(0.55, [0.5, 1, 0]))
weapon("m9", m9(), "lamp_green", disp(0.85, [1.5, 2.5, 0]))
weapon("m1911", m1911(), "lamp_orange", disp(0.85, [1.5, 2.5, 0]))
weapon("skorpion", skorpion(), "lamp_green", disp(0.8, [1.5, 2.0, 0]))
simple("grenade_shell", shell(), disp(1.2, [0, 0, 0]))
print("ok")

# ---- BetterModel effect models (.bbmodel). Forward is -Z, origin is the tracker location, 16 units = 1 block ----
import base64, io, math, uuid as uuidlib
BB = os.path.join(sys.argv[1] if len(sys.argv) > 1 else ".", "src/main/resources/models/laststand")
os.makedirs(BB, exist_ok=True)

def uid(name): return str(uuidlib.uuid5(uuidlib.NAMESPACE_URL, "laststand/" + name))  # stable across runs

def fx_texture():
    """16x16: left half = ragged flame puff (cut-out), top right = hot solid, bottom right = smoke-orange solid."""
    rng = random.Random(5)
    img = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) + rng.uniform(-1.6, 1.6)
            if d < 3: img.putpixel((x, y), (255, 240, 170, 255))
            elif d < 5.5: img.putpixel((x, y), (255, 160, 40, 255))
            elif d < 7.5 and (x + y) % 2 == 0: img.putpixel((x, y), (210, 70, 25, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([16, 0, 31, 7], fill=(255, 205, 90, 255))
    d.rectangle([16, 8, 31, 15], fill=(215, 95, 35, 255))
    buf = io.BytesIO(); img.save(buf, "PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()

PUFF, HOT, EMBER = [0, 0, 16, 16], [17, 1, 30, 6], [17, 9, 30, 14]

def cube(name, frm, to, uv):
    origin = [(a + b) / 2 for a, b in zip(frm, to)]
    size = [b - a for a, b in zip(frm, to)]
    sides = {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2), "down": (0, 2)}
    faces = {f: {"uv": uv, "texture": 0} for f, (a, b) in sides.items() if size[a] > 0 and size[b] > 0}
    return {"name": name, "uuid": uid(name), "type": "cube", "from": frm, "to": to, "origin": origin,
            "rotation": [0, 0, 0], "light_emission": 15, "faces": faces}

def puff(prefix, z, r):
    """Three crossed planes, so it reads from the side and from behind."""
    return [cube(prefix + "x", [-r, 0, z - r], [r, 0, z + r], PUFF),
            cube(prefix + "y", [0, -r, z - r], [0, r, z + r], PUFF),
            cube(prefix + "z", [-r, -r, z], [r, r, z], PUFF)]

def keys(channel, points, salt=""):
    return [{"channel": channel, "time": t, "interpolation": "linear", "uuid": uid(f"k{salt}{channel}{t}{x}{y}{z}"),
             "data_points": [{"x": str(x), "y": str(y), "z": str(z)}]} for t, (x, y, z) in points]

def bbmodel(name, bones, anim, loop, length, texture=None):
    """bones: list of (bone_name, origin, cubes, keyframes)"""
    elements, outliner, animators = [], [], {}
    for bone, origin, cubes, frames in bones:
        for c in cubes: c["uuid"] = uid(name + c["name"])
        elements += cubes
        bid = uid(name + "bone" + bone)
        outliner.append({"name": bone, "uuid": bid, "origin": origin, "rotation": [0, 0, 0],
                         "children": [c["uuid"] for c in cubes]})
        animators[bid] = {"name": bone, "type": "bone", "keyframes": frames}
    dump(f"{BB}/{name}.bbmodel", {
        "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
        "name": "laststand_" + name, "resolution": {"width": 32, "height": 16},
        "elements": elements, "outliner": outliner,
        "textures": [{"name": "fx.png", "width": 32, "height": 16, "uv_width": 32, "uv_height": 16,
                      "source": texture or fx_texture()}],
        "animations": [{"name": anim, "uuid": uid(name + anim), "loop": loop, "length": length,
                        "override": False, "animators": animators}]})

def flame_jet():
    bones = []
    for i, (z, r) in enumerate([(-14, 3), (-30, 5), (-50, 8), (-73, 11), (-98, 14)]):
        sizes = [0.8, 1.2, 0.9, 1.1]; sizes = sizes[i % 4:] + sizes[:i % 4]   # phase offset per tongue
        frames = keys("scale", [(n * 0.1, (s, s, s)) for n, s in enumerate(sizes + sizes[:1])])
        frames += keys("rotation", [(0, (0, 0, 0)), (0.2, (0, 0, 120 if i % 2 else -120)), (0.4, (0, 0, 0))])
        bones.append((f"tongue{i}", [0, 0, z], puff(f"t{i}", z, r), frames))
    bbmodel("flame_jet", bones, "burn", "loop", 0.4)

def muzzle_flash():
    frames = keys("scale", [(0, (.3, .3, .3)), (.05, (1.3, 1.3, 1.3)), (.15, (.01, .01, .01))])
    bbmodel("muzzle_flash", [("flash", [0, 0, -4], puff("f", -4, 7), frames)], "flash", "once", 0.15)

def puffs(prefix, center, r, uv=PUFF):
    """Three crossed planes centred on a point."""
    cx, cy, cz = center
    return [cube(prefix + "x", [cx - r, cy, cz - r], [cx + r, cy, cz + r], uv),
            cube(prefix + "y", [cx, cy - r, cz - r], [cx, cy + r, cz + r], uv),
            cube(prefix + "z", [cx - r, cy - r, cz], [cx + r, cy + r, cz], uv)]

def explosion_blast():
    """Shared launcher blast: shockwave ring, hot flash, fireball, fire columns and embers."""
    ring = []
    for i in range(20):
        a = math.tau * i / 20
        x, z = round(16 * math.cos(a), 2), round(16 * math.sin(a), 2)
        ring.append(cube(f"r{i}", [x - 2.2, 0, z - 2.2], [x + 2.2, 3.2, z + 2.2], HOT if i % 2 else EMBER))
    ring_keys = keys("scale", [(0, (.15, 1, .15)), (.12, (2.3, 1, 2.3)), (.3, (3.45, .6, 3.45)),
                               (.5, (4.15, .15, 4.15)), (.68, (.01, .01, .01))], "ring")
    flash_keys = keys("scale", [(0, (.3, .3, .3)), (.06, (2.8, 2.8, 2.8)), (.2, (1.2, 1.2, 1.2)),
                                (.36, (.01, .01, .01))], "flash")
    fireball_keys = keys("scale", [(0, (.25, .25, .25)), (.1, (2, 2, 2)), (.24, (2.7, 2.5, 2.7)),
                                   (.42, (2.2, 1.8, 2.2)), (.68, (.01, .01, .01))], "fire")
    bones = [("ring", [0, 1.5, 0], ring, ring_keys),
             ("flash", [0, 9, 0], puffs("h", (0, 9, 0), 4, HOT), flash_keys),
             ("fireball", [0, 9, 0], puffs("f", (0, 9, 0), 9), fireball_keys)]
    for i in range(6):
        a = math.tau * i / 6
        x, z = round(13 * math.cos(a), 2), round(13 * math.sin(a), 2)
        col = [cube(f"col{i}", [x - 2.5, 0, z - 2.5], [x + 2.5, 24, z + 2.5], EMBER),
               cube(f"colh{i}", [x - 1.2, 0, z - 1.2], [x + 1.2, 20, z + 1.2], HOT)]
        frames = keys("scale", [(0, (.2, .1, .2)), (.12 + i * .01, (1, 1.15, 1)),
                                (.32, (.7, 1.5, .7)), (.55, (.1, .01, .1))], f"col{i}")
        bones.append((f"column{i}", [x, 0, z], col, frames))
    for i in range(12):
        a = math.tau * i / 12 + .3
        rr = 24 + (i % 4) * 4
        x, z = round(rr * math.cos(a), 2), round(rr * math.sin(a), 2)
        y = 8 + (i % 5) * 5
        size = 1.4 + (i % 3) * .5
        ember = [cube(f"e{i}", [x - size, y - size, z - size], [x + size, y + size, z + size],
                      HOT if i % 2 else EMBER)]
        frames = keys("scale", [(0, (.01, .01, .01)), (.1, (.9, .9, .9)), (.3, (1.25, 1.25, 1.25)),
                                (.62, (.01, .01, .01))], f"e{i}")
        bones.append((f"ember{i}", [x, y, z], ember, frames))
    bbmodel("explosion_blast", bones, "burst", "once", 0.7)

def tracer_texture(core, mid, edge):
    """32x16: left = hot core fading along the beam, right = softer glow for the halo planes."""
    img = Image.new("RGBA", (32, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            t = x / 15
            a, b, k = ((core, mid, t * 2) if t < 0.5 else (mid, edge, t * 2 - 1))
            img.putpixel((x, y), tuple(int(a[i] + (b[i] - a[i]) * k) for i in range(3)) + (255,))
        for x in range(16, 32):
            t = (x - 16) / 15
            c = tuple(int(mid[i] + (edge[i] - mid[i]) * t) for i in range(3))
            img.putpixel((x, y), c + (255,))
    buf = io.BytesIO(); img.save(buf, "PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()

CORE_UV, HALO_UV = [0, 0, 16, 16], [16, 0, 32, 16]

def tracer(name, core, mid, edge):
    """32 blocks long at scale 1 (512 units, forward -Z). Scale by range/32."""
    cubes = [cube(name + "_core", [-1.3, -1.3, -512], [1.3, 1.3, 0], CORE_UV),
             cube(name + "_halo", [-3.2, -3.2, -512], [3.2, 3.2, 0], HALO_UV)]
    frames = keys("scale", [(0, (.25, .25, 1)), (.05, (1.15, 1.15, 1)), (.16, (.01, .01, 1))])
    bbmodel(name, [("beam", [0, 0, 0], cubes, frames)], "blaze", "once", 0.16, tracer_texture(core, mid, edge))

def impact_spark():
    frames = keys("scale", [(0, (.3, .3, .3)), (.06, (1.5, 1.5, 1.5)), (.2, (.01, .01, .01))])
    bbmodel("impact_spark", [("spark", [0, 0, 0], puff("i", 0, 2), frames)], "burst", "once", 0.2)

tracer("tracer_m9", (255, 242, 176), (255, 180, 70), (210, 100, 30))
tracer("tracer_m1911", (255, 246, 222), (255, 122, 60), (176, 42, 28))
tracer("tracer_skorpion", (240, 255, 208), (164, 240, 106), (62, 156, 78))
impact_spark()

flame_jet(); muzzle_flash(); explosion_blast()
print("bbmodels ok")
