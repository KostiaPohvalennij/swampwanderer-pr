"""
Minecraft / Iron's Spellbooks 16x pixel-art generator for SwampWanderer's endgame Assassin armor:
  - Tier I:  blight_shroud_t1 ("Покрови Скверни") — dark mossy swamp cloth, wooden weeping mask,
             dark swamp-alloy plates, empty chest socket, subtle #2EC4B6 turquoise accents
  - Tier II: blight_shroud_t2 ("Пробуджені Покрови Скверни") — darker cursed obsidian-charcoal,
             wooden mask with glowing RED phylactery crystals AS THE EYES (no forehead crystal),
             bold glowing red chest phylactery & red pixel accents matching the 4 hotbar icons 1-to-1

Uses irons_spellbooks:geo/shadowwalker_armor.geo.json (96x96) so the armor blends seamlessly
with mid-game Shadow Assassin and Iron's Spellbooks armor sets.
"""

import io
import json
import os
import zipfile
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "swampwanderer")
ARMOR_DIR = os.path.join(ASSETS, "textures", "models", "armor")
ITEM_TEX_DIR = os.path.join(ASSETS, "textures", "item")
ITEM_MODEL_DIR = os.path.join(ASSETS, "models", "item")


def hex_rgba(h: str, a: int = 255) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def lerp_c(c1, c2, t: float):
    t = max(0.0, min(1.0, t))
    return (
        int(round(c1[0] + (c2[0] - c1[0]) * t)),
        int(round(c1[1] + (c2[1] - c1[1]) * t)),
        int(round(c1[2] + (c2[2] - c1[2]) * t)),
        int(round(c1[3] + (c2[3] - c1[3]) * t)),
    )


def sample_ramp(ramp: list[tuple[int, int, int, int]], v: float):
    v = max(0.0, min(1.0, v))
    scaled = v * (len(ramp) - 1)
    idx = min(len(ramp) - 2, int(scaled))
    return lerp_c(ramp[idx], ramp[idx + 1], scaled - idx)


def find_iss_jar() -> str:
    cp_path = os.path.join(ROOT, "scripts", "javac_classpath.txt")
    with open(cp_path, encoding="utf-8") as f:
        for line in f:
            p = line.strip()
            if "irons_spellbooks" in p.lower() and os.path.isfile(p):
                return p
    raise FileNotFoundError("irons_spellbooks JAR not found in scripts/javac_classpath.txt")


def is_purple_cloth(r: int, g: int, b: int) -> bool:
    return (r > g + 5 and b > g + 5) or (b > g + 10 and r >= g)


