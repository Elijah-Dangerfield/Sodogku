from common import *
P,Y,V,GR,B,T,O,M,K,S = '#F48AA8','#F5C04C','#D8B5F3','#C1DA68','#7B8CE0','#5ED4BD','#FD9377','#C86DAF','#8DD288','#83C4EE'
# Regions and answer of a real board (level 420 in 04-large-puzzle-10x10.png); level 57 for the search board.
L420 = ['PPPPPPPPYY','PPPVPYPYYY','PPBVVYYYGG','SSBVVTTTTG','SSVVTTTTTO','SSSTTTOOOO','SSSSMMOKOO','SMSMMMKKKO','MMMMKKKKKO','MMMMKKKKKO']
A420 = [4,7,2,9,3,5,8,0,6,1]
L57 = ['PPPYYY','PPPYGG','BPPYGG','VVVVVG','VVVVVT','VVVVTT']
A57 = [1,3,0,5,2,4]
COL = dict(P=P,Y=Y,V=V,G=GR,B=B,T=T,O=O,M=M,K=K,S=S)
def shade(c, f):
    # darker, a touch warmer, never more saturated than the tile itself
    return '#%02x%02x%02x' % tuple(round(int(c[i:i+2],16)*k) for i,k in ((1,.84),(3,.79),(5,.80)))
def check(reg, ans):
    n = len(ans); assert sorted(ans) == list(range(n)); assert len({reg[r][c] for r,c in enumerate(ans)}) == n
    assert all(abs(ans[i]-ans[i+1]) > 1 for i in range(n-1))
check(L420, A420); check(L57, A57)
def tile(x, y, s, c, lip, cross=False, ring=False):
    r = s*.2; o = ''
    if ring: o += f'<rect x="{x-s*.055:.1f}" y="{y-s*.055:.1f}" width="{s*1.11:.1f}" height="{s*1.11+lip:.1f}" rx="{r*1.2:.1f}" fill="#fff"/>'
    o += f'<rect x="{x:.1f}" y="{y+lip:.1f}" width="{s:.1f}" height="{s:.1f}" rx="{r:.1f}" fill="{shade(c,.8)}"/><rect x="{x:.1f}" y="{y:.1f}" width="{s:.1f}" height="{s:.1f}" rx="{r:.1f}" fill="{c}"/>'
    if cross:
        a, b = s*.2, s*.8
        o += f'<path d="M{x+a:.1f} {y+a:.1f}L{x+b:.1f} {y+b:.1f}M{x+b:.1f} {y+a:.1f}L{x+a:.1f} {y+b:.1f}" stroke="#fff" stroke-width="{s*.115:.1f}" stroke-linecap="round"/>'
    return o
def lit(cx, cy, pitch, rot, W, H, hero=(5,5), hero_w=1.62, others=.98, skip=()):
    """The real 10x10 answer seen up close: one hero dog, its row and column crossed out."""
    s = pitch*.9; lip = pitch*.045; hr, hc = hero; g = []; up = []; dogs = []
    X = lambda c: (c-hc)*pitch-s/2
    Yy = lambda r: (r-hr)*pitch-s/2
    pd = pitch*.16; bx, by = X(0)-pd, Yy(0)-pd; bw = 10*pitch-(pitch-s)+2*pd
    g.append(f'<rect id="board-shadow" x="{bx}" y="{by+pitch*.12}" width="{bw}" height="{bw}" rx="{pitch*.3}" fill="#7a3d00" opacity=".4" filter="url(#soft)"/><rect id="board" x="{bx}" y="{by}" width="{bw}" height="{bw}" rx="{pitch*.3}" fill="#FCFAF9"/>')
    faces = {4:dict(blink=(True,True)),3:dict(tongue=False),6:dict(tongue=True),2:dict(tongue=False,blink=(False,True)),7:dict(),1:dict(tongue=False),8:dict(blink=(True,True)),0:dict(),9:dict(tongue=False)}
    for r in range(10):
        for c in range(10):
            on = r == hr or c == hc; d = A420[r] == c
            (up if on else g).append(tile(X(c), Yy(r), s, COL[L420[r][c]], lip, cross=on and not d))
            if d and r != hr and r not in skip: dogs.append(dog((c-hc)*pitch, (r-hr)*pitch-pitch*.03, pitch*others, rot=-rot*.6, name=f'dog-row-{r+1}', **faces.get(r,{})))
    h = dog(0, -pitch*.1, pitch*hero_w, rot=-rot*.5+3, name='hero-dog')
    return f'<g id="puzzle" transform="translate({cx} {cy}) rotate({rot})"><g id="tiles">{"".join(g)}</g><g id="hero-row-and-column">{"".join(up)}</g><g id="dogs">{"".join(dogs)}</g>{h}</g>'

