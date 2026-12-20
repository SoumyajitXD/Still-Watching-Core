"""Render all eight Archive chapter boards offline. Requires Pillow.

Usage: python tools/preview_layout.py OUTPUT_DIRECTORY
Copyright 2026 SoumyajitXD
SPDX-License-Identifier: Apache-2.0
"""
import argparse
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from audit_layout import PROJECT, ROOT, board_bounds, chapter_groups, edges, point, radius, source

COLORS = [
    (221, 163, 108), (178, 165, 226), (168, 206, 151), (173, 185, 224),
    (229, 155, 99), (228, 125, 111), (218, 203, 135), (208, 169, 224),
]
PARCHMENT = (224, 215, 198)
MUTED = (165, 156, 144)
ASSETS = PROJECT / "src/main/resources/assets/stillwatchingcore"
WIDTH = 1600
HEIGHT = 1010


def fonts():
    system = Path("C:/Windows/Fonts")
    if (system / "arial.ttf").is_file():
        return (ImageFont.truetype(str(system / "arialbd.ttf"), 42),
                ImageFont.truetype(str(system / "arial.ttf"), 17),
                ImageFont.truetype(str(system / "arialbd.ttf"), 14))
    return (ImageFont.load_default(size=36), ImageFont.load_default(size=17), ImageFont.load_default(size=14))


def render(chapter, quests, lookup, chapter_order, output, font):
    order = chapter["order_index"]
    accent = COLORS[order]
    heading, body, label = font
    image = Image.new("RGB", (WIDTH, HEIGHT), (14, 14, 17))
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, WIDTH, 10), fill=accent)
    draw.text((46, 29), chapter["title"], font=heading, fill=PARCHMENT)
    draw.text((48, 87), chapter["subtitle"], font=body, fill=MUTED)
    draw.text((1554, 51), "OFFLINE ARCHIVE PREVIEW", font=label, fill=accent, anchor="rt")
    draw.line((46, 120, 1554, 120), fill=(65, 62, 68))

    left, top, right, bottom = board_bounds(quests)
    zoom = min(1030 / (right-left), 766 / (bottom-top))
    width, height = int(zoom * (right-left)), int(zoom * (bottom-top))
    x0,y0 = 44 + (1030-width)//2, 143 + (766-height)//2
    texture = chapter["motif_texture"].split(":", 1)[1]
    with Image.open(ASSETS / texture) as background:
        image.paste(background.resize((width,height), Image.Resampling.BILINEAR), (x0,y0))

    positions = {q["id"]: (x0 + (point(q)[0]-left)*zoom, y0 + (point(q)[1]-top)*zoom) for q in quests}
    for a, b in edges(quests):
        x1,y1=positions[a]
        x2,y2=positions[b]
        main = not lookup[a].get("optional") and not lookup[b].get("optional")
        color = accent if main else (116, 111, 122)
        draw.line((x1,y1,x2,y2), fill=color, width=3 if main else 2)
        mx,my = x1 + (x2-x1)*.68, y1 + (y2-y1)*.68
        dx,dy = (x2-x1), (y2-y1)
        norm = math.hypot(dx,dy)
        ux,uy = dx/norm,dy/norm
        draw.polygon([(mx+ux*5,my+uy*5),(mx-ux*4-uy*4,my-uy*4+ux*4),(mx-ux*4+uy*4,my-uy*4-ux*4)], fill=color)

    draw.text((1102, 135), "QUESTS", font=label, fill=accent)
    draw.text((1550, 135), "PREREQUISITES FROM", font=label, fill=MUTED, anchor="rt")
    for i, q in enumerate(sorted(quests, key=lambda quest:(point(quest),quest["id"])), 1):
        x,y = positions[q["id"]]
        r = radius(q)*zoom
        milestone = q.get("major_milestone")
        optional = q.get("optional")
        external = sorted({chapter_order[lookup[dep]["chapter"]] + 1 for dep in q["dependencies"]
                           if lookup[dep]["chapter"] != q["chapter"]})
        fill = (26,25,32) if optional else (39,36,39)
        outline = accent if milestone else (171,159,152)
        draw.rounded_rectangle((x-r,y-r,x+r,y+r), radius=4, fill=fill, outline=outline, width=3 if milestone else 2)
        if external:
            draw.rectangle((x-r,y+r-6,x-r+6,y+r), fill=accent)
        draw.text((x,y+.5), str(i), font=label, fill=PARCHMENT, anchor="mm")

        row = 164 + 24*(i-1)
        number = f"{i:02d}"
        draw.text((1102, row), number, fill=accent if milestone else MUTED, font=label)
        draw.text((1135, row-2), q["title"], fill=MUTED if optional else PARCHMENT, font=body)
        if external:
            draw.text((1550,row), "Ch " + ", ".join(map(str,external)), fill=accent, font=label, anchor="rt")
        draw.line((1102,row+18,1552,row+18), fill=(37,35,42))
    draw.line((46, 943, 1554, 943), fill=(65, 62, 68))
    draw.text((46, 962), "Bold borders mark milestones. Dimmed entries are optional. A corner mark links to another chapter.",
              fill=MUTED, font=body)
    draw.text((1552, 962), f"{order + 1} / 8", fill=accent, font=label, anchor="rt")
    image.save(output / f"{order+1:02}-{chapter['id'].split(':',1)[1]}.png", optimize=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("output", type=Path)
    options = parser.parse_args()
    options.output.mkdir(parents=True, exist_ok=True)
    quests = source()
    lookup = {q["id"]:q for q in quests}
    by_chapter = chapter_groups(quests)
    chapters = [json.loads(path.read_text(encoding="utf8")) for path in (ROOT/"chapters").glob("*.json")]
    chapter_order = {q["id"]:q["order_index"] for q in chapters}
    font = fonts()
    for chapter in chapters:
        render(chapter, by_chapter[chapter["id"]], lookup, chapter_order, options.output, font)


if __name__ == "__main__":
    main()
