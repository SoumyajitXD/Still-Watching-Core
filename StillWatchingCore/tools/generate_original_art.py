"""Generate original, text-free pixel art. Reads old PNG dimensions, never pixels.

Requires Pillow. Output is deterministic and uses no third-party source images,
fonts, extracted game files, or network resources.
"""
from pathlib import Path
import hashlib
import math
import random
from PIL import Image, ImageDraw

ROOT = (Path(__file__).resolve().parents[1] / 'src/main/resources/assets/stillwatchingcore/textures').resolve()
assert ROOT.name == 'textures' and ROOT.parent.name == 'stillwatchingcore'

PALETTES = [((19, 23, 23, 255), (41, 55, 48, 255), (83, 96, 75, 255)),
            ((21, 26, 25, 255), (45, 62, 53, 255), (94, 103, 75, 255)),
            ((30, 19, 20, 255), (66, 36, 31, 255), (116, 61, 38, 255)),
            ((19, 19, 29, 255), (42, 36, 55, 255), (86, 75, 98, 255))]

def scene(index, size):
    w, h = size
    # Draw at a small fixed resolution and enlarge with nearest-neighbour pixels.
    cw, ch = max(32, min(160, w)), max(24, min(90, h))
    bg, far, near = PALETTES[index]
    im = Image.new('RGBA', (cw, ch), bg)
    d = ImageDraw.Draw(im)
    if index in (0, 1):
        d.ellipse((cw*3//4, ch//10, cw*3//4+ch//5, ch//10+ch//5), fill=(120, 122, 100, 255))
        d.polygon([(0,ch*3//4),(cw//4,ch//2),(cw//2,ch*3//4),(cw*3//4,ch//2),(cw,ch*3//4),(cw,ch),(0,ch)], fill=far)
        for x in range(0, cw, max(6,cw//14)):
            y=ch*2//3 + (x*7 % max(1,ch//10))
            d.rectangle((x,y,x+1,ch), fill=near)
            d.polygon([(x-3,y+2),(x+1,y-ch//4),(x+5,y+2)], fill=near)
        bx, by = cw//2, ch*2//3
        d.rectangle((bx,by,bx+cw//9,by+ch//7),fill=(26,30,27,255))
        d.polygon([(bx-2,by),(bx+cw//18,by-ch//8),(bx+cw//9+2,by)],fill=(26,30,27,255))
        d.rectangle((bx+cw//18,by+2,bx+cw//18+2,by+4),fill=(130,105,62,255))
    elif index == 2:
        d.polygon([(0,ch*3//4),(cw//4,ch//2),(cw//2,ch*3//4),(cw*3//4,ch*2//3),(cw,ch//2),(cw,ch),(0,ch)], fill=far)
        d.rectangle((cw//3,ch//2,cw*3//4,ch*3//4),fill=near)
        for x in (cw//3,cw//2,cw*2//3):
            d.rectangle((x,ch//3,x+cw//18,ch*3//4),fill=near)
        d.line([(0,ch*9//10),(cw//4,ch*4//5),(cw//2,ch*9//10),(cw,ch*4//5)],fill=(139,65,36,255),width=2)
    else:
        for x,y in ((cw//8,ch//2),(cw//2,ch*3//4),(cw*3//4,ch//3)):
            d.polygon([(x,y),(x+cw//5,y),(x+cw//7,y+ch//8),(x+cw//15,y+ch//6)],fill=far)
        d.rectangle((cw*4//5,ch//5,cw*4//5+3,ch*2//3),fill=near)
        for x in range(3,cw,13):
            d.point((x,(x*11)%max(1,ch//2)),fill=near)
    return im.resize((w,h),Image.Resampling.NEAREST)

def icon(name, size):
    # Abstract, original emblems: deterministic variations of compass / archive seals.
    seed=int.from_bytes(hashlib.sha256(name.encode()).digest()[:4], 'big')
    rng=random.Random(seed)
    im=Image.new('RGBA',(32,32),(0,0,0,0)); d=ImageDraw.Draw(im)
    accent=(130+rng.randrange(40), 85+rng.randrange(35), 58+rng.randrange(28),255)
    d.polygon([(16,2),(29,9),(29,22),(16,30),(3,22),(3,9)], fill=(29,30,28,255), outline=accent)
    d.polygon([(16,6),(25,16),(16,26),(7,16)], outline=(194,174,128,255))
    d.line([(16,9),(16,23)],fill=accent,width=2)
    if seed & 1: d.line([(10,16),(22,16)],fill=accent,width=2)
    else: d.polygon([(11,19),(16,11),(21,19)],outline=accent)
    return im.resize(size,Image.Resampling.NEAREST)

def main():
    count=0
    for sub in ('backgrounds','chapters','quests'):
        directory=ROOT/sub
        for path in sorted(directory.glob('*.png')):
            assert path.resolve().parent == directory.resolve()
            with Image.open(path) as old: size=old.size
            if sub == 'backgrounds':
                i=int(path.name[3:4])-1
                image=scene(i,size)
            elif sub == 'chapters':
                image=icon('chapter-'+path.stem,size)
            else: image=icon(path.stem,size)
            image.save(path,format='PNG',optimize=True)
            count+=1
    manifest = ROOT.parents[5] / 'ASSET-PROVENANCE.md'
    lines = [
        '# Asset provenance', '',
        'The following PNGs were generated for this project by `tools/generate_original_art.py`.',
        'The generator uses primitive geometry and deterministic pseudo-random choices; it reads',
        'only the dimensions of previous files and does not read image pixels, fonts, game files,',
        'web images, or downloaded artwork. These new files supersede all 56 legacy migrated PNGs.',
        'They are project-generated artwork; no independent human creator is asserted. The project',
        'distributes them under Apache-2.0 with its existing project notice; no third-party image',
        'attribution is required for this generated artwork.', '',
        '| Resource path | Origin / rights | Status |', '| --- | --- | --- |',
    ]
    for path in sorted(ROOT.rglob('*.png')):
        lines.append(f'| `src/main/resources/{path.relative_to(ROOT.parents[2]).as_posix()}` | Procedural project artwork, Apache-2.0 | Replaced; no third-party image attribution |')
    lines += ['', 'Minecraft items, fonts and sounds referenced by resource identifiers are runtime',
              'references supplied by Minecraft, not assets copied into this project. Minecraft',
              'and Forge remain subject to their own rights and terms.', '',
              'No external artwork is intentionally bundled. Recheck this inventory and provenance',
              'when adding assets; this file does not establish rights to new or changed material.', '']
    manifest.write_text('\n'.join(lines), encoding='utf-8')
    print(f'Generated {count} original PNG assets')

if __name__ == '__main__': main()
