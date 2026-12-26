import json, os, sys, math, uuid

# Minimal zombie bbmodel generator. Produces one .bbmodel per type with required animations
# and a b_hitbox bounding box. Textures are written once as placeholders (never overwritten).

TYPES = ["walker","climber","runner","bomber","boss","crawler","armored","spitter","boomer","toxic","longarm","riot","flamer","electric","guardian"]
EXTRA = {
    "crawler":["crawl"],
    "climber":["climb"],
    "bomber":["fuse"],
    "spitter":["windup","release"],
    "flamer":["windup","release"],
    "electric":["windup","release"],
    "guardian":["pulse"],
    "riot":["block"],
    "longarm":["attack"],
    "boss":["attack"],
}
DEFAULT_HIT = ((-5, 0, -5), (5, 32, 5))
HIT = {
    "crawler": ((-6, 0, -10), (6, 8, 9)),
    "boss": ((-9, 0, -7), (9, 36, 7)),
    "armored": ((-6, 0, -6), (6, 32, 6)),
}
SCALE = {"crawler":0.6,"armored":1.0,"boomer":1.25,"longarm":1.15,"boss":1.4}

def uid(s):
    # deterministic uuid from name
    import hashlib
    h = hashlib.md5(s.encode()).hexdigest()
    return f"{h[:8]}-{h[8:12]}-{h[12:16]}-{h[16:20]}-{h[20:32]}"

def cube(name, origin, frm, to, uv=(0,0)):
    return {"name":name,"box_uv":True,"rescale":False,"locked":False,"light_emission":0,
            "render_order":"default","allow_mirror_modeling":True,
            "from":list(frm),"to":list(to),"autouv":0,"color":0,
            "origin":list(origin),"uv_offset":list(uv),"faces":{
                "north":{"uv":[0,0,1,1],"texture":0},"east":{"uv":[0,0,1,1],"texture":0},
                "south":{"uv":[0,0,1,1],"texture":0},"west":{"uv":[0,0,1,1],"texture":0},
                "up":{"uv":[0,0,1,1],"texture":0},"down":{"uv":[0,0,1,1],"texture":0}},
            "type":"cube","uuid":uid(name)}

def bone(name, origin, children):
    return {"name":name,"origin":list(origin),"color":0,"uuid":uid("bone/"+name),
            "export":True,"mirror_uv":False,"isOpen":False,"locked":False,
            "visibility":True,"autouv":0,"selected":False,"children":children}

def anim(name, loop, length, bones):
    # bones: dict bone_name -> list of keyframes {channel,time,data_points:[{x,y,z}]}
    animators = {}
    for bname, kfs in bones.items():
        bid = uid("bone/"+bname)
        animators[bid] = {"name":bname,"type":"bone","keyframes":kfs}
    return {"uuid":uid("anim/"+name),"name":name,"loop":loop,"override":False,
            "length":length,"snapping":24,"selected":False,"saved":True,"path":"",
            "anim_time_update":"","blend_weight":"","start_delay":"","loop_delay":"",
            "animators":animators}

def kf(channel, t, x=0,y=0,z=0, interp="linear"):
    return {"channel":channel,"data_points":[{"x":str(x),"y":str(y),"z":str(z)}],
            "uuid":uid(f"kf/{channel}/{t}/{x}/{y}/{z}"),"time":t,"color":-1,
            "interpolation":interp,"bezier_linked":True,"bezier_left_time":[-0.1,-0.1,-0.1],
            "bezier_left_value":[0,0,0],"bezier_right_time":[0.1,0.1,0.1],"bezier_right_value":[0,0,0]}