def remap_pixel(r: int, g: int, b: int, a: int, x: int, y: int, tier: int):
    if a == 0:
        return (0, 0, 0, 0)
    lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0

    # Inner dark shadow under hood
    if 16 <= x < 48 and 80 <= y < 96:
        return (8, 9, 10, a)

    if tier == 1:
        cloth_ramp = [
            hex_rgba("#0B120D"),
            hex_rgba("#132018"),
            hex_rgba("#1D3024"),
            hex_rgba("#294231"),
            hex_rgba("#385440"),
        ]
        metal_ramp = [
            hex_rgba("#0E1311"),
            hex_rgba("#1E2825"),
            hex_rgba("#33423D"),
            hex_rgba("#4E615B"),
            hex_rgba("#71857D"),
            hex_rgba("#9AA8A0"),
        ]
        root_ramp = [
            hex_rgba("#15100B"),
            hex_rgba("#2A2016"),
            hex_rgba("#403122"),
            hex_rgba("#57432F"),
        ]
        dark_under_ramp = [
            hex_rgba("#0C0F0D"),
            hex_rgba("#161B18"),
            hex_rgba("#222A25"),
            hex_rgba("#313B35"),
        ]
    else:
        cloth_ramp = [
            hex_rgba("#070A09"),
            hex_rgba("#101614"),
            hex_rgba("#18211F"),
            hex_rgba("#222C2A"),
            hex_rgba("#2E3A37"),
        ]
        metal_ramp = [
            hex_rgba("#0A0B0E"),
            hex_rgba("#171B21"),
            hex_rgba("#282F38"),
            hex_rgba("#3E4754"),
            hex_rgba("#5F6978"),
            hex_rgba("#8A94A3"),
        ]
        root_ramp = [
            hex_rgba("#110E0B"),
            hex_rgba("#221A14"),
            hex_rgba("#33281F"),
            hex_rgba("#47382C"),
        ]
        dark_under_ramp = [
            hex_rgba("#08090C"),
            hex_rgba("#111419"),
            hex_rgba("#1B2027"),
            hex_rgba("#282F38"),
        ]

    # Right shoulder layered pauldron [52..67, 0..29]
    if 52 <= x < 68 and 0 <= y < 30:
        if tier == 1 and (y % 5 == 0 or (x + y) % 7 == 0) and lum < 0.55:
            c = sample_ramp(root_ramp, min(1.0, lum * 1.45))
        else:
            c = sample_ramp(metal_ramp, min(1.0, lum * 1.05))
        return (c[0], c[1], c[2], a)

    # Hood [0..43, 0..15] & Shawl [52..95, 31..50]
    if (52 <= x < 96 and 31 <= y < 51) or (0 <= x < 44 and 0 <= y < 16):
        if is_purple_cloth(r, g, b):
            t = min(1.0, max(0.0, (lum - 0.08) / 0.36))
            c = sample_ramp(cloth_ramp, t)
            return (c[0], c[1], c[2], a)
        c = sample_ramp(metal_ramp, min(1.0, lum * 0.95))
        return (c[0], c[1], c[2], a)

    # Purple cloth elsewhere (waist sash, hip drape)
    if is_purple_cloth(r, g, b):
        t = min(1.0, max(0.0, (lum - 0.08) / 0.36))
        c = sample_ramp(cloth_ramp, t)
        return (c[0], c[1], c[2], a)

    # Sleeves & trousers [0..16, 16..96]
    if 0 <= x < 16 and 16 <= y < 96:
        if lum > 0.38:
            c = sample_ramp(metal_ramp, min(1.0, lum * 0.95))
        else:
            t = min(1.0, max(0.0, (lum - 0.05) / 0.30))
            c = sample_ramp(dark_under_ramp, t)
            if tier == 1 and (y % 6 == 2) and (4 <= x < 12):
                c = lerp_c(c, sample_ramp(root_ramp, 0.55), 0.55)
        return (c[0], c[1], c[2], a)

    c = sample_ramp(metal_ramp, min(1.0, lum * 1.0))
    return (c[0], c[1], c[2], a)


