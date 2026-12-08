"""Guide NPC skins: a vanilla default skin + a winter beanie, scarf and mittens in the guide's colour.
python3 spawn/skins/make_skins.py <path to client textures/entity/player/wide>  -> spawn/skins/guide_*.png"""
import sys, os
from PIL import Image

GUIDES = {  # name: (base skin, main colour, trim colour)
    'wild':   ('steve', '#4CAF50', '#EAF6FF'),
    'shop':   ('alex',  '#FFC107', '#8D6E00'),
    'clans':  ('kai',   '#E53935', '#EAF6FF'),
    'events': ('zuri',  '#9C6ADE', '#FFD54F'),
    'rules':  ('noor',  '#4FC3F7', '#EAF6FF'),
    'santa':  ('steve', '#E53935', '#FFFFFF'),
}


def rgb(h, k=1.0):
    h = h.lstrip('#'); return tuple(min(255, int(int(h[i:i + 2], 16) * k)) for i in (0, 2, 4)) + (255,)


def rect(im, x0, y0, x1, y1, c):
    for x in range(x0, x1):
        for y in range(y0, y1):
            im.putpixel((x, y), c)


def make(base, main, trim):
    im = Image.open(base).convert('RGBA')
    m, d, t = rgb(main), rgb(main, 0.72), rgb(trim)
    # beanie on the hat layer: crown, 3 rows of knit, a trim band, and a pompom dot on top
    rect(im, 40, 0, 48, 8, m)
    for x in range(40, 48, 2):
        rect(im, x, 0, x + 1, 8, d)
    im.putpixel((43, 3), t); im.putpixel((44, 3), t); im.putpixel((43, 4), t); im.putpixel((44, 4), t)
    for x in range(32, 64):
        for y in range(8, 11):
            im.putpixel((x, y), d if (x + y) % 3 == 0 else m)
        im.putpixel((x, 11), t)
    # scarf on the jacket layer: collar all the way round, a tail hanging down the front
    for x in range(16, 40):
        for y in range(36, 38):
            im.putpixel((x, y), m if (x // 2) % 2 == 0 else d)
    rect(im, 20, 32, 28, 36, m)                      # top of the body
    rect(im, 21, 38, 23, 43, m); rect(im, 21, 43, 23, 44, t)
    # mittens on the sleeve layer (bottom 3 rows of each arm + the hand face)
    rect(im, 40, 45, 56, 48, m); rect(im, 48, 32, 52, 36, m); rect(im, 40, 44, 56, 45, t)
    rect(im, 48, 61, 64, 64, m); rect(im, 56, 48, 60, 52, m); rect(im, 48, 60, 64, 61, t)
    return im


if __name__ == '__main__':
    src = sys.argv[1]; out = os.path.dirname(os.path.abspath(__file__))
    for name, (base, main, trim) in GUIDES.items():
        make(os.path.join(src, base + '.png'), main, trim).save(os.path.join(out, f'guide_{name}.png'))
        print('guide_' + name)
