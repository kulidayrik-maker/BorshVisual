"""Рисует оригинальный дефолтный скин 64x64 (без чужих текстур) + default_skin.js с data-url."""
import base64, io, sys
from PIL import Image

img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
px = img.load()
def fill(x, y, w, h, c):
    for i in range(x, x + w):
        for j in range(y, y + h):
            px[i, j] = c
def hexc(s, a=255):
    s = s.lstrip("#"); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)

SKIN, SKIN_D = hexc("f2c9a0"), hexc("dcae82")
HAIR, HAIR_L = hexc("2b1b4d"), hexc("43307a")
RED, RED_D, CREAM = hexc("c2185b"), hexc("9c1249"), hexc("f5f0e6")
PANT, BOOT = hexc("241f3a"), hexc("3d3560")
WHITE, EYE, MOUTH = hexc("ffffff"), hexc("5b4df0"), hexc("b5654a")

def box(u, v, w, h, d, top, bottom, side, front=None, back=None):
    fill(u + d, v, w, d, top); fill(u + d + w, v, w, d, bottom)
    fill(u, v + d, d, h, side); fill(u + d + w, v + d, d, h, side)
    fill(u + d, v + d, w, h, front or side); fill(u + 2 * d + w, v + d, w, h, back or side)

# голова
box(0, 0, 8, 8, 8, HAIR, SKIN_D, HAIR, SKIN, HAIR)
fill(8, 8, 8, 3, HAIR); fill(8, 11, 1, 1, HAIR); fill(15, 11, 1, 1, HAIR)          # чёлка
fill(0, 11, 8, 5, SKIN); fill(16, 11, 8, 5, SKIN)                                   # лицо сбоку
fill(0, 8, 8, 3, HAIR); fill(16, 8, 8, 3, HAIR)
fill(9, 12, 2, 2, WHITE); fill(13, 12, 2, 2, WHITE); fill(10, 12, 1, 2, EYE); fill(14, 12, 1, 2, EYE)
fill(11, 15, 2, 1, MOUTH)
fill(24, 11, 8, 5, HAIR)                                                            # затылок
# тело
box(16, 16, 8, 12, 4, CREAM, RED_D, RED, RED, RED_D)
fill(23, 20, 2, 12, CREAM) if False else None
fill(23, 20, 1, 12, CREAM); fill(20, 20, 8, 1, CREAM)                               # молния, воротник
# руки (правая 40,16; левая 32,48)
for (u, v) in ((40, 16), (32, 48)):
    box(u, v, 4, 12, 4, RED, SKIN, RED)
    for x0 in (u, u + 4, u + 8, u + 12):
        fill(x0, v + 4 + 9, 4, 3, SKIN)
# ноги (правая 0,16; левая 16,48)
for (u, v) in ((0, 16), (16, 48)):
    box(u, v, 4, 12, 4, PANT, BOOT, PANT)
    for x0 in (u, u + 4, u + 8, u + 12):
        fill(x0, v + 4 + 10, 4, 2, BOOT)

img.save("../web/default_skin.png")
buf = io.BytesIO(); img.save(buf, "PNG")
open("../web/default_skin.js", "w").write('window.DEFAULT_SKIN="data:image/png;base64,%s";\n' % base64.b64encode(buf.getvalue()).decode())
print("ok")