def paint_mask(px, glow_px, tier: int):
    """
    Paints the cursed mossy wooden mask on armorHead cube 0 front [56..63, 88..95]:
      - Opens 2 corner pixels of hood front arch (9, 11) and (14, 11) so full 2x2 (4px) eyes at y=91..92 are 100% visible!
      - Both tiers get expressive 4-pixel (2x2) blood-red eyes with weeping crimson blood-streaks
        (matching the boss mask), with Tier II's eyes glowing as faceted red Phylactery crystals (no forehead crystal).
    """
    bark_dk = hex_rgba("#1A140F") if tier == 1 else hex_rgba("#15110E")
    bark_md = hex_rgba("#2D2218") if tier == 1 else hex_rgba("#241C16")
    bark_lt = hex_rgba("#3E3123") if tier == 1 else hex_rgba("#342920")
    moss_dk = hex_rgba("#243A1A") if tier == 1 else hex_rgba("#1C2C16")
    moss_lt = hex_rgba("#335224") if tier == 1 else hex_rgba("#273D1E")
    socket_blk = hex_rgba("#090706")

    # Open the 2 inner arch corners of the hood front [8..15, 8..15] so 4px (2x2) eyes at y=91..92 are never clipped!
    px[9, 11] = (0, 0, 0, 0)
    px[14, 11] = (0, 0, 0, 0)

    for y in range(88, 96):
        for x in range(56, 64):
            px[x, y] = (0, 0, 0, 0)

    # Clean 6x8 wooden mask [57..62, 88..95]
    for y in range(88, 96):
        for x in range(57, 63):
            if y == 95 and x in (57, 62):
                continue
            if x in (57, 62):
                c = bark_dk
            elif x in (59, 60):
                c = bark_lt if (y % 3 != 0) else bark_md
            else:
                c = bark_md
            px[x, y] = c

    # Moss flecks on mask edges
    for mx, my, mc in [(57, 89, moss_dk), (62, 89, moss_lt), (59, 95, moss_dk), (61, 94, moss_dk)]:
        px[mx, my] = mc

    # Dark furrowed brow at y=90 (clean forehead above — NO forehead crystal!)
    for bx in (57, 58, 61, 62):
        px[bx, 90] = socket_blk

    if tier == 1:
        # Expressive 4-pixel (2x2) blood-red eyes [57..58, 91..92] & [61..62, 91..92] + crimson blood-tears!
        px[57, 91] = hex_rgba("#C81420")
        px[58, 91] = hex_rgba("#FF3B46")
        px[57, 92] = hex_rgba("#9E0E18")
        px[58, 92] = hex_rgba("#D91824")
        px[61, 91] = hex_rgba("#FF3B46")
        px[62, 91] = hex_rgba("#C81420")
        px[61, 92] = hex_rgba("#D91824")
        px[62, 92] = hex_rgba("#9E0E18")
        # Weeping blood streaks running down from both eyes (matching boss mask!)
        px[58, 93] = hex_rgba("#B0121C")
        px[58, 94] = hex_rgba("#820C14")
        px[58, 95] = hex_rgba("#5C080E")
        px[61, 93] = hex_rgba("#B0121C")
        px[61, 94] = hex_rgba("#820C14")
        px[61, 95] = hex_rgba("#5C080E")
    else:
        # Tier II: 4-pixel (2x2) glowing RED Phylactery crystal eyes + weeping crimson blood-streaks!
        c_core = hex_rgba("#FFE6E8")
        c_hi = hex_rgba("#FF2434")
        c_mid = hex_rgba("#D11222")
        c_dk = hex_rgba("#8C0A16")
        # Left 4px crystal eye
        px[57, 91] = c_hi
        px[58, 91] = c_core
        px[57, 92] = c_dk
        px[58, 92] = c_mid
        # Right 4px crystal eye
        px[61, 91] = c_core
        px[62, 91] = c_hi
        px[61, 92] = c_mid
        px[62, 92] = c_dk
        # Weeping crimson blood-streaks beneath both crystal eyes
        px[58, 93] = hex_rgba("#C41420")
        px[58, 94] = hex_rgba("#8E0D16")
        px[58, 95] = hex_rgba("#60080F")
        px[61, 93] = hex_rgba("#C41420")
        px[61, 94] = hex_rgba("#8E0D16")
        px[61, 95] = hex_rgba("#60080F")

        if glow_px is not None:
            for gx, gy, gc in [
                (57, 91, c_hi), (58, 91, c_core), (57, 92, c_mid), (58, 92, c_hi),
                (61, 91, c_core), (62, 91, c_hi), (61, 92, c_hi), (62, 92, c_mid),
                (58, 93, hex_rgba("#A8101A", 190)), (61, 93, hex_rgba("#A8101A", 190)),
            ]:
                glow_px[gx, gy] = gc