def base_bones(name):
    # simple humanoid: body, head, arm_l, arm_r, leg_l, leg_r
    parts = []
    # body
    parts.append(cube(f"{name}_body",[0,12,0],[-4,12,-2],[4,24,2],(16,16)))
    parts.append(cube(f"{name}_head",[0,24,0],[-4,24,-4],[4,32,4],(0,0)))
    parts.append(cube(f"{name}_arm_r",[-5,22,0],[-8,12,-2],[-4,24,2],(40,16)))
    parts.append(cube(f"{name}_arm_l",[5,22,0],[4,12,-2],[8,24,2],(40,16)))
    parts.append(cube(f"{name}_leg_r",[-2,12,0],[-4,0,-2],[0,12,2],(0,16)))
    parts.append(cube(f"{name}_leg_l",[2,12,0],[0,0,-2],[4,12,2],(0,16)))
    if name == "crawler":
        # lie flat: squat body
        parts = [cube(f"{name}_body",[0,4,0],[-4,2,-6],[4,6,6],(16,16)),
                 cube(f"{name}_head",[0,4,-6],[-4,2,-10],[4,10,-2],(0,0)),
                 cube(f"{name}_arm_r",[-5,4,-4],[-8,2,-8],[-4,6,0],(40,16)),
                 cube(f"{name}_arm_l",[5,4,-4],[4,2,-8],[8,6,0],(40,16)),
                 cube(f"{name}_leg_r",[-2,4,6],[-4,2,6],[0,6,12],(0,16)),
                 cube(f"{name}_leg_l",[2,4,6],[0,2,6],[4,6,12],(0,16))]
    elif name == "longarm":
        parts[2] = cube(f"{name}_arm_r",[-5,22,0],[-8,6,-2],[-4,24,2],(40,16))
        parts[3] = cube(f"{name}_arm_l",[5,22,0],[4,6,-2],[8,24,2],(40,16))
    elif name == "boss":
        parts = [cube(f"{name}_body",[0,14,0],[-6,14,-3],[6,28,3],(16,16)),
                 cube(f"{name}_head",[0,28,0],[-5,28,-5],[5,36,5],(0,0)),
                 cube(f"{name}_arm_r",[-7,26,0],[-11,10,-3],[-6,28,3],(40,16)),
                 cube(f"{name}_arm_l",[7,26,0],[6,10,-3],[11,28,3],(40,16)),
                 cube(f"{name}_leg_r",[-3,14,0],[-6,0,-3],[0,14,3],(0,16)),
                 cube(f"{name}_leg_l",[3,14,0],[0,0,-3],[6,14,3],(0,16))]
    return parts

