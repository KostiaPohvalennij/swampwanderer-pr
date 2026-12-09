import json
import math
import os
import shutil
import struct
import zipfile
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES_ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer")
ARCHIVE_DIR = os.path.join(ROOT, "archive", "legacy_bb_resources")

# --- Pure-Python PNG Encoder / Decoder (RGBA 8-bit) ---
def read_png_rgba(data):
    assert data[:8] == b"\x89PNG\r\n\x1a\n", "Not a PNG"
    pos = 8
    width = height = bit_depth = color_type = None
    idat = bytearray()
    palette = None
    trns = None
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos+4])[0]
        ctype = data[pos+4:pos+8]
        cdata = data[pos+8:pos+8+length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, comp, flt, interlace = struct.unpack(">IIBBBBB", cdata)
            assert interlace == 0 and bit_depth == 8
        elif ctype == b"PLTE":
            palette = [tuple(cdata[i:i+3]) for i in range(0, len(cdata), 3)]
        elif ctype == b"tRNS":
            trns = cdata
        elif ctype == b"IDAT":
            idat.extend(cdata)
        elif ctype == b"IEND":
            break
    raw = zlib.decompress(bytes(idat))
    bpp = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[color_type]
    stride = width * bpp
    pixels = [[(0, 0, 0, 255)] * width for _ in range(height)]
    prev_row = bytearray(stride)
    idx = 0
    for y in range(height):
        ft = raw[idx]
        idx += 1
        row = bytearray(raw[idx:idx+stride])
        idx += stride
        if ft == 1:
            for i in range(bpp, stride):
                row[i] = (row[i] + row[i - bpp]) & 0xFF
        elif ft == 2:
            for i in range(stride):
                row[i] = (row[i] + prev_row[i]) & 0xFF
        elif ft == 3:
            for i in range(stride):
                left = row[i - bpp] if i >= bpp else 0
                row[i] = (row[i] + ((left + prev_row[i]) >> 1)) & 0xFF
        elif ft == 4:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                b = prev_row[i]
                c = prev_row[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[i] = (row[i] + pr) & 0xFF
        prev_row = row
        for x in range(width):
            if color_type == 6:
                pixels[y][x] = (row[x*4], row[x*4+1], row[x*4+2], row[x*4+3])
            elif color_type == 2:
                pixels[y][x] = (row[x*3], row[x*3+1], row[x*3+2], 255)
            elif color_type == 3:
                pi = row[x]
                r, g, b = palette[pi]
                a = trns[pi] if (trns is not None and pi < len(trns)) else 255
                pixels[y][x] = (r, g, b, a)
            elif color_type == 4:
                v = row[x*2]
                pixels[y][x] = (v, v, v, row[x*2+1])
            elif color_type == 0:
                v = row[x]
                pixels[y][x] = (v, v, v, 255)
    return width, height, pixels

def write_png_rgba(path, width, height, pixels):
    raw = bytearray()
    for y in range(height):
        raw.append(0)  # filter type 0
        row = pixels[y]
        for x in range(width):
            px_col = row[x]
            r, g, b = px_col[0], px_col[1], px_col[2]
            a = px_col[3] if len(px_col) > 3 else 255
            raw.extend((r & 0xFF, g & 0xFF, b & 0xFF, a & 0xFF))
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    idat = zlib.compress(bytes(raw), 9)
    png_bytes = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png_bytes)

# --- Deterministic Pixel Art Helpers ---
def hash2(x, y, seed=1337):
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0

def clamp_rgb(r, g, b, a=255):
    return (max(0, min(255, int(round(r)))),
            max(0, min(255, int(round(g)))),
            max(0, min(255, int(round(b)))),
            max(0, min(255, int(round(a)))))

def lerp_c(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return clamp_rgb(
        c1[0] + (c2[0] - c1[0]) * t,
        c1[1] + (c2[1] - c1[1]) * t,
        c1[2] + (c2[2] - c1[2]) * t,
        255
    )

def make_canvas(w, h, fill=(22, 18, 15, 255)):
    return [[fill for _ in range(w)] for _ in range(h)]

def fill_bark_tile(img, ox, oy, w, h, seed=11):
    # Gnarled dark swamp bark: rich chocolate-charcoal with warm highlights and deep fissures
    c_fissure = (18, 13, 10)
    c_dark = (30, 22, 17)
    c_mid = (46, 35, 27)
    c_hi = (64, 49, 38)
    for y in range(h):
        for x in range(w):
            # Vertical sinuous bark grain
            wave = math.sin(y * 0.35 + hash2(x // 4, 0, seed) * 4.0) * 1.1
            ridge = math.sin((x + wave) * (math.pi / 3.0))
            n = hash2(x, y, seed)
            gn = hash2(x, y // 2, seed + 5)
            # Subtle knot around (w*0.55, h*0.45)
            dx = (x - w * 0.55) * 1.3
            dy = (y - h * 0.45) * 0.7
            kd = math.sqrt(dx * dx + dy * dy)
            knot = math.sin(kd * 1.1) * 0.35 if kd < 7.0 else 0.0
            val = ridge * 0.45 + (gn - 0.5) * 0.35 + (n - 0.5) * 0.18 + knot
            if val < -0.35:
                col = c_fissure
            elif val < -0.05:
                col = lerp_c(c_fissure, c_dark, (val + 0.35) / 0.30)
            elif val < 0.30:
                col = lerp_c(c_dark, c_mid, (val + 0.05) / 0.35)
            else:
                col = lerp_c(c_mid, c_hi, min(1.0, (val - 0.30) / 0.35))
            img[oy + y][ox + x] = col

def fill_moss_bark_tile(img, ox, oy, w, h):
    fill_bark_tile(img, ox, oy, w, h, seed=29)
    # Organic clustered moss tufts over bark
    centers = [(7, 7, 5.2), (22, 11, 5.8), (12, 23, 6.2), (25, 25, 4.8)]
    c_moss_dark = (34, 52, 24)
    c_moss_mid = (58, 86, 36)
    c_moss_hi = (92, 128, 52)
    for y in range(h):
        for x in range(w):
            strength = 0.0
            for cx, cy, rad in centers:
                d = math.sqrt((x - cx) ** 2 + (y - cy) ** 2)
                jitter = (hash2(x, y, 71) - 0.5) * 2.2
                s = 1.0 - (d + jitter) / rad
                if s > strength:
                    strength = s
            if strength > 0.18:
                n = hash2(x, y, 91)
                shade = max(0.0, min(1.0, strength * 0.9 + (n - 0.5) * 0.4 - (y % 4 == 3) * 0.12))
                if shade < 0.4:
                    mcol = lerp_c(c_moss_dark, c_moss_mid, shade / 0.4)
                else:
                    mcol = lerp_c(c_moss_mid, c_moss_hi, (shade - 0.4) / 0.6)
                img[oy + y][ox + x] = mcol

def fill_leaves_tile(img, ox, oy, w, h):
    c_bg = (24, 38, 22)
    c_dark = (36, 60, 30)
    c_mid = (54, 88, 40)
    c_hi = (80, 122, 54)
    c_vein = (98, 140, 66)
    for y in range(h):
        for x in range(w):
            # Overlapping 16x16 leaf quadrants + subtle cross-veins
            lx = (x % 16) - 7.5
            ly = (y % 16) - 7.5
            dist = math.sqrt(lx * lx * 0.85 + ly * ly * 0.65)
            n = hash2(x, y, 103)
            if dist > 6.8:
                col = lerp_c(c_bg, c_dark, n * 0.5)
            elif dist > 5.0:
                col = lerp_c(c_dark, c_mid, 0.35 + n * 0.3)
            else:
                midrib = abs(lx - ly * 0.25) < 0.85
                vein = abs(abs(lx) - (ly + 4) * 0.55) < 0.65 and ly > -3
                t = 1.0 - (dist / 5.5) + (n - 0.5) * 0.25
                col = c_vein if midrib else (lerp_c(c_mid, c_hi, 0.6) if vein else lerp_c(c_mid, c_hi, t))
            img[oy + y][ox + x] = col

def fill_amber_bloom_tile(img, ox, oy, w, h):
    c_border = (66, 46, 16)
    c_deep = (108, 76, 22)
    c_mid = (154, 110, 32)
    c_hi = (196, 146, 48)
    c_core = (224, 176, 72)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            n = hash2(x, y, 151)
            dx = (x - (w - 1) / 2.0)
            dy = (y - (h - 1) / 2.0)
            ang = math.atan2(dy, dx)
            radial = math.sqrt(dx * dx + dy * dy) / (w * 0.5)
            petal = 0.5 + 0.5 * math.cos(ang * 4.0)
            if edge < 2:
                col = lerp_c(c_border, c_deep, n * 0.5)
            elif edge < 4:
                col = lerp_c(c_deep, c_mid, 0.3 + n * 0.4)
            else:
                t = max(0.0, min(1.0, (1.0 - radial * 0.65) * 0.75 + petal * 0.25 + (n - 0.5) * 0.15))
                col = lerp_c(c_mid, c_hi, t) if t < 0.72 else lerp_c(c_hi, c_core, (t - 0.72) / 0.28)
            img[oy + y][ox + x] = col

def fill_mask_tile(img, ox, oy, w, h):
    # Base: exact body bark grain so mask and head/body share one organic bark gradient
    fill_bark_tile(img, ox, oy, w, h, seed=211)
    # In (0..18, 0..20) relative to (ox, oy) (= original 9x10 mask * 2):
    # Carved directly into the boss's bark face (no harsh black box frame):
    # subtly lighter carved bark in the center blending into body bark at edges,
    # larger hollow empty crimson eyes, and asymmetric weeping blood tears & drops.
    c_fissure = (18, 13, 10)
    c_dark = (30, 22, 17)
    c_mid = (48, 36, 28)
    c_hi = (70, 54, 41)
    c_moss = (44, 66, 28)

    mw, mh = 18, 20
    for y in range(mh):
        for x in range(mw):
            # Subtle radial carved-face distinction that fades smoothly into the head's bark
            nx = (x - (mw - 1) / 2.0) / (mw * 0.5)
            ny = (y - (mh - 1) / 2.0) / (mh * 0.5)
            radial = max(0.0, 1.0 - math.sqrt(nx * nx + ny * ny) * 0.85)

            wave = math.sin(y * 0.35 + hash2(x // 3, 0, 217) * 4.0) * 1.0
            ridge = math.sin((x + wave) * (math.pi / 3.2))
            n = hash2(x, y, 223)
            gn = hash2(x, y // 2, 229)
            edge_dist = min(x, y, mw - 1 - x, mh - 1 - y)
            # Soft subtle carved bevel at edge instead of hard black box
            edge_shade = -0.14 if edge_dist == 0 else (-0.06 if edge_dist == 1 else 0.0)
            val = ridge * 0.40 + (gn - 0.5) * 0.32 + (n - 0.5) * 0.16 + radial * 0.22 + edge_shade

            if val < -0.35:
                col = c_fissure
            elif val < -0.05:
                col = lerp_c(c_fissure, c_dark, (val + 0.35) / 0.30)
            elif val < 0.30:
                col = lerp_c(c_dark, c_mid, (val + 0.05) / 0.35)
            else:
                col = lerp_c(c_mid, c_hi, min(1.0, (val - 0.30) / 0.40))

            # Faint edge moss traces matching head/body moss bark
            if edge_dist <= 1 and hash2(x, y, 251) > 0.80:
                col = lerp_c(col, c_moss, 0.55)
            # Subtle central vertical bark stress fissure on forehead/chin
            if x in (8, 9) and (1 <= y <= 4 or 16 <= y <= 18) and hash2(x, y, 263) > 0.35:
                col = lerp_c(c_fissure, col, 0.35)

            img[oy + y][ox + x] = col

    # Overlay larger hollow empty crimson eyes & weeping blood tears (no mouth/brows)
    # Left eye aperture: x=3..6, y=6..8; Right eye aperture: x=11..14, y=6..8
    overlay_rows = [
        "                  ",  # 0
        "                  ",  # 1
        "                  ",  # 2
        "                  ",  # 3
        "                  ",  # 4
        "  skkkks  skkkks  ",  # 5  soft dark carved socket top shadow
        "  krRRrk  krRRrk  ",  # 6  upper hollow crimson eye
        "  kREERk  kREERk  ",  # 7  wide cold empty red stare (4px wide)
        "  kdRdvs  svdRdk  ",  # 8  lower socket bleeding out
        "   drd       dr   ",  # 9  blood welling under eyes
        "   rd        rd   ",  # 10
        "   d r       dr   ",  # 11
        "   rd        d    ",  # 12
        "   dr        rd   ",  # 13
        "    d        d    ",  # 14
        "   r         r    ",  # 15
        "   d         d    ",  # 16
        "             r    ",  # 17
        "                  ",  # 18
        "                  ",  # 19
    ]
    overlay_pal = {
        "s": ("blend", (14, 10, 8), 0.55),
        "k": ("solid", (10, 6, 7)),
        "v": ("solid", (36, 4, 7)),
        "r": ("solid", (98, 8, 12)),
        "d": ("solid", (152, 13, 17)),
        "R": ("solid", (204, 17, 21)),
        "E": ("solid", (240, 24, 26)),
    }

    for y, row in enumerate(overlay_rows):
        assert len(row) == mw, f"Overlay row {y} length mismatch: {len(row)}"
        for x, ch in enumerate(row):
            if ch == " ":
                continue
            spec = overlay_pal[ch]
            n = hash2(x, y, 277)
            if spec[0] == "blend":
                img[oy + y][ox + x] = lerp_c(img[oy + y][ox + x], spec[1], spec[2])
            else:
                base = spec[1]
                if ch in ("r", "d"):
                    j = (n - 0.5) * 10.0
                    img[oy + y][ox + x] = clamp_rgb(base[0] + j, base[1] + j * 0.4, base[2] + j * 0.4)
                else:
                    img[oy + y][ox + x] = (base[0], base[1], base[2], 255)

def fill_rose_petal_tile(img, ox, oy, w, h):
    c_border = (56, 20, 34)
    c_deep = (88, 32, 54)
    c_mid = (128, 52, 82)
    c_hi = (164, 76, 110)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            n = hash2(x, y, 307)
            dx = x - w * 0.5
            dy = y - h * 0.35
            d = math.sqrt(dx * dx + dy * dy) / (w * 0.55)
            petal_split = (y > h * 0.42 and abs(x - w * 0.5) < 1.2)
            if edge < 2 or petal_split:
                col = lerp_c(c_border, c_deep, n * 0.5)
            else:
                t = max(0.0, min(1.0, 1.0 - d * 0.75 + (n - 0.5) * 0.2))
                col = lerp_c(c_deep, c_mid, t * 1.2) if t < 0.6 else lerp_c(c_mid, c_hi, (t - 0.6) / 0.4)
            img[oy + y][ox + x] = col

def fill_amber_cluster_tile(img, ox, oy, w, h):
    c_border = (74, 52, 16)
    c_deep = (114, 80, 24)
    c_mid = (158, 114, 34)
    c_hi = (198, 150, 52)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            n = hash2(x, y, 331)
            petal_split = (y > h * 0.42 and abs(x - w * 0.5) < 1.2)
            dx = x - w * 0.5
            dy = y - h * 0.35
            d = math.sqrt(dx * dx + dy * dy) / (w * 0.55)
            if edge < 2 or petal_split:
                col = lerp_c(c_border, c_deep, n * 0.5)
            else:
                t = max(0.0, min(1.0, 1.0 - d * 0.75 + (n - 0.5) * 0.2))
                col = lerp_c(c_deep, c_mid, t * 1.2) if t < 0.6 else lerp_c(c_mid, c_hi, (t - 0.6) / 0.4)
            img[oy + y][ox + x] = col

def fill_crimson_core_tile(img, ox, oy, w, h):
    c_dark = (26, 8, 10)
    c_mid = (52, 14, 16)
    c_hi = (82, 22, 24)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            n = hash2(x, y, 353)
            vein = math.sin(x * 0.5 + y * 0.4 + n * 2.0)
            t = max(0.0, min(1.0, 0.5 + vein * 0.25 + (n - 0.5) * 0.2))
            if edge < 3:
                col = lerp_c(c_dark, c_mid, 0.4)
            else:
                col = lerp_c(c_mid, c_hi, t)
            img[oy + y][ox + x] = col

# --- Weapon Atlas Painter (works at scale=1 for 64x64 block inside boss atlas, or scale=2 for 128x128 weapon atlas) ---
def paint_weapon_atlas(img, ox, oy, s):
    """
    Original 64x64 weapon layout (now scaled by s=1 for 64x64 boss bottom-left, or s=2 for 128x128 standalone weapon texture):
      (0,0)  32x16 * s : forged bog-iron guard metal (with rust spot at ~(3..7, 10..13) & recessed dark square ~(10..16, 4..10))
      (32,0) 16x16 * s : mossy wrap lines
      (48,0) 16x16 * s : dark wood handle + grip bands
      (0,16) 16x16 * s : mossy guard trim
      (16,16)16x16 * s : rose-crimson faceted gem/petals
      (32,16)16x16 * s : amber-gold faceted gem/petals
      (48,16)16x16 * s : dark iron socket/pommel
      (0,32) 32x32 * s : rose-fang blade (bevel on right columns 26..30, fuller groove around 6..12, rust accents)
      (32,32)32x32 * s : amber-fang blade (bevel on right columns 26..30, fuller groove around 6..12, rust accents)
    """
    c_steel_dk = (44, 52, 62)
    c_steel_md = (68, 79, 92)
    c_steel_lt = (102, 114, 128)
    c_steel_edge = (138, 150, 164)
    c_rust_dk = (92, 34, 10)
    c_rust_lt = (142, 58, 18)

    # Helper to transform logical u,v (in 0..64) into pixel coords
    def put_region(lu, lv, lw, lh, fn):
        pw, ph = lw * s, lh * s
        px0, py0 = ox + lu * s, oy + lv * s
        for py in range(ph):
            for px in range(pw):
                u = px / float(s)
                v = py / float(s)
                img[py0 + py][px0 + px] = fn(u, v, px, py)

    # 1) Guard metal (0,0, 32x16)
    def fn_guard(u, v, px, py):
        n = hash2(px, py, 401)
        if v < 1.5 or v > 14.5 or u < 1.5 or u > 30.5:
            return lerp_c(c_steel_lt, c_steel_edge, 0.4 + n * 0.3)
        # Recessed socket & rust accent matching original layout
        if 10.0 <= u <= 16.5 and 4.0 <= v <= 10.0:
            return lerp_c((32, 38, 46), c_steel_dk, n * 0.4)
        if 3.2 <= u <= 6.8 and 10.2 <= v <= 13.2:
            d = math.sqrt(((u - 5.0) / 1.8) ** 2 + ((v - 11.7) / 1.5) ** 2)
            return lerp_c(c_rust_lt, c_rust_dk, min(1.0, d))
        grain = math.sin(u * 0.9 + v * 0.4) * 0.25 + (n - 0.5) * 0.3
        return lerp_c(c_steel_dk, c_steel_md, 0.5 + grain)
    put_region(0, 0, 32, 16, fn_guard)

    # 2) Mossy wrap (32,0, 16x16)
    def fn_moss_wrap(u, v, px, py):
        n = hash2(px, py, 409)
        if v < 1.2 or v > 14.8:
            return lerp_c((66, 98, 42), (96, 134, 58), n)
        band = math.sin(v * 1.45 + u * 0.25)
        return lerp_c((28, 46, 22), (54, 82, 34), 0.5 + band * 0.35 + (n - 0.5) * 0.25)
    put_region(32, 0, 16, 16, fn_moss_wrap)

    # 3) Dark wood handle (48,0, 16x16)
    def fn_handle(u, v, px, py):
        n = hash2(px, py, 419)
        ring = abs((v % 4.0) - 2.0) < 0.65 and 2.5 < u < 13.5
        if ring:
            return lerp_c((48, 34, 24), (74, 54, 38), n)
        grain = math.sin(u * 0.6 + n * 1.5) * 0.25
        return lerp_c((24, 17, 13), (38, 27, 21), 0.5 + grain + (n - 0.5) * 0.2)
    put_region(48, 0, 16, 16, fn_handle)

    # 4) Mossy guard trim (0,16, 16x16)
    def fn_moss_trim(u, v, px, py):
        n = hash2(px, py, 431)
        tuft = 0.0
        for cx, cy in ((5.0, 5.5), (10.5, 10.5)):
            d = math.sqrt((u - cx) ** 2 + (v - cy) ** 2)
            tuft = max(tuft, 1.0 - d / 3.4)
        if tuft > 0.15:
            return lerp_c((52, 82, 34), (82, 118, 48), min(1.0, tuft + (n - 0.5) * 0.3))
        return lerp_c((26, 42, 20), (40, 62, 28), n)
    put_region(0, 16, 16, 16, fn_moss_trim)

    # 5) Rose faceted gem/flower (16,16, 16x16)
    def fn_rose_gem(u, v, px, py):
        n = hash2(px, py, 443)
        if u < 2.0 or u > 14.0 or v < 2.0 or v > 14.0:
            return lerp_c((52, 18, 32), (76, 28, 46), n * 0.6)
        if v < 5.0:
            return lerp_c((146, 62, 96), (178, 88, 124), 0.4 + n * 0.4)
        if abs(u - 8.0) < 0.8 and v >= 6.0:
            return (64, 22, 38)
        d = math.sqrt((u - 8.0) ** 2 + (v - 9.0) ** 2) / 6.0
        return lerp_c((132, 54, 84), (92, 34, 56), min(1.0, d + (n - 0.5) * 0.2))
    put_region(16, 16, 16, 16, fn_rose_gem)

    # 6) Amber faceted gem/flower (32,16, 16x16)
    def fn_amber_gem(u, v, px, py):
        n = hash2(px, py, 449)
        if u < 2.0 or u > 14.0 or v < 2.0 or v > 14.0:
            return lerp_c((74, 52, 16), (104, 74, 24), n * 0.6)
        if v < 5.0:
            return lerp_c((176, 128, 40), (214, 164, 62), 0.4 + n * 0.4)
        if abs(u - 8.0) < 0.8 and v >= 6.0:
            return (86, 60, 20)
        d = math.sqrt((u - 8.0) ** 2 + (v - 9.0) ** 2) / 6.0
        return lerp_c((166, 120, 36), (118, 82, 24), min(1.0, d + (n - 0.5) * 0.2))
    put_region(32, 16, 16, 16, fn_amber_gem)

    # 7) Pommel/socket (48,16, 16x16)
    def fn_pommel(u, v, px, py):
        n = hash2(px, py, 461)
        if 4.0 <= u <= 12.0 and 4.0 <= v <= 12.0:
            if 6.0 <= u <= 10.0 and 6.0 <= v <= 10.0:
                return lerp_c((18, 14, 13), (28, 22, 20), n)
            return lerp_c((42, 32, 28), (58, 44, 38), n)
        return lerp_c((24, 18, 16), (34, 26, 23), n)
    put_region(48, 16, 16, 16, fn_pommel)

    # 8 & 9) Blade panels (0,32, 32x32) & (32,32, 32x32)
    def make_blade_fn(is_amber):
        rust1 = (9.5, 19.5) if is_amber else (3.5, 3.0)
        rust2 = (22.5, 21.5) if is_amber else (14.5, 4.5)
        seed = 509 if is_amber else 491
        def fn_blade(u, v, px, py):
            n = hash2(px, py, seed)
            # Outer dark steel border & crisp honed cutting-edge bevel along u=26..29
            if 26.2 <= u <= 29.0:
                t = (u - 26.2) / 2.8
                if u > 28.4:
                    return lerp_c(c_steel_md, c_steel_dk, 0.7)
                return lerp_c(c_steel_lt, c_steel_edge, min(1.0, 0.5 + math.sin(t * math.pi) * 0.5 + (n - 0.5) * 0.15))
            if u < 1.2 or u > 30.8 or v < 1.2 or v > 30.8:
                return lerp_c((32, 38, 46), c_steel_dk, n * 0.5)
            # Dark fuller groove / recessed slot
            if 6.2 <= u <= 12.8 and 8.0 <= v <= 16.0:
                return lerp_c((36, 43, 52), c_steel_dk, n * 0.5)
            # Subtle spine line near u=1.8 and vertical ridge near u=24.8
            if abs(u - 24.8) < 0.7 or abs(v - 16.5) < 0.6:
                return lerp_c(c_steel_dk, c_steel_md, 0.25 + n * 0.2)
            # Weathered bog-iron rust pockets matching original accents
            for rx, ry in (rust1, rust2):
                d = math.sqrt(((u - rx) / 2.3) ** 2 + ((v - ry) / 1.6) ** 2)
                if d < 1.0:
                    return lerp_c(c_rust_lt, c_rust_dk, min(1.0, d * 0.85 + (1.0 - n) * 0.25))
            # Forged hammered steel shading
            hammer = math.sin(u * 0.7 + v * 0.5) * 0.18 + (hash2(px // 2, py // 2, seed + 3) - 0.5) * 0.28 + (n - 0.5) * 0.18
            return lerp_c(c_steel_dk, c_steel_md, 0.52 + hammer)
        return fn_blade

    put_region(0, 32, 32, 32, make_blade_fn(False))
    put_region(32, 32, 32, 32, make_blade_fn(True))

def generate_boss_128(path):
    img = make_canvas(128, 128, (22, 18, 15, 255))
    # Top 128x64: 2x upscaled high-detail boss tiles (4x2 of 32x32)
    fill_bark_tile(img, 0, 0, 32, 32, seed=11)
    fill_moss_bark_tile(img, 32, 0, 32, 32)
    fill_leaves_tile(img, 64, 0, 32, 32)
    fill_amber_bloom_tile(img, 96, 0, 32, 32)
    fill_mask_tile(img, 0, 32, 32, 32)
    fill_rose_petal_tile(img, 32, 32, 32, 32)
    fill_amber_cluster_tile(img, 64, 32, 32, 32)
    fill_crimson_core_tile(img, 96, 32, 32, 32)
    # Bottom-left 64x64: crisp high-detail weapon atlas at (0, 64)
    paint_weapon_atlas(img, 0, 64, s=1)
    write_png_rgba(path, 128, 128, img)

def generate_weapon_128(path):
    img = make_canvas(128, 128, (30, 36, 44, 255))
    paint_weapon_atlas(img, 0, 0, s=2)
    write_png_rgba(path, 128, 128, img)

# --- UV Remapping Helpers (ONLY touches UVs and texture_width/texture_height!) ---
def remap_boss_face(fd):
    u, v = fd["uv"]
    su, sv = fd["uv_size"]
    u0 = min(u, u + su)
    if u0 < 64.0:
        return [u * 2.0, v * 2.0], [su * 2.0, sv * 2.0]
    else:
        return [u - 64.0, v + 64.0], [su, sv]

def scale2_face(fd):
    u, v = fd["uv"]
    su, sv = fd["uv_size"]
    return [u * 2.0, v * 2.0], [su * 2.0, sv * 2.0]

def assert_geo_shape_equal_and_uv_valid(orig, new, tw=128, th=128):
    obones = orig["minecraft:geometry"][0]["bones"]
    nbones = new["minecraft:geometry"][0]["bones"]
    assert len(obones) == len(nbones), "Bone count changed!"
    for ob, nb in zip(obones, nbones):
        assert ob["name"] == nb["name"], f"Bone name changed: {ob['name']} != {nb['name']}"
        assert ob.get("pivot") == nb.get("pivot"), f"Bone pivot changed on {ob['name']}"
        assert ob.get("rotation") == nb.get("rotation"), f"Bone rotation changed on {ob['name']}"
        ocubes = ob.get("cubes", [])
        ncubes = nb.get("cubes", [])
        assert len(ocubes) == len(ncubes), f"Cube count changed on {ob['name']}"
        for oc, nc in zip(ocubes, ncubes):
            assert oc.get("origin") == nc.get("origin"), f"Cube origin changed on {ob['name']}"
            assert oc.get("size") == nc.get("size"), f"Cube size changed on {ob['name']}"
            assert oc.get("pivot") == nc.get("pivot"), f"Cube pivot changed on {ob['name']}"
            assert oc.get("rotation") == nc.get("rotation"), f"Cube rotation changed on {ob['name']}"
            for face, fd in nc["uv"].items():
                u, v = fd["uv"]
                su, sv = fd["uv_size"]
                u0, u1 = min(u, u + su), max(u, u + su)
                v0, v1 = min(v, v + sv), max(v, v + sv)
                assert 0.0 <= u0 <= u1 <= tw + 1e-6, f"U out of bounds on {ob['name']}.{face}: {u0}..{u1}"
                assert 0.0 <= v0 <= v1 <= th + 1e-6, f"V out of bounds on {ob['name']}.{face}: {v0}..{v1}"

def process_geo(src_data, dst_path, face_mapper):
    orig = json.loads(json.dumps(src_data))
    geo_obj = src_data["minecraft:geometry"][0]
    geo_obj["description"]["texture_width"] = 128
    geo_obj["description"]["texture_height"] = 128
    for b in geo_obj["bones"]:
        for c in b.get("cubes", []):
            uv = c.get("uv")
            if isinstance(uv, dict):
                for face, fd in uv.items():
                    nuv, nsize = face_mapper(fd)
                    fd["uv"] = nuv
                    fd["uv_size"] = nsize
    assert_geo_shape_equal_and_uv_valid(orig, src_data, 128, 128)
    with open(dst_path, "w", encoding="utf-8") as f:
        json.dump(src_data, f, separators=(",", ":"))

def main():
    # 1. Generate 128x128 textures directly into src/main/resources
    boss_png = os.path.join(RES_ASSETS, "textures", "entity", "forgotten_swamp_wanderer.png")
    mask_png = os.path.join(RES_ASSETS, "textures", "item", "forgotten_crown_mask.png")
    weapon_png = os.path.join(RES_ASSETS, "textures", "item", "twin_bog_iron_fangs.png")
    generate_boss_128(boss_png)
    shutil.copy2(boss_png, mask_png)
    generate_weapon_128(weapon_png)
    print("Generated 128x128 PNGs:", boss_png, mask_png, weapon_png)

    # 2. Idempotent remap of geos using archive backups if available
    def load_base(rel_res, bak_name):
        bak_path = os.path.join(ARCHIVE_DIR, bak_name)
        dst_path = os.path.join(RES_ASSETS, rel_res)
        if os.path.exists(bak_path):
            return json.load(open(bak_path, "r", encoding="utf-8")), dst_path
        data = json.load(open(dst_path, "r", encoding="utf-8"))
        tw = data["minecraft:geometry"][0]["description"].get("texture_width", 64)
        th = data["minecraft:geometry"][0]["description"].get("texture_height", 64)
        return (data if (tw, th) != (128, 128) else None), dst_path

    boss_orig, boss_dst = load_base(os.path.join("geo", "entity", "forgotten_swamp_wanderer.geo.json"), "forgotten_swamp_wanderer.geo.json.bak_128x64")
    if boss_orig is not None:
        process_geo(boss_orig, boss_dst, remap_boss_face)
        print("Remapped:", boss_dst)

    mask_orig, mask_dst = load_base(os.path.join("geo", "item", "forgotten_crown_mask.geo.json"), "forgotten_crown_mask.geo.json.bak_128x64")
    if mask_orig is not None:
        process_geo(mask_orig, mask_dst, scale2_face)
        print("Remapped:", mask_dst)

    for fn, bak in (
        ("twin_bog_iron_fangs.geo.json", "twin_bog_iron_fangs.geo.json.bak_64x64"),
        ("twin_bog_iron_fangs_offhand.geo.json", "twin_bog_iron_fangs_offhand.geo.json.bak_64x64"),
    ):
        w_orig, w_dst = load_base(os.path.join("geo", "item", fn), bak)
        if w_orig is not None:
            process_geo(w_orig, w_dst, scale2_face)
            print("Remapped:", w_dst)

    print("ALL 128x128 TEXTURES & GEOS VALIDATED!")

if __name__ == "__main__":
    main()
