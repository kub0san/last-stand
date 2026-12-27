"""Generate LastStand bandage texture (PNG) and BetterModel wrap animation (.bbmodel).

Run from the repo root: python tools/gen_bandage_assets.py
Uses only the Python standard library. Matches the .bbmodel 5.0 schema used by
tools/gen_bm_models.py (BetterModel 3.9.0).
"""
import base64
import json
import pathlib
import struct
import uuid
import zlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
TEX_OUT = ROOT / "resourcepack/assets/laststand/textures/item/bandage.png"
MODEL_OUT = ROOT / "src/main/resources/models/laststand/bandage_wrap.bbmodel"
SIDES = ("north", "east", "south", "west", "up", "down")


def uid(s):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, "laststand/" + s))


def write_png(width: int, height: int, pixels: list[tuple[int, int, int, int]]) -> bytes:
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        for x in range(width):
            raw.extend(pixels[y * width + x])

    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + chunk(b"IEND", b"")
    )


def build_bandage_texture() -> bytes:
    w, h = 16, 16
    gauze = (242, 238, 230, 255)
    gauze_mid = (218, 210, 196, 255)
    gauze_dark = (188, 178, 162, 255)
    red = (200, 50, 50, 255)
    red_dark = (158, 34, 34, 255)

    px = [gauze] * (w * h)
    # Subtle woven wrap shading for side/tail UVs [0..8, 0..12]
    for y in range(12):
        for x in range(8):
            if y % 3 == 0:
                px[y * w + x] = gauze_mid
            if x in (0, 7) or y in (0, 11):
                px[y * w + x] = gauze_dark
    # Spiral roll end-cap UVs [8..16, 0..8]
    for y in range(8):
        for x in range(8, 16):
            d = max(abs(x - 11.5), abs(y - 3.5))
            if d < 1.2:
                px[y * w + x] = gauze_dark
            elif int(d * 2) % 2 == 0:
                px[y * w + x] = gauze_mid
    # Medical red cross swatch UVs [8..16, 8..16]
    for y in range(8, 16):
        for x in range(8, 16):
            px[y * w + x] = red_dark if (x in (8, 15) or y in (8, 15)) else red
    return write_png(w, h, px)


def make_cube(name: str, frm: list[float], to: list[float], uv: list[int], rot=(0, 0, 0)) -> dict:
    return {
        "name": name,
        "uuid": uid("bandage_wrap/c/" + name),
        "type": "cube",
        "from": list(frm),
        "to": list(to),
        "origin": [(a + b) / 2 for a, b in zip(frm, to)],
        "rotation": list(rot),
        "faces": {side: {"uv": list(uv), "texture": 0} for side in SIDES},
    }


def kf(time: float, channel: str, values: list[float]) -> dict:
    return {
        "channel": channel,
        "time": time,
        "interpolation": "linear",
        "uuid": uid(f"bandage_wrap/wrap/{channel}/{time}"),
        "data_points": [dict(zip("xyz", map(str, values)))],
    }


def build_bbmodel(tex_bytes: bytes) -> dict:
    """Wrap animation around a player's torso (32 units ~= 2 blocks, origin y=0 at feet)."""
    b64 = "data:image/png;base64," + base64.b64encode(tex_bytes).decode("ascii")

    band_cube = make_cube("gauze_band", [-6.5, 12.0, -4.5], [6.5, 14.5, 4.5], [0, 0, 8, 6])
    roll_cube = make_cube("gauze_roll", [6.0, 11.2, -1.8], [9.2, 14.8, 1.8], [8, 0, 16, 8])
    cross_cube = make_cube("roll_cross", [9.2, 12.0, -0.9], [9.45, 14.0, 0.9], [9, 9, 15, 15])

    band_uuid = uid("bandage_wrap/b/band")
    roll_uuid = uid("bandage_wrap/b/roll")
    root_uuid = uid("bandage_wrap/b/root")

    roll_frames = []
    for t, y_deg in ((0.0, 0), (0.5, 240), (1.0, 480), (1.5, 720)):
        roll_frames.append(kf(t, "rotation", [0, y_deg, 0]))
    roll_frames += [
        kf(0.0, "position", [0, 0, 0]),
        kf(0.75, "position", [0, 1.5, 0]),
        kf(1.5, "position", [0, 0, 0]),
        kf(0.0, "scale", [1.0, 1.0, 1.0]),
        kf(1.3, "scale", [0.9, 0.9, 0.9]),
        kf(1.5, "scale", [0.1, 0.1, 0.1]),
    ]
    band_frames = [
        kf(0.0, "scale", [1.25, 0.4, 1.25]),
        kf(0.45, "scale", [1.05, 1.0, 1.05]),
        kf(1.25, "scale", [0.95, 1.05, 0.95]),
        kf(1.5, "scale", [0.85, 0.0, 0.85]),
    ]

    animators = {
        roll_uuid: {"name": "roll", "type": "bone", "keyframes": roll_frames},
        band_uuid: {"name": "band", "type": "bone", "keyframes": band_frames},
    }
    return {
        "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
        "name": "laststand_bandage_wrap",
        "resolution": {"width": 16, "height": 16},
        "elements": [band_cube, roll_cube, cross_cube],
        "outliner": [{
            "name": "root",
            "uuid": root_uuid,
            "origin": [0, 0, 0],
            "rotation": [0, 0, 0],
            "children": [
                {
                    "name": "band",
                    "uuid": band_uuid,
                    "origin": [0, 13.25, 0],
                    "rotation": [0, 0, 0],
                    "children": [band_cube["uuid"]],
                },
                {
                    "name": "roll",
                    "uuid": roll_uuid,
                    "origin": [0, 13.0, 0],
                    "rotation": [0, 0, 0],
                    "children": [roll_cube["uuid"], cross_cube["uuid"]],
                },
            ],
        }],
        "textures": [{
            "name": "bandage_wrap.png",
            "width": 16,
            "height": 16,
            "uv_width": 16,
            "uv_height": 16,
            "source": b64,
        }],
        "animations": [{
            "name": "wrap",
            "uuid": uid("bandage_wrap/a/wrap"),
            "loop": "once",
            "length": 1.5,
            "override": False,
            "animators": animators,
        }],
    }


def main() -> None:
    tex_bytes = build_bandage_texture()
    TEX_OUT.parent.mkdir(parents=True, exist_ok=True)
    TEX_OUT.write_bytes(tex_bytes)
    MODEL_OUT.parent.mkdir(parents=True, exist_ok=True)
    MODEL_OUT.write_text(json.dumps(build_bbmodel(tex_bytes), separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"Wrote {TEX_OUT}")
    print(f"Wrote {MODEL_OUT}")


if __name__ == "__main__":
    main()