def build(name):
    elements = base_bones(name)
    # outliner bones referencing cubes
    children = []
    for e in elements:
        children.append(e["uuid"])
    # hitbox
    lo, hi = HIT.get(name, DEFAULT_HIT)
    hit_id = uid(f"{name}/hitbox")
    elements.append({"type":"bounding_box","name":"b_hitbox","uuid":hit_id,
                     "from":list(lo),"to":list(hi)})
    children.append(hit_id)

    outliner = [{"name":"root","origin":[0,0,0],"color":0,"uuid":uid(f"{name}/root"),
                 "export":True,"mirror_uv":False,"isOpen":True,"locked":False,
                 "visibility":True,"autouv":0,"selected":False,"children":children}]

    # animations
    req = ["idle","walk","spawn","attack","claw","damage","death"]
    extras = EXTRA.get(name, [])
    # make sure attack included for longarm/boss (already in req)
    names = list(dict.fromkeys(req + extras))
    anims = []
    for an in names:
        loop = "loop" if an in ("idle","walk","climb") else ("hold" if an in ("death","windup","fuse","pulse") else "once")
        length = 1.0
        if an in ("attack","claw","damage","release"): length = 0.5
        if an in ("spawn","fuse","pulse","leap"): length = 0.8
        if an == "death": length = 1.0
        if an in ("walk","idle","climb"): length = 1.0
        # simple bone keyframes per anim
        bones = {}
        def add(b,ch,t,x=0,y=0,z=0):
            bones.setdefault(b,[]).append(kf(ch,t,x,y,z))
        if an == "idle":
            add("root","rotation",0,0,0,0); add("root","rotation",1.0,0,0,0)
            add("root","position",0,0,0,0); add("root","position",1.0,0,0.5,0)
        elif an == "walk":
            add("root","position",0,0,0,0); add("root","position",0.5,0,0.2,0); add("root","position",1.0,0,0,0)
            add("root","rotation",0,0,0,0); add("root","rotation",0.25,0,0,4); add("root","rotation",0.75,0,0,-4); add("root","rotation",1.0,0,0,0)
        elif an == "spawn":
            add("root","position",0,0,-24,0); add("root","position",0.8,0,0,0)
        elif an in ("attack","claw"):
            add("root","rotation",0,0,0,0); add("root","rotation",0.2,-20,0,0); add("root","rotation",0.5,0,0,0)
        elif an == "damage":
            add("root","rotation",0,0,0,0); add("root","rotation",0.1,10,0,0); add("root","rotation",0.5,0,0,0)
        elif an == "death":
            add("root","rotation",0,0,0,0); add("root","rotation",0.6,-90,0,0); add("root","rotation",1.0,-90,0,0)
        elif an == "climb":
            add("root","position",0,0,0,0); add("root","position",0.5,0,0.3,0); add("root","position",1.0,0,0,0)
        elif an == "crawl":
            add("root","position",0,0,0,0); add("root","position",0.5,0,0,0.2); add("root","position",1.0,0,0,0)
        elif an == "leap":
            add("root","position",0,0,0,0); add("root","position",0.3,0,6,0); add("root","position",0.8,0,0,0)
        elif an == "fuse":
            add("root","scale",0,1,1,1); add("root","scale",0.4,1.1,1.1,1.1); add("root","scale",0.8,1,1,1)
        elif an == "windup":
            add("root","rotation",0,0,0,0); add("root","rotation",0.8,-15,0,0)
        elif an == "release":
            add("root","rotation",0,-15,0,0); add("root","rotation",0.2,10,0,0); add("root","rotation",0.5,0,0,0)
        elif an == "pulse":
            add("root","scale",0,1,1,1); add("root","scale",0.4,1.15,1.15,1.15); add("root","scale",0.8,1,1,1)
        elif an == "block":
            add("root","rotation",0,0,0,0); add("root","rotation",0.2,0,0,0); add("root","rotation",0.8,0,0,0)
        else:
            add("root","rotation",0,0,0,0); add("root","rotation",length,0,0,0)
        anims.append(anim(an, loop, length, bones))

    model = {
        "meta": {"format_version":"4.10","model_format":"bedrock","box_uv":True},
        "name": f"laststand_zombie_{name}",
        "model_identifier": f"laststand_zombie_{name}",
        "visible_box":[1,1,0],
        "variable_placeholders":"",
        "variable_placeholder_buttons":[],
        "timeline_setups":[],
        "unhandled_root_fields":{},
        "resolution":{"width":64,"height":64},
        "elements": elements,
        "outliner": outliner,
        "textures": [],
        "animations": anims,
    }
    return model

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    out_dir = os.path.join(root, "src","main","resources","models","laststand")
    tex_dir = os.path.join(root, "tools","zombie_textures")
    os.makedirs(out_dir, exist_ok=True)
    os.makedirs(tex_dir, exist_ok=True)
    for t in TYPES:
        path = os.path.join(out_dir, f"zombie_{t}.bbmodel")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(build(t), f)
        tex = os.path.join(tex_dir, f"{t}.png")
        if not os.path.exists(tex):
            # write a tiny 1x1 placeholder png
            import struct, zlib
            def chunk(t,b): c=struct.pack('>I',len(b))+t+b+struct.pack('>I',zlib.crc32(t+b)&0xffffffff); return c
            raw = b'\x00' + bytes([80,120,80,255])
            png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB',1,1,8,6,0,0,0)) + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b'')
            with open(tex,'wb') as f: f.write(png)
        print("wrote", path)

if __name__ == "__main__":
    main()