def paint_armor_accents(px, glow_px, tier: int):
    """Paints clean Minecraft-style accents matching both approved concepts 1-to-1."""
    tox_hi = hex_rgba("#4AE3D4")
    tox_mid = hex_rgba("#2EC4B6")
    tox_dk = hex_rgba("#1A7A72")

    phy_core = hex_rgba("#FFF0F2")
    phy_hi = hex_rgba("#FF2A38")
    phy_mid = hex_rgba("#D11424")
    phy_dk = hex_rgba("#7A0A14")

    if tier == 1:
        # Tier I: Empty dark socket on chest front [32..34, 26..28] + subtle #2EC4B6 turquoise accents
        for x in range(32, 35):
            for y in range(26, 29):
                px[x, y] = hex_rgba("#090C0B") if (x == 33 and y == 27) else hex_rgba("#4A5D56")
        t1_accents = [
            # Chest & belt subtle turquoise glints
            (31, 27, tox_dk), (35, 27, tox_dk), (33, 29, tox_mid),
            # Hip tasset turquoise trim (matching Tier I concept!)
            (65, 59, tox_mid), (66, 60, tox_hi), (70, 59, tox_mid), (71, 60, tox_hi),
            # Boot cuff turquoise glints (matching Tier I concept!)
            (22, 62, tox_mid), (23, 62, tox_hi), (24, 62, tox_mid),
            (18, 62, tox_dk),
        ]
        for ax, ay, ac in t1_accents:
            if px[ax, ay][3] > 0:
                px[ax, ay] = ac
    else:
        # Tier II: Bold glowing RED Lich Phylactery + crisp red pixel accents matching Tier II concept 1-to-1!
        t2_glow_pts = [
            # 1) Bold 2x4 glowing RED Lich Phylactery DEAD CENTER on shawl front [64..65, 43..46]
            (64, 43, phy_hi), (65, 43, phy_mid),
            (64, 44, phy_core), (65, 44, phy_hi),
            (64, 45, phy_hi), (65, 45, phy_mid),
            (64, 46, phy_dk), (65, 46, phy_dk),
            # Shawl back matching crystal [87..88, 43..46]
            (87, 43, phy_mid), (88, 43, phy_hi),
            (87, 44, phy_hi), (88, 44, phy_core),
            (87, 45, phy_mid), (88, 45, phy_hi),
            # Shawl right-chest brooch [51..54, 35..37] red crystal pin
            (52, 36, phy_core), (53, 36, phy_hi),
            # 2) Chestplate front underneath shawl [32..34, 26..29]
            (33, 26, phy_hi),
            (32, 27, phy_hi), (33, 27, phy_core), (34, 27, phy_hi),
            (32, 28, phy_mid), (33, 28, phy_hi), (34, 28, phy_mid),
            (33, 29, phy_dk),
            # 3) Right shoulder ribbed pauldron FRONT & TOP red crystal glints!
            (59, 8, phy_core), (59, 9, phy_hi),
            (59, 18, phy_core), (59, 19, phy_hi),
            (59, 28, phy_hi),
            (54, 4, phy_hi), (55, 4, phy_core),
            (58, 12, phy_hi), (59, 12, phy_core), (54, 12, phy_mid),
            # 4) Waist belt bright red buckle
            (32, 43, phy_hi), (33, 43, phy_core), (34, 43, phy_hi),
            (43, 57, phy_hi), (44, 57, phy_core),
            # 5) Hip tasset bright 2x2 red gems [65..69, 59..66]
            (66, 60, phy_core), (67, 60, phy_hi), (66, 61, phy_mid), (67, 61, phy_hi),
            # 6) Boots bold vertical red-white shin runes [21..25, 61..64]
            (22, 61, phy_mid), (23, 61, phy_hi),
            (22, 62, phy_hi), (23, 62, phy_core), (24, 62, phy_mid),
            (22, 63, phy_mid), (23, 63, phy_hi),
            (18, 62, phy_hi), (18, 63, phy_core),
        ]
        for vx, vy, vc in t2_glow_pts:
            if px[vx, vy][3] > 0:
                px[vx, vy] = vc
                if glow_px is not None:
                    glow_px[vx, vy] = vc


def build_geckolib_textures(iss_jar: str):
    with zipfile.ZipFile(iss_jar) as z:
        base_img = Image.open(io.BytesIO(z.read("assets/irons_spellbooks/textures/models/armor/shadowwalker.png"))).convert("RGBA")
    w, h = base_img.size
    assert (w, h) == (96, 96)
    base_px = base_img.load()
    os.makedirs(ARMOR_DIR, exist_ok=True)
    out = {}

    for tier in (1, 2):
        img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        px = img.load()
        glow = Image.new("RGBA", (w, h), (0, 0, 0, 0)) if tier == 2 else None
        gpx = glow.load() if glow is not None else None

        for y in range(h):
            for x in range(w):
                r, g, b, a = base_px[x, y]
                px[x, y] = remap_pixel(r, g, b, a, x, y, tier)

        paint_mask(px, gpx, tier)
        paint_armor_accents(px, gpx, tier)

        img.save(os.path.join(ARMOR_DIR, f"blight_shroud_t{tier}.png"), "PNG")
        out[f"t{tier}"] = img
        if glow is not None:
            glow.save(os.path.join(ARMOR_DIR, f"blight_shroud_t{tier}_glowmask.png"), "PNG")
            out[f"t{tier}_glow"] = glow

    # Vanilla 64x32 fallback layers
    for tier in (1, 2):
        cloth = hex_rgba("#1D3024") if tier == 1 else hex_rgba("#141C1A")
        iron = hex_rgba("#33423D") if tier == 1 else hex_rgba("#282F38")
        accent = hex_rgba("#2EC4B6") if tier == 1 else hex_rgba("#FF2434")
        for layer_idx in (1, 2):
            fb = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
            fpx = fb.load()
            for y in range(32):
                for x in range(64):
                    if (y < 16 and x < 32) or (y >= 16 and x < 56):
                        fpx[x, y] = cloth if y < 16 else iron
            if layer_idx == 1:
                fpx[23, 24] = accent
                fpx[24, 24] = hex_rgba("#FFF0F2") if tier == 2 else accent
            fb.save(os.path.join(ARMOR_DIR, f"blight_shroud_t{tier}_layer_{layer_idx}.png"), "PNG")

    return out


