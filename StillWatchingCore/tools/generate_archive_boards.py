"""Generate original chapter board textures. Requires Pillow.

Copyright 2026 SoumyajitXD
SPDX-License-Identifier: Apache-2.0
"""
import random
from math import exp, hypot, sin
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

WIDTH = 256
HEIGHT = 144
PALETTES = [
    ((77, 52, 38), (125, 77, 43)),    # Lantern-lit woodland
    ((44, 48, 73), (78, 76, 126)),    # Amethyst shafts
    ((44, 64, 53), (89, 113, 79)),    # Weathered survey map
    ((60, 58, 70), (99, 99, 128)),    # Nighttime fortifications
    ((73, 51, 38), (133, 70, 38)),    # Basalt landing
    ((81, 40, 48), (151, 53, 52)),    # Nether fortress and lava
    ((59, 58, 46), (119, 109, 67)),   # End islands
    ((63, 49, 68), (99, 72, 111)),    # Archive reliquary
]
DESTINATION = Path(__file__).resolve().parents[1] / "src/main/resources/assets/stillwatchingcore/textures/backgrounds"


def scale(color, intensity):
    return tuple(int(channel * intensity) for channel in color)


def forest(draw, rng, ground, glow):
    for x in range(-8, WIDTH + 14, 18):
        y = rng.randint(82, 136)
        height = rng.randint(28, 73)
        draw.line((x, y - height, x, HEIGHT), width=3, fill=ground)
        for side in (-1, 1):
            draw.line((x, y - height + 12, x + side * 10, y - height + 3), width=2, fill=ground)
    draw.polygon([(146, 105), (172, 85), (203, 103), (203, 134), (144, 134)], fill=ground)
    draw.rectangle((172, 111, 181, 124), fill=glow)


def shafts(draw, rng, ground, glow):
    for origin in (-8, 195):
        draw.polygon([(origin, 0), (origin + 52, 0), (origin + 31, 57),
                      (origin + 63, 79), (origin + 38, 144), (origin, 144)], fill=ground)
        for x in range(origin + 9, origin + 54, 7):
            y = rng.randint(105, 143)
            draw.polygon([(x - 3, y + 12), (x + 3, y - 13), (x + 7, y + 4), (x + 4, y + 12)], fill=glow)


def survey(draw, rng, ground, glow):
    for x in range(2, WIDTH, 20):
        draw.line((x, 0, x, HEIGHT), fill=ground)
    for y in range(8, HEIGHT, 20):
        draw.line((0, y, WIDTH, y), fill=ground)
    for ring in range(5):
        points = [(x, 42 + sin(x / 18 + ring * .31) * 12 + ring * 13) for x in range(0, WIDTH + 1, 3)]
        draw.line(points, fill=glow if ring == 4 else ground)
    draw.line((193, 111, 209, 111, 209, 128), fill=glow)


def walls(draw, rng, ground, glow):
    draw.rectangle((0, 108, WIDTH, HEIGHT), fill=ground)
    for x in (34, 115, 193):
        height = rng.randint(55, 85)
        draw.rectangle((x, height, x + 27, HEIGHT), fill=ground)
        for rx in range(x, x + 28, 9):
            draw.rectangle((rx, height - 7, rx + 5, height), fill=ground)
        draw.rectangle((x + 12, height + 19, x + 14, height + 24), fill=glow)


def basalt(draw, rng, ground, glow):
    for y in (24, 94):
        for x in range(-2, WIDTH, 11):
            length = rng.randint(15, 45)
            top = 0 if y == 24 else HEIGHT - length
            draw.rectangle((x, top, x + 7, top + length), fill=ground)
    for left in (87, 138):
        draw.rectangle((left, 48, left + 5, 115), fill=glow)
    draw.line((87, 48, 143, 48), fill=glow, width=4)


def fortress(draw, rng, ground, glow):
    for x, y in ((0, 84), (45, 76), (100, 92), (166, 65), (217, 76)):
        draw.rectangle((x, y, x + 40, HEIGHT), fill=ground)
        for left in range(x + 1, x + 37, 8):
            draw.rectangle((left, y - 5, left + 4, y), fill=ground)
    for x, y in ((52, 95), (84, 114), (176, 86), (221, 92)):
        draw.line((x, y, x - 5, y + 16, x - 5, HEIGHT), fill=glow, width=2)


def islands(draw, rng, ground, glow):
    for x, y, w in ((0, 42, 53), (61, 100, 65), (154, 55, 42), (195, 117, 79)):
        draw.polygon([(x, y), (x + w, y), (x + w - 12, y + 17),
                      (x + w // 3, y + 29), (x + 6, y + 13)], fill=ground)
        draw.line((x, y, x + w, y), fill=glow)
        draw.line((x + w - 20, y, x + w - 20, y - 14), fill=ground, width=5)


def reliquary(draw, rng, ground, glow):
    for x in range(20, WIDTH - 10, 32):
        draw.line((x, 126, x, 49, x + 13, 29, x + 26, 49, x + 26, 126), fill=ground, width=2)
    draw.rectangle((12, 126, WIDTH - 13, 130), fill=ground)
    draw.polygon([(128, 27), (142, 47), (128, 67), (114, 47)], outline=glow, width=2)
    draw.line((128, 28, 128, 8), fill=glow)


MOTIFS = (forest, shafts, survey, walls, basalt, fortress, islands, reliquary)


def generate(index):
    base, accent = PALETTES[index]
    rng = random.Random(17020 + index)
    image = Image.new("RGB", (WIDTH, HEIGHT))
    pixels = image.load()
    for y in range(HEIGHT):
        for x in range(WIDTH):
            norm_x = x / WIDTH
            norm_y = y / HEIGHT
            vignette = min(1.0, hypot((norm_x - .5) * 1.1, (norm_y - .42) * 1.5))
            fog = exp(-((norm_y - .47 - sin(norm_x * 7) * .11) / .25) ** 2)
            light = .20 + fog * .21 + (1 - vignette) * .24 + rng.random() * .04
            pixels[x, y] = scale(base, light)
    art = Image.new("RGBA", image.size)
    draw = ImageDraw.Draw(art)
    MOTIFS[index](draw, rng, (*scale(base, .22), 115), (*scale(accent, .69), 128))
    art = art.filter(ImageFilter.GaussianBlur(.55))
    image.paste(art, (0, 0), art)
    ImageDraw.Draw(image).rectangle((1, 1, WIDTH - 2, HEIGHT - 2), outline=scale(accent, .51))
    return image


if __name__ == "__main__":
    for i in range(len(MOTIFS)):
        generate(i).save(DESTINATION / f"archive_{i + 1:02}.png", optimize=True)
