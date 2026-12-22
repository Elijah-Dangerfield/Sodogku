"""Feature graphic: the level 420 board turned on its side, so the hero dog sits on the top row."""
import creative as C
from common import *
W, H = 1024, 500; p = 138; s = p*.9; lip = p*.045; HK = 3; cx, cy = 512, 392
def build():
    reg = lambda r, k: C.L420[k][9-r]             # rotated quarter turn: still a valid board
    ans = {9-c: k for k, c in enumerate(C.A420)}  # row -> column after the turn
    C.check([[reg(r,k) for k in range(10)] for r in range(10)], [ans[r] for r in range(10)]); assert ans[0] == HK
    X = lambda k: (k-HK)*p-s/2; Y = lambda r: r*p-s/2; pd = p*.16; o = []; dogs = ''
    o.append(f'<g id="board"><rect x="{X(0)-pd:.1f}" y="{Y(0)-pd+10:.1f}" width="{10*p+pd:.1f}" height="{10*p:.1f}" rx="{p*.3:.1f}" fill="#7a3d00" opacity=".4" filter="url(#soft)"/><rect x="{X(0)-pd:.1f}" y="{Y(0)-pd:.1f}" width="{10*p+pd:.1f}" height="{10*p:.1f}" rx="{p*.3:.1f}" fill="#FCFAF9"/></g>')
    t = ''
    for r in range(2):
        for k in range(8):
            t += C.tile(X(k), Y(r), s, C.COL[reg(r,k)], lip, cross=(r == 0 or k == HK) and ans[r] != k)
            pass
    hero = dog(0, -p*.36, 352, rot=5, name='hero-dog')
    b = grid(W, H, 118, '#fff', .28)+f'<g id="puzzle" transform="translate({cx} {cy}) rotate(-4)">{o[0]}<g id="tiles">{t}</g>{dogs}{hero}</g>'
    b += text(['Sodogku'], W/2, 152, 158, BROWN, anchor='middle', id='name')
    return svg(W, H, AMBER, b, 'Feature graphic', 16)
if __name__ == '__main__':
    from shot import render
    (ROOT/'motion').mkdir(exist_ok=True); f = ROOT/'motion/feature-graphic.svg'; f.write_text(build()); render([(f, ROOT/'motion/feature.png')])
