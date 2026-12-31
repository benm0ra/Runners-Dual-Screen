"""Turns the icon render into the app icon.  python icon.py RENDER.png"""
import sys, numpy as np
from PIL import Image, ImageDraw, ImageFilter
im = Image.open(sys.argv[1]).convert("RGB")
glow = im.point(lambda v: 255 if v > 235 else 0).crop((0, 0, 1024, 600)); g = Image.new("RGB", im.size); g.paste(glow, (0, 0))
a = 255 * (np.asarray(im) / 255.) ** .95 * 1.12
a += np.asarray(g.filter(ImageFilter.GaussianBlur(26)), float) * [1.0, .85, .6] * .9          # the lamps glow
y = np.linspace(0, 1, 1024)[:, None, None]
x = np.linspace(-1, 1, 1024)[None, :, None]; a *= 1 - .75 * np.clip(np.hypot(x * .9, (y * 2 - 1.03) * 1.7) - .52, 0, 1)
a *= 1 - .7 * np.clip((y - .615) / .12, 0, 1)                                                  # quiet floor, so the car stands out
im = Image.fromarray(np.clip(a, 0, 255).astype("uint8"))
R = "app/src/main/res/drawable-nodpi/runners_icon_"
im.resize((432, 432), Image.LANCZOS).save(R + "bg.png", optimize=True)
Image.new("RGBA", (432, 432)).save(R + "fg.png", optimize=True)
m = Image.new("L", (1728, 1728)); d = ImageDraw.Draw(m); k = 4; P = lambda *p: [(x * k, y * k) for x, y in p]
d.polygon(P((152, 196), (172, 158), (260, 158), (280, 196), (318, 206), (326, 232), (322, 262), (110, 262), (106, 232), (114, 206)), 255)
d.polygon(P((166, 193), (181, 167), (251, 167), (266, 193)), 0)
for x in (122, 157, 243, 278): d.rounded_rectangle([x * k, 216 * k, (x + 31) * k, 227 * k], 8, 0)
d.rectangle([160 * k, 238 * k, 272 * k, 252 * k], 0)
for x in (114, 288): d.rectangle([x * k, 262 * k, (x + 30) * k, 276 * k], 255)
m = m.resize((432, 432), Image.LANCZOS); o = Image.new("RGBA", m.size, (255, 255, 255, 0)); o.putalpha(m); o.save(R + "mono.png", optimize=True)
c = im.crop((171, 171, 853, 853)).resize((512, 512), Image.LANCZOS)
r = Image.new("L", (2048, 2048)); ImageDraw.Draw(r).rounded_rectangle([0, 0, 2047, 2047], 460, 255)
c.putalpha(r.resize((512, 512), Image.LANCZOS)); c.save("docs/icon.png", optimize=True)
