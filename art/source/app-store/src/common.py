import base64, io, pathlib, sys
from PIL import Image, ImageFont
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from mascot import DEFS, dog
ROOT = pathlib.Path(__file__).resolve().parent.parent
REF = ROOT / 'references'
CAP = ROOT / 'stills'
CREAM, AMBER, BLUE, BROWN = '#F5EFE7', '#FFB300', '#2F8EF4', '#3F2A1E'
_f = {}
def tw(t, size, face='Fredoka-Bold'):
    f = _f.setdefault(face, ImageFont.truetype(str(ROOT/'ttf'/f'{face}.ttf'), 1000)); return f.getlength(t) * size / 1000
def fit(lines, maxw, maxs, face='Fredoka-Bold'):
    return min(maxs, maxw / max(tw(l, 1, face) for l in lines))
def text(lines, x, y, size, color, fam='Fredoka', wt=700, lh=1.04, anchor='start', id='headline', op=1):
    """y is the first baseline"""
    s = ''.join(f'<tspan x="{x:.1f}" y="{y+i*size*lh:.1f}">{l}</tspan>' for i, l in enumerate(lines))
    return f'<text id="{id}" font-family="{fam}" font-weight="{wt}" font-size="{size:.1f}" fill="{color}" text-anchor="{anchor}"' + (f' opacity="{op}"' if op != 1 else '') + f'>{s}</text>'
def grid(W, H, step, color, op, rot=-22, lw=None):
    lw = lw or step * .055; D = int((W*W+H*H)**.5); n = int(D/step/2)+1
    p = ''.join(f'M{i*step} {-D}V{D}M{-D} {i*step}H{D}' for i in range(-n, n+1))
    return f'<g id="background-grid" clip-path="url(#canvas)"><path transform="translate({W/2} {H/2}) rotate({rot})" d="{p}" stroke="{color}" stroke-width="{lw:.1f}" opacity="{op}" fill="none"/></g>'
def paw(x, y, s, color, rot=0, op=1):
    return f'<g transform="translate({x} {y}) rotate({rot}) scale({s})" fill="{color}" opacity="{op}"><ellipse cx="0" cy="22" rx="46" ry="38"/><circle cx="-60" cy="-14" r="19"/><circle cx="-24" cy="-44" r="20"/><circle cx="24" cy="-44" r="20"/><circle cx="60" cy="-14" r="19"/></g>'
_n = [0]
def ui(name, crop, x, y, w, H, r, label):
    """A crop of a real capture, scaled uniformly. Bleeds off the canvas if taller than the space left."""
    im = Image.open(name if isinstance(name, pathlib.Path) else REF/name).convert('RGB'); im = im.crop((0, crop[0], im.width, crop[1])); b = io.BytesIO(); im.save(b, 'PNG', optimize=False)
    h = w * im.height / im.width; _n[0] += 1; i = _n[0]
    vis = h if y + h < H else H - y + r + 20
    return (f'<g id="{label}"><rect id="shadow-{i}" x="{x:.1f}" y="{y+r*.35:.1f}" width="{w:.1f}" height="{vis:.1f}" rx="{r}" fill="#2a1810" opacity=".3" filter="url(#soft)"/>'
            f'<clipPath id="c{i}"><rect x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{vis:.1f}" rx="{r}"/></clipPath>'
            f'<image id="capture-{i}" clip-path="url(#c{i})" x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{h:.1f}" xlink:href="data:image/png;base64,{base64.b64encode(b.getvalue()).decode()}"/></g>')
def svg(W, H, bg, body, title, soft=30, extra=''):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><title>{title}</title><defs>{DEFS}{extra}'
            f'<clipPath id="canvas"><rect width="{W}" height="{H}"/></clipPath><filter id="soft" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="{soft}"/></filter></defs>'
            f'<rect id="background" width="{W}" height="{H}" fill="{bg}"/>{body}</svg>')
