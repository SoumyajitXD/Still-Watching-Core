"""Schematic notification previews; not screenshots or a Minecraft font renderer."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import sys, textwrap

out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path('notification-offline-preview.png')
out.parent.mkdir(parents=True, exist_ok=True)
im = Image.new('RGB', (960, 430), '#17191a')
d = ImageDraw.Draw(im)
font = ImageFont.load_default(size=15)
small = ImageFont.load_default(size=12)
d.text((20, 12), 'OFFLINE SCHEMATIC - NOT A MINECRAFT SCREENSHOT', fill='#eee2d3', font=font)
d.text((20, 38), 'Geometry, text and placeholder icons approximated; native font and item icons require runtime testing.', fill='#aaa5a0', font=small)

def card(x, y, header, title, chapter, accent, reward):
    d.rounded_rectangle((x,y,x+410,y+145), radius=8, fill='#38353d')
    d.rounded_rectangle((x+2,y+2,x+408,y+143), radius=7, fill='#111113')
    d.rectangle((x+8,y+10,x+11,y+135), fill=accent)
    d.rectangle((x+24,y+32,x+56,y+64), outline='#aba096', width=2)
    d.text((x+28,y+42), 'ICON', fill='#aba096', font=ImageFont.load_default(size=8))
    d.text((x+68,y+12), header, fill=accent, font=small)
    ty=y+35
    for line in textwrap.wrap(title, 35):
        d.text((x+68,ty), line, fill='#e7e3de', font=font); ty+=20
    if chapter:
        d.text((x+68,ty+2), chapter, fill='#939097', font=small);ty+=17
    if reward: d.text((x+68,ty+2), 'Reward ready', fill='#d2b7a0', font=small)
    d.rectangle((x+18,y+137,x+275,y+139), fill=accent)

card(30,95,'QUEST COMPLETE','Emergency Rations','First Night, No Excuses','#6f9a78',True)
card(500,95,'CAMPAIGN COMPLETE','Still Watching','', '#d5a65c',False)
d.text((30,275),'Cards are schematic illustrations of the implemented states.',fill='#aaa5a0',font=small)
d.text((30,300),'Actual placement, wrapping, in-game icons, animations and sound remain unverified.',fill='#aaa5a0',font=small)
im.save(out)
print(out)