def header(W=3840, H=1646):
    return svg(W, H, AMBER, grid(W,H,420,'#fff',.28)+lit(1920, 838, 470, -9, W, H, hero_w=1.62), 'Product page header', 60)
def universal(W=5244, H=2950):
    return svg(W, H, AMBER, grid(W,H,560,'#fff',.28)+lit(2622, 1172, 690, -9, W, H, hero_w=1.58, skip=(8,)), 'Universal asset', 90)
def search(W=3840, H=2560):
    sx, sy, sw, sh = 836, 765, 2168, 1030
    o = grid(W, H, 420, '#fff', .28)
    # corner blocks: decoration only, outside the safe area
    def block(cells, x, y, p, rot, dogs=()):
        q = ''.join(tile(c*p, r*p, p*.9, col, p*.045, cross=k) for r,c,col,k in cells)
        q += ''.join(dog(c*p+p*.45, r*p+p*.42, p*1.02, rot=-rot*.5, name='corner-dog', **kw) for r,c,kw in dogs)
        return f'<g transform="translate({x} {y}) rotate({rot})">{q}</g>'
    o += '<g id="corner-tiles">'
    p = 430
    o += block([(0,0,B,0),(0,1,B,1),(1,0,P,1),(0,2,V,1),(1,1,P,0),(2,0,P,0)], -130, -150, p, -12, [(1,1,dict(blink=(True,True)))])
    o += block([(0,0,T,1),(0,1,T,0),(1,1,O,1),(0,2,S,1),(1,2,O,0)], 2900, 210, p, -12, [(0,1,dict(tongue=False))])
    o += block([(0,0,GR,1),(1,0,GR,0),(1,1,K,1),(1,2,K,0),(0,1,M,0)], -30, 1825, p, -12, [(1,0,dict(tongue=False,blink=(False,True)))])
    o += block([(1,0,V,0),(1,1,V,0),(1,2,M,0),(0,2,M,1),(0,1,P,0)], 2830, 1800, p, -12, [(1,1,dict())])
    o += '</g>'
    n = 6; bd = 966; bx = sx+sw-bd-24; by = sy+(sh-bd)/2-4; pd = 30; pt = (bd-2*pd+16)/n; s = pt-16
    o += f'<g id="board-level-57"><rect x="{bx}" y="{by+26}" width="{bd}" height="{bd}" rx="86" fill="#7a3d00" opacity=".45" filter="url(#soft)"/><rect x="{bx}" y="{by}" width="{bd}" height="{bd}" rx="86" fill="#FCFAF9"/>'
    q = ''
    faces = [dict(blink=(True,True)),dict(tongue=False),dict(),dict(),dict(tongue=False),dict()]
    for r in range(n):
        for c in range(n):
            x, y = bx+pd+c*pt, by+pd+r*pt; o += tile(x, y, s, COL[L57[r][c]], 0, cross=A57[r] != c)
            if A57[r] == c: q += dog(x+s/2, y+s/2, s*1.0, name=f'dog-row-{r+1}', **faces[r])
    o += q+'</g>'
    lines = ['One dog','per row,','column','and color']; fs = fit(lines, sw-bd-130, 268); lh = 1.0; th = fs*.72+3*fs*lh
    o += text(lines, sx+24, sy+(sh-th)/2+fs*.72-10, fs, BROWN, lh=lh)
    return svg(W, H, AMBER, o, 'Search results', 40)
JOBS = {'product-page-header-3840x1646':(header,(1097,493,1646,661)),'search-results-3840x2560':(search,(836,765,2168,1030)),'universal-asset-5244x2950':(universal,(1921,660,1402,962))}
if __name__ == '__main__':
    from shot import render
    d = ROOT/'out/svg/creative'; e = ROOT/'out/png/creative'; d.mkdir(parents=True, exist_ok=True); e.mkdir(parents=True, exist_ok=True)
    for n,(f,_) in JOBS.items(): (d/f'{n}.svg').write_text(f())
    render([(d/f'{n}.svg', e/f'{n}.png') for n in JOBS])
