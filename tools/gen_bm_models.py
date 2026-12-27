#!/usr/bin/env python3
"""Generates Last Stand zombie models and muzzle/impact/flame/explosion effects (stdlib only).
Run from the repo root: python tools/gen_bm_models.py [repo_root]"""
import base64, json, math, os, random, struct, sys, uuid, zlib

OUT = os.path.join(sys.argv[1] if len(sys.argv) > 1 else ".", "src/main/resources/models/laststand")
# Flip these if a pose plays mirrored in game (check walker attack and death).
ARM_FWD = 1      # sign of X rotation that swings a hanging arm toward -Z (forward)
FALL = 1         # sign of X rotation that topples the body backwards
SIDES = ("north", "south", "east", "west", "up", "down")

def uid(s): return str(uuid.uuid5(uuid.NAMESPACE_URL, "laststand/" + s))

def png(w, h, px):
    raw = b"".join(b"\0" + b"".join(bytes(px[y][x]) for x in range(w)) for y in range(h))
    def chunk(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    return "data:image/png;base64," + base64.b64encode(data).decode()

def cube(model, name, frm, to, uv, faces=None, rot=(0, 0, 0), glow=0):
    fs = {s: {"uv": list((faces or {}).get(s, uv)), "texture": 0} for s in SIDES}
    return {"name": name, "uuid": uid(model + "/c/" + name), "type": "cube", "from": list(frm), "to": list(to),
            "origin": [(a + b) / 2 for a, b in zip(frm, to)], "rotation": list(rot), "light_emission": glow,
            "faces": fs}

class Bone:
    def __init__(self, name, origin, cubes=(), kids=()):
        self.name, self.origin, self.cubes, self.kids = name, list(origin), list(cubes), list(kids)

def write(model, roots, anims, texture, size, extra=()):
    elements = list(extra)
    def node(b):
        elements.extend(b.cubes)
        return {"name": b.name, "uuid": uid(model + "/b/" + b.name), "origin": b.origin, "rotation": [0, 0, 0],
                "children": [c["uuid"] for c in b.cubes] + [node(k) for k in b.kids]}
    outliner = [node(r) for r in roots]
    if extra: outliner[0]["children"] += [e["uuid"] for e in extra]
    out_anims = []
    for name, (loop, length, tracks) in anims.items():
        animators = {}
        for bone, channels in tracks.items():
            frames = []
            for channel, points in channels.items():
                for t, v in points:
                    frames.append({"channel": channel, "time": t, "interpolation": "linear",
                                   "uuid": uid(f"{model}/{name}/{bone}/{channel}/{t}"),
                                   "data_points": [dict(zip("xyz", map(str, v)))]})
            # The animator key MUST be the bone's outliner uuid.
            animators[uid(model + "/b/" + bone)] = {"name": bone, "type": "bone", "keyframes": frames}
        out_anims.append({"name": name, "uuid": uid(f"{model}/a/{name}"), "loop": loop, "length": length,
                          "override": False, "animators": animators})
    doc = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
           "name": "laststand_" + model, "resolution": {"width": size, "height": size},
           "elements": elements, "outliner": outliner,
           "textures": [{"name": model + ".png", "width": size, "height": size,
                         "uv_width": size, "uv_height": size, "source": texture}],
           "animations": out_anims}
    with open(os.path.join(OUT, model + ".bbmodel"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(doc, f, separators=(",", ":")); f.write("\n")

# ---------------- zombies ----------------
# name: (skin, shirt, pants, accent, eyes)
LOOKS = {
    "walker":   ((106,142,84), (58,104,116), (58,56,104), (120,40,36), (20,20,20)),
    "climber":  ((124,120,96), (70,54,44), (40,40,44), (190,176,140), (255,200,40)),
    "runner":   ((150,158,104), (160,48,40), (44,44,52), (230,230,220), (255,60,40)),
    "bomber":   ((98,134,80), (78,84,50), (60,52,40), (196,40,32), (255,140,20)),
    "boss":     ((82,108,70), (64,40,40), (36,32,34), (150,150,160), (255,30,20)),
    "crawler":  ((132,122,104), (90,70,62), (56,48,48), (150,36,32), (255,230,120)),
    "armored":  ((100,128,86), (74,78,88), (52,56,64), (176,182,192), (40,40,40)),
    "spitter":  ((112,150,70), (70,88,46), (46,52,34), (170,230,50), (230,255,80)),
    "boomer":   ((140,150,90), (110,76,56), (60,50,40), (210,120,50), (40,30,20)),
    "toxic":    ((96,170,90), (40,80,56), (32,50,44), (90,255,120), (200,255,200)),
    "longarm":  ((150,140,130), (60,60,80), (40,40,54), (220,210,190), (20,20,20)),
    "riot":     ((104,132,90), (34,44,66), (28,32,44), (140,200,230), (20,20,20)),
    "flamer":   ((120,100,76), (86,50,34), (44,34,30), (255,130,30), (255,220,80)),
    "electric": ((110,136,150), (40,52,92), (30,36,60), (90,230,255), (220,255,255)),
    "guardian": ((150,150,110), (120,96,40), (70,58,30), (255,214,80), (255,255,200)),
}
# 32x32 atlas of 8px tiles
TILE = {"skin": (0,0), "shirt": (8,0), "pants": (16,0), "accent": (24,0), "dark": (0,8), "face": (8,8)}
def uv(k): x, y = TILE[k]; return (x, y, x + 8, y + 8)

def zombie_texture(name):
    skin, shirt, pants, accent, eyes = LOOKS[name]
    rng = random.Random(name)
    px = [[(0, 0, 0, 0)] * 32 for _ in range(32)]
    def fill(key, c, noise=0.10):
        ox, oy = TILE[key]
        for y in range(8):
            for x in range(8):
                f = 1 + rng.uniform(-noise, noise) - (0.18 if y == 7 or x == 7 else 0)
                px[oy + y][ox + x] = tuple(max(0, min(255, int(v * f))) for v in c) + (255,)
    for k, c in (("skin", skin), ("shirt", shirt), ("pants", pants), ("accent", accent), ("dark", (24,22,22))):
        fill(k, c)
    fill("face", skin)
    for x in (1, 2, 5, 6): px[8 + 3][8 + x] = eyes + (255,)
    for x in range(2, 6): px[8 + 6][8 + x] = (40, 20, 20, 255)
    return png(32, 32, px)

def rot(*pts): return {"rotation": [(t, v) for t, v in pts]}
def arms(*pts):  # (time, degrees forward)
    k = rot(*[(t, (ARM_FWD * a, 0, 0)) for t, a in pts]); return {"arm_r": k, "arm_l": k}

def zombie(name):
    m = "zombie_" + name
    def c(n, f, t, k, **kw): return cube(m, n, f, t, uv(k), **kw)
    face = {"north": uv("face")}
    body = [c("torso", (-4,12,-2), (4,24,2), "shirt"), c("wound", (0,17,-2.2), (3,20,-2), "accent")]
    head = [c("skull", (-4,24,-4), (4,32,4), "skin", faces=face), c("jaw", (-3,23,-4.2), (3,25,-1), "dark")]
    low = 6 if name == "longarm" else 12
    def arm(side, x0, x1):
        return [c(f"sleeve_{side}", (x0,19,-2), (x1,24,2), "shirt"), c(f"fore_{side}", (x0,low,-2), (x1,19,2), "skin")]
    arm_r, arm_l = arm("r", -8, -4), arm("l", 4, 8)
    leg_r = [c("leg_r", (-4,0,-2), (0,12,2), "pants"), c("foot_r", (-4,0,-3), (0,2,-2), "dark")]
    leg_l = [c("leg_l", (0,0,-2), (4,12,2), "pants"), c("foot_l", (0,0,-3), (4,2,-2), "dark")]
    if name == "climber":
        for s, x in (("r", -7.5), ("l", 4.5)):
            (arm_r if s == "r" else arm_l).extend(
                c(f"claw_{s}{i}", (x+i,9,-2), (x+i+.6,12,-1), "accent") for i in range(3))
    elif name == "runner":
        head.append(c("band", (-4.3,29,-4.3), (4.3,30.5,4.3), "accent"))
    elif name == "bomber":
        body += [c(f"stick{i}", (-3.5+i*2.6,13,-4), (-1.7+i*2.6,21,-2), "accent") for i in range(3)]
        body += [c("strap", (-4.4,16,-4.4), (4.4,17.5,2.4), "dark"), c("fuse", (-.4,21,-3.4), (.4,24,-2.6), "face", glow=15)]
    elif name == "boss":
        body += [c("chest", (-6,17,-3.5), (6,25,3.5), "shirt"), c("spine", (-1,14,3.5), (1,26,5), "accent")]
        arm_r += [c("pauldron_r", (-11,21,-3.5), (-4,26,3.5), "accent"), c("fist_r", (-10,7,-3), (-4,13,3), "skin")]
        arm_l += [c("pauldron_l", (4,21,-3.5), (11,26,3.5), "accent"), c("fist_l", (4,7,-3), (10,13,3), "skin")]
        head += [c("horn_r", (-5,30,-1), (-3.5,36,.5), "accent", rot=(0,0,20)), c("horn_l", (3.5,30,-1), (5,36,.5), "accent", rot=(0,0,-20))]
    elif name == "armored":
        body.append(c("plate", (-4.8,14,-3), (4.8,24.5,3), "accent"))
        head.append(c("helm", (-4.6,28.5,-4.6), (4.6,33,4.6), "accent"))
        leg_r.append(c("greave_r", (-4.4,2,-2.6), (.0,8,2.4), "accent")); leg_l.append(c("greave_l", (0,2,-2.6), (4.4,8,2.4), "accent"))
    elif name == "spitter":
        head += [c("sac", (-3,21,-5.5), (3,25,-3), "accent", glow=10), c("drool", (-.5,19,-5), (.5,21,-4.3), "accent", glow=10)]
    elif name == "boomer":
        body += [c("belly", (-6,12,-6), (6,22,4), "skin"), c("boil1", (-5,17,-7), (-2,20,-6), "accent", glow=8), c("boil2", (2,14,-7), (4,16,-6), "accent", glow=8)]
    elif name == "toxic":
        body += [c("tank_r", (-5,17,2), (-1,26,6), "accent", glow=12), c("tank_l", (1,15,2), (5,23,6), "accent", glow=12)]
    elif name == "longarm":
        arm_r += [c(f"talon_r{i}", (-7.5+i,3,-2), (-6.9+i,6,-1), "accent") for i in range(3)]
        arm_l += [c(f"talon_l{i}", (4.5+i,3,-2), (5.1+i,6,-1), "accent") for i in range(3)]
    elif name == "riot":
        head += [c("helm", (-4.6,29,-4.6), (4.6,33,4.6), "shirt"), c("visor", (-4.4,26,-5), (4.4,29.5,-4.4), "accent")]
        arm_l += [c("shield", (1,6,-5), (10,25,-3.6), "dark"), c("stripe", (1,18,-5.2), (10,20,-5), "accent")]
    elif name == "flamer":
        body += [c("tank", (-3.5,13,2), (3.5,24,6.5), "accent"), c("cap", (-1.5,24,3), (1.5,26,5.5), "dark")]
        arm_r += [c("nozzle", (-7,9,-7), (-5,12,1), "dark"), c("pilot", (-6.4,10,-8), (-5.6,11,-7), "accent", glow=15)]
    elif name == "electric":
        body += [c("rod_r", (-4,22,2), (-3,34,3), "dark"), c("rod_l", (3,22,2), (4,34,3), "dark"),
                 c("orb_r", (-4.8,34,1.2), (-2.2,36.6,3.8), "accent", glow=15), c("orb_l", (2.2,34,1.2), (4.8,36.6,3.8), "accent", glow=15)]
    elif name == "guardian":
        body += [c("tabard", (-3,6,-2.6), (3,22,-2.1), "accent"), c("back", (-6,16,3), (6,28,4), "shirt")]
        head.append(c("halo", (-5,35,-.5), (5,36,.5), "accent", glow=15))

    if name == "crawler":
        body = [c("torso", (-4,3,-5), (4,8,7), "shirt"), c("guts", (-2,1,3), (2,3,7), "accent")]
        head = [c("skull", (-4,5,-12), (4,13,-4), "skin", faces=face)]
        arm_r = [c("arm_r", (-8,3,-11), (-4,7,-1), "skin")]; arm_l = [c("arm_l", (4,3,-11), (8,7,-1), "skin")]
        leg_r = [c("stump_r", (-4,3,7), (-.5,6,11), "pants")]; leg_l = [c("stump_l", (.5,3,7), (4,6,10), "pants")]
        pivots = {"body": (0,5,1), "h_head": (0,7,-4), "arm_r": (-4,6,-3), "arm_l": (4,6,-3), "leg_r": (-2,5,7), "leg_l": (2,5,7)}
    else:
        pivots = {"body": (0,12,0), "h_head": (0,24,0), "arm_r": (-4,22,0), "arm_l": (4,22,0), "leg_r": (-2,12,0), "leg_l": (2,12,0)}

    def b(n, cubes, kids=()): return Bone(n, pivots[n], cubes, kids)
    # "h_" makes BetterModel turn the head with the entity's look direction.
    root = Bone("root", (0,0,0), kids=[b("body", body, [b("h_head", head), b("arm_r", arm_r), b("arm_l", arm_l)]),
                                       b("leg_r", leg_r), b("leg_l", leg_l)])
    hit = {"crawler": ((-6,0,-10),(6,10,9)), "boss": ((-6,0,-5),(6,32,5))}.get(name, ((-5,0,-5),(5,32,5)))
    hitbox = {"type": "bounding_box", "name": "b_hitbox", "uuid": uid(m + "/hit"), "from": list(hit[0]), "to": list(hit[1])}

    reach = 0 if name == "crawler" else 75   # crawler arms already point forward
    lean = -18 if name == "runner" else -4
    def x(*pts): return rot(*[(t, (a, 0, 0)) for t, a in pts])
    def sway(a, length): return x((0, a), (length/2, -a), (length, a))
    def arm_sway(base, amp, length):
        return {"arm_r": x((0, ARM_FWD*(base+amp)), (length/2, ARM_FWD*(base-amp)), (length, ARM_FWD*(base+amp))),
                "arm_l": x((0, ARM_FWD*(base-amp)), (length/2, ARM_FWD*(base+amp)), (length, ARM_FWD*(base-amp)))}
    def pose(bone, *pts): return {bone: x(*pts)}
    step = 0.6 if name == "runner" else 1.0
    stride = 45 if name == "runner" else 28
    anims = {
        "idle": ("loop", 2.0, {**arm_sway(reach, 4, 2.0), **pose("body", (0,lean), (1.0,lean-3), (2.0,lean))}),
        "walk": ("loop", step, {**arm_sway(reach, 14 if reach else 35, step), "leg_r": sway(stride, step),
                                "leg_l": sway(-stride, step), "body": rot((0,(lean,0,4)), (step/2,(lean,0,-4)), (step,(lean,0,4)))}),
        "spawn": ("once", 1.0, {**arms((0,170), (0.6,150), (1.0,reach)), **pose("body", (0,20), (0.7,-20), (1.0,lean))}),
        "attack": ("once", 0.5, {**arms((0,reach), (0.15,reach+70), (0.3,reach-35), (0.5,reach)), **pose("body", (0,lean), (0.3,-22), (0.5,lean))}),
        "claw": ("once", 0.6, {**pose("arm_r", (0,ARM_FWD*reach), (0.15,ARM_FWD*140), (0.3,ARM_FWD*20), (0.6,ARM_FWD*reach)),
                               **pose("arm_l", (0,ARM_FWD*reach), (0.3,ARM_FWD*140), (0.45,ARM_FWD*20), (0.6,ARM_FWD*reach))}),
        "damage": ("once", 0.25, {**pose("body", (0,lean), (0.08,14), (0.25,lean)), **arms((0,reach), (0.08,reach-20), (0.25,reach))}),
        "death": ("hold", 1.0, {"root": {"rotation": [(0,(0,0,0)), (0.25,(FALL*12,0,0)), (0.7,(FALL*90,0,0)), (1.0,(FALL*90,0,0))],
                                         "position": [(0,(0,0,0)), (0.7,(0,2,0)), (1.0,(0,2,0))]}, **arms((0,reach), (0.7,160))}),
        "death_burn": ("hold", 1.0, {"root": {"rotation": [(0,(0,0,0)), (0.2,(FALL*22,0,0)), (0.55,(FALL*8,0,0)), (0.85,(FALL*90,0,0)), (1.0,(FALL*90,0,0))],
                                              "position": [(0,(0,0,0)), (0.85,(0,1.5,0)), (1.0,(0,1.5,0))]},
                                      **arms((0,reach), (0.2,reach+85), (0.55,reach+110), (0.85,25)),
                                      **pose("h_head", (0,0), (0.3,-28), (0.85,18))}),
        "death_explode": ("once", 0.7, {"root": {"rotation": [(0,(0,0,0)), (0.3,(-FALL*35,0,22)), (0.7,(-FALL*105,0,65))],
                                                "position": [(0,(0,0,0)), (0.35,(0,11,3)), (0.7,(0,-3,8))]},
                                       "body": {"scale": [(0,(1,1,1)), (0.35,(1.08,0.88,1.08)), (0.7,(0.12,0.12,0.12))]},
                                       **arms((0,reach), (0.3,155), (0.7,35))}),
    }
    if name == "climber":
        anims["climb"] = ("loop", 0.8, {**arm_sway(140, 35, 0.8), "leg_r": sway(35, 0.8), "leg_l": sway(-35, 0.8)})
    if name in ("spitter", "flamer", "electric"):
        anims["windup"] = ("hold", 0.6, {**pose("body", (0,lean), (0.5,18)), **pose("h_head", (0,0), (0.5,22)), **arms((0,reach), (0.5,reach+40))})
        anims["release"] = ("once", 0.4, {**pose("body", (0,18), (0.1,-28), (0.4,lean)), **pose("h_head", (0,22), (0.1,-18), (0.4,0))})
    if name == "crawler":
        anims["leap"] = ("once", 0.8, {**pose("body", (0,0), (0.2,25), (0.6,-15), (0.8,0)), **arms((0,0), (0.2,60), (0.8,0))})
    if name == "bomber":
        anims["fuse"] = ("hold", 2.0, {"body": {"scale": [(i*0.25, (1.18,1.1,1.18) if i % 2 else (1,1,1)) for i in range(9)]}, **arms((0,reach), (0.3,160))})
    if name == "guardian":
        anims["pulse"] = ("once", 1.0, {"body": {"scale": [(0,(1,1,1)), (0.4,(1.12,1.12,1.12)), (1.0,(1,1,1))]}, **arms((0,reach), (0.4,165), (1.0,reach))})
    write(m, [root], anims, zombie_texture(name), 32, extra=[hitbox])

# ---------------- effects ----------------
# 48x16 atlas: 0-16 soft star, 16-32 flame puff, 32-40 white core, 40-48 yellow / orange / red / smoke swatches
STAR, PUFF, WHITE = (0,0,16,16), (16,0,32,16), (33,1,39,7)
YEL, ORG, RED, SMOKE = (41,1,47,3), (41,5,47,7), (41,9,47,11), (41,13,47,15)

def fx_texture():
    rng = random.Random(11)
    px = [[(0,0,0,0)] * 48 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d, ray = math.hypot(dx, dy), min(abs(dx), abs(dy), abs(abs(dx) - abs(dy)))
            if d < 2.5: px[y][x] = (255,255,235,255)
            elif d < 4: px[y][x] = (255,220,90,255)
            elif ray < 1 and d < 8: px[y][x] = (255,150,35,255)
            d += rng.uniform(-1.8, 1.8)
            if d < 3: px[y][16+x] = (255,236,150,255)
            elif d < 5: px[y][16+x] = (255,150,30,255)
            elif d < 7: px[y][16+x] = (205,62,20,255)
        for x in range(32, 40): px[y][x] = (255,255,240,255)
        c = ((255,214,70), (255,128,24), (190,44,20), (66,58,56))[y // 4]
        for x in range(40, 48): px[y][x] = c + (255,)
    return png(48, 16, px)

def star(m, n, at, r, uvr, spin=0):
    """Three crossed planes."""
    x, y, z = at
    return [cube(m, n+"x", (x-r,y,z-r), (x+r,y,z+r), uvr, rot=(0,spin,0), glow=15),
            cube(m, n+"y", (x,y-r,z-r), (x,y+r,z+r), uvr, rot=(spin,0,0), glow=15),
            cube(m, n+"z", (x-r,y-r,z), (x+r,y+r,z), uvr, rot=(0,0,spin), glow=15)]

def scale(*pts): return {"scale": [(t, v if isinstance(v, tuple) else (v, v, v)) for t, v in pts]}
def pos(*pts): return {"position": list(pts)}

def muzzle_flash():
    m, tex = "muzzle_flash", fx_texture()
    bones = [Bone("core", (0,0,-2), star(m, "core", (0,0,-2), 4, STAR, 45)),
             Bone("lance", (0,0,0), [cube(m, "lh", (-1.5,0,-20), (1.5,0,0), PUFF, glow=15), cube(m, "lv", (0,-1.5,-20), (0,1.5,0), PUFF, glow=15)]),
             Bone("ring", (0,0,-4), [cube(m, "ring", (-7,-7,-4), (7,7,-4), STAR, glow=15)])]
    anims = {"flash": ("once", 0.2, {"core": scale((0,.5), (0.04,1.5), (0.2,.01)),
                                     "lance": scale((0,(.6,.6,.2)), (0.05,(1,1,1.2)), (0.14,(.01,.01,1.4))),
                                     "ring": {**scale((0,.2), (0.1,1.1), (0.16,.01)), **rot((0,(0,0,0)), (0.16,(0,0,60)))}})}
    write(m, bones, anims, tex, 48)

def impact_spark():
    m, tex = "impact_spark", fx_texture()
    bones = [Bone("flash", (0,0,0), star(m, "flash", (0,0,0), 3, STAR, 45))]
    anims = {"flash": scale((0,.4), (0.05,1.6), (0.14,.01))}
    rng = random.Random(3)
    for i in range(8):
        a = math.tau * i / 8
        v = (round(math.cos(a)*rng.uniform(6,11),2), round(rng.uniform(-3,9),2), round(math.sin(a)*rng.uniform(6,11),2))
        n = f"shard{i}"
        bones.append(Bone(n, (0,0,0), [cube(m, n, (-.6,-.6,-.6), (.6,.6,.6), YEL if i % 2 else ORG, glow=15)]))
        anims[n] = {**pos((0,(0,0,0)), (0.1,v), (0.25,(v[0]*1.4, v[1]-5, v[2]*1.4))), **scale((0,1.4), (0.15,1), (0.25,.01))}
    write(m, bones, {"burst": ("once", 0.25, anims)}, tex, 48)

def flame_jet():
    """A continuous stream: puffs travel nozzle -> tip (-Z, 7 blocks) on staggered loops."""
    m, tex = "flame_jet", fx_texture()
    n, length, reach, steps = 9, 0.45, 112, 9
    bones, anims = [], {}
    for i in range(n):
        b = f"puff{i}"
        bones.append(Bone(b, (0,0,0), star(m, b, (0,0,0), 8, PUFF, i*40 % 90 - 45)))
        positions, scales = [], []
        for k in range(steps + 1):
            p = (k / steps + i / n) % 1.0
            t = round(length * k / steps, 4)
            positions.append((t, (round(math.sin(i*2.4)*5*p,2), round(math.cos(i*1.7)*3*p + 6*p*p,2), round(-8-(reach-8)*p,2))))
            s = round(0.25 + 1.5 * p if p < .85 else max(.05, 1.53 * (1 - p) / .15), 3)
            scales.append((t, (s,s,s)))
        anims[b] = {"position": positions, "scale": scales}
    bones.append(Bone("tongue", (0,0,0), [cube(m, "th", (-2.5,0,-30), (2.5,0,0), PUFF, glow=15), cube(m, "tv", (0,-2.5,-30), (0,2.5,0), PUFF, glow=15),
                                           cube(m, "hot", (-.8,-.8,-7), (.8,.8,0), WHITE, glow=15)]))
    anims["tongue"] = scale(*[(round(i*length/6,4), (1, 1, 1.0 + (0.25 if i % 2 else -0.05))) for i in range(7)])
    write(m, bones, {"burn": ("loop", length, anims)}, tex, 48)

def explosion_blast():
    """Base radius about 64 units (4 blocks): flash, ring, rising fireball, debris, smoke."""
    m, tex = "explosion_blast", fx_texture()
    bones = [Bone("flash", (0,10,0), star(m, "flash", (0,10,0), 12, STAR, 45))]
    ring = []
    for i in range(16):
        a = math.tau * i / 16
        x, z = 16*math.cos(a), 16*math.sin(a)
        ring.append(cube(m, f"r{i}", (round(x-3,2),0,round(z-3,2)), (round(x+3,2),2,round(z+3,2)), ORG if i % 2 else YEL, glow=15))
    bones.append(Bone("ring", (0,1,0), ring))
    anims = {"flash": scale((0,.3), (0.05,3), (0.18,.01)),
             "ring": scale((0,(.2,1,.2)), (0.15,(2.6,1,2.6)), (0.35,(3.8,.5,3.8)), (0.5,(4,.01,4)))}
    rng = random.Random(9)
    for i, (at, r) in enumerate([((0,12,0),12), ((9,9,4),8), ((-8,11,-5),9), ((-3,20,6),8), ((4,18,-8),7)]):
        b = f"ball{i}"
        bones.append(Bone(b, at, star(m, b, at, r, PUFF, i*23)))
        anims[b] = {**scale((0,.2), (0.1,1.8), (0.3,2.1), (0.55,.01)), **pos((0,(0,0,0)), (0.55,(at[0]*.8, 14, at[2]*.8)))}
    for i in range(10):
        a = math.tau * i / 10
        b = f"chunk{i}"
        d, h = rng.uniform(34,60), rng.uniform(16,34)
        bones.append(Bone(b, (0,6,0), [cube(m, b, (-1.5,4.5,-1.5), (1.5,7.5,1.5), RED if i % 2 else YEL, rot=(35,20,45), glow=12)]))
        anims[b] = {**pos((0,(0,0,0)), (0.25,(round(math.cos(a)*d*.65,2), round(h,2), round(math.sin(a)*d*.65,2))),
                          (0.6,(round(math.cos(a)*d,2), -4, round(math.sin(a)*d,2)))), **scale((0,1), (0.45,.8), (0.65,.01))}
    for i in range(6):
        a = math.tau * i / 6
        b = f"smoke{i}"
        at = (round(math.cos(a)*10,2), 8, round(math.sin(a)*10,2))
        bones.append(Bone(b, at, [cube(m, b, (at[0]-4,4,at[2]-4), (at[0]+4,12,at[2]+4), SMOKE, rot=(20,i*30,20))]))
        anims[b] = {**scale((0,.01), (0.2,.01), (0.35,1.4), (0.55,1.6), (0.7,.01)), **pos((0.2,(0,0,0)), (0.7,(at[0], 22, at[2])))}
    write(m, bones, {"burst": ("once", 0.7, anims)}, tex, 48)

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for z in LOOKS: zombie(z)
    muzzle_flash(); impact_spark(); flame_jet(); explosion_blast()
    print(f"wrote {len(LOOKS)} zombies and 4 effects to {OUT}")