def build_icons_and_models(iss_jar: str):
    """Generates crisp 16x16 Iron's Spellbooks-style icons matching both approved Minecraft concepts 1-to-1."""
    os.makedirs(ITEM_TEX_DIR, exist_ok=True)
    os.makedirs(ITEM_MODEL_DIR, exist_ok=True)

    with zipfile.ZipFile(iss_jar) as z:
        base_icons = {
            part: Image.open(io.BytesIO(z.read(f"assets/irons_spellbooks/textures/item/shadowwalker_{part}.png"))).convert("RGBA")
            for part in ("helmet", "chestplate", "leggings", "boots")
        }

    icons = {}
    for tier in (1, 2):
        cloth_ramp = (
            [hex_rgba("#0B120D"), hex_rgba("#16251B"), hex_rgba("#23392A"), hex_rgba("#34503B")]
            if tier == 1
            else [hex_rgba("#070A09"), hex_rgba("#111716"), hex_rgba("#1B2422"), hex_rgba("#283431")]
        )
        metal_ramp = (
            [hex_rgba("#0E1311"), hex_rgba("#222F2B"), hex_rgba("#3C4F48"), hex_rgba("#5E736B"), hex_rgba("#8DA097")]
            if tier == 1
            else [hex_rgba("#0A0B0E"), hex_rgba("#1A1F26"), hex_rgba("#323A45"), hex_rgba("#545E6C"), hex_rgba("#8892A0")]
        )
        root_c = hex_rgba("#3D2E20")
        tox_c = hex_rgba("#2EC4B6")
        phy_core = hex_rgba("#FFF0F2")
        phy_hi = hex_rgba("#FF2434")
        phy_mid = hex_rgba("#C41222")

        for part, base_ic in base_icons.items():
            ic = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
            bpx = base_ic.load()
            ipx = ic.load()
            for y in range(16):
                for x in range(16):
                    r, g, b, a = bpx[x, y]
                    if a == 0:
                        continue
                    lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                    if is_purple_cloth(r, g, b):
                        c = sample_ramp(cloth_ramp, min(1.0, max(0.0, (lum - 0.06) / 0.35)))
                    else:
                        c = sample_ramp(metal_ramp, min(1.0, lum * 1.05))
                    ipx[x, y] = (c[0], c[1], c[2], a)

            if part == "helmet":
                # Wooden mask [5..11, 7..13] — NO forehead crystal on Tier II; crystals ARE the eyes!
                for y in range(7, 14):
                    for x in range(5, 12):
                        if ipx[x, y][3] > 0:
                            ipx[x, y] = hex_rgba("#261D15") if x in (5, 11) else hex_rgba("#3B2E21")
                for bx in (6, 7, 9, 10):
                    ipx[bx, 8] = hex_rgba("#090706")
                if tier == 1:
                    ipx[6, 9] = hex_rgba("#B8141E")
                    ipx[7, 9] = hex_rgba("#FF424C")
                    ipx[9, 9] = hex_rgba("#FF424C")
                    ipx[10, 9] = hex_rgba("#B8141E")
                    ipx[6, 10] = hex_rgba("#090706")
                    ipx[10, 10] = hex_rgba("#090706")
                    ipx[7, 10] = hex_rgba("#7A0D14")
                    ipx[9, 10] = hex_rgba("#7A0D14")
                    ipx[5, 5] = hex_rgba("#315024")
                    ipx[11, 6] = hex_rgba("#29441E")
                else:
                    # Tier II: Faceted glowing RED phylactery crystals AS THE TWO EYES (no forehead crystal!)
                    ipx[6, 9] = phy_hi
                    ipx[7, 9] = phy_core
                    ipx[6, 10] = phy_mid
                    ipx[7, 10] = phy_hi
                    ipx[9, 9] = phy_core
                    ipx[10, 9] = phy_hi
                    ipx[9, 10] = phy_hi
                    ipx[10, 10] = phy_mid
                    ipx[7, 11] = hex_rgba("#6E0A12")
                    ipx[9, 11] = hex_rgba("#6E0A12")

            elif part == "chestplate":
                if tier == 1:
                    for rx, ry in [(3, 3), (4, 4), (3, 5)]:
                        if ipx[rx, ry][3] > 0:
                            ipx[rx, ry] = root_c
                    ipx[8, 10] = hex_rgba("#090C0B")
                    ipx[8, 11] = hex_rgba("#121A17")
                    ipx[7, 10] = hex_rgba("#4A5E56")
                    ipx[9, 10] = hex_rgba("#4A5E56")
                    ipx[8, 9] = hex_rgba("#4A5E56")
                    ipx[8, 12] = tox_c
                else:
                    ipx[8, 10] = phy_core
                    ipx[8, 9] = phy_hi
                    ipx[7, 10] = phy_hi
                    ipx[9, 10] = phy_hi
                    ipx[8, 11] = phy_mid
                    ipx[8, 12] = hex_rgba("#7A0A14")
                    ipx[4, 3] = phy_hi

            elif part == "leggings":
                if tier == 1:
                    ipx[7, 5] = tox_c
                    ipx[8, 5] = tox_c
                    ipx[5, 8] = tox_c
                    ipx[10, 8] = tox_c
                else:
                    ipx[7, 5] = phy_hi
                    ipx[8, 5] = phy_core
                    ipx[5, 9] = phy_hi
                    ipx[10, 9] = phy_hi

            elif part == "boots":
                if tier == 1:
                    ipx[5, 8] = root_c
                    ipx[11, 8] = root_c
                    ipx[5, 10] = tox_c
                    ipx[11, 10] = tox_c
                else:
                    ipx[5, 9] = phy_hi
                    ipx[11, 9] = phy_hi
                    ipx[5, 10] = phy_core
                    ipx[11, 10] = phy_core

            name = f"blight_shroud_t{tier}_{part}"
            ic.save(os.path.join(ITEM_TEX_DIR, f"{name}.png"), "PNG")
            icons[name] = ic
            model_json = {
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"swampwanderer:item/{name}"},
            }
            with open(os.path.join(ITEM_MODEL_DIR, f"{name}.json"), "w", encoding="utf-8", newline="\n") as f:
                json.dump(model_json, f, indent=2)
                f.write("\n")

    return icons


def main():
    iss_jar = find_iss_jar()
    armor_imgs = build_geckolib_textures(iss_jar)
    icon_imgs = build_icons_and_models(iss_jar)

    scratch = r"C:\Users\Max\.gemini\antigravity\brain\174a5edf-5002-4064-a7dc-28104a294a46\scratch"
    os.makedirs(scratch, exist_ok=True)
    ic_sheet = Image.new("RGBA", (4 * 64 + 50, 2 * 64 + 30), (24, 26, 32, 255))
    for r_idx, tier in enumerate((1, 2)):
        for c_idx, part in enumerate(("helmet", "chestplate", "leggings", "boots")):
            im = icon_imgs[f"blight_shroud_t{tier}_{part}"].resize((64, 64), Image.NEAREST)
            ic_sheet.paste(im, (10 + c_idx * 74, 10 + r_idx * 74), im)
    ic_sheet.save(os.path.join(scratch, "blight_shroud_mc_icons_final.png"), "PNG")
    print("Generated final Minecraft-style Blight Shroud Tier I & II textures (96x96 + glowmask) and 8 icons (16x16).")


if __name__ == "__main__":
    main()
