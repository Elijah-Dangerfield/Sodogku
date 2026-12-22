from common import *
SIZES = {'iphone-1320x2868': (1320,2868), 'iphone-1206x2622': (1206,2622), 'iphone-1284x2778': (1284,2778), 'ipad-2064x2752': (2064,2752)}
FILES = '01-gameplay.png','02-tutorial-rules.png','03-daily-puzzle.png','04-large-puzzle-10x10.png','05-win.png','06-trophies.png'
# iPad crops, in the 2064px capture: status bar left out, board bottom edge kept
PAD = {1: (75,2440), 2: (404,2440), 3: (75,2440), 4: (404,2440), 5: (140,1240), 6: (62,2640)}

def head(lines, sub, x, y, maxw, maxs, color, subcolor, subs):
    """headline with cap-height top at y; returns svg and bottom edge"""
    s = fit(lines, maxw, maxs); b = y + s*.72; o = text(lines, x, b, s, color)
    b += (len(lines)-1)*s*1.04
    sy = b + s*.26 + subs*1.35
    o += text(sub, x, sy, subs, subcolor, 'Poppins', 600, 1.34, id='supporting-text')
    return o, sy + (len(sub)-1)*subs*1.34 + subs*.3

def make(k, W, H):
    pad = W > 1500; u = W/2064 if pad else W/1320; m = (130 if pad else 76)*u; R = 58*u
    st = lambda c, o: grid(W, H, 300*u if pad else 250*u, c, o)
    X = lambda w: (W-w)/2
    G, T1, D, L, Wn, Tr = [CAP/('ipad' if pad else 'iphone')/f for f in FILES]; bottom = lambda w: H-84*u-(PAD[k][1]-PAD[k][0])*w/2064
    if k == 1:
        o = st('#fff', .28); h, b = head(['One dog per row,','column and color'], ["Dogs can’t touch, not even diagonally."], m, (130 if pad else 140)*u, W-2*m, (215 if pad else 230)*u, BROWN, BROWN, (66 if pad else 57)*u)
        o += h
        if pad: y = b+66*u; w = (H-84*u-y)*2064/(PAD[1][1]-PAD[1][0]); o += ui(G, PAD[1], X(w), y, w, H, R, 'gameplay')
        else: w = 1168*u; o += ui(G, (180,2560), X(w), b+62*u, w, H, R, 'gameplay')
        return svg(W, H, AMBER, o, '01 gameplay', 34*u)
    if k == 2:
        o = st('#e2d3bd', .7)
        if pad:
            w = 1904*u; y = bottom(w)
            h, b = head(['Learn as','you play'], ['The guided tutorial teaches','one rule at a time.'], m, 120*u, 1050*u, 205*u, BROWN, BROWN, 60*u)
            o += h + dog(1500*u, y-190*u, 600*u, rot=5, tongue=False, glasses=True, shadow=False, name='mascot')
            o += ui(T1, PAD[2], X(w), y, w, H, R, 'tutorial-rules')
        else:
            w = 1168*u; y = H-76*u-1790*w/1206
            h, b = head(['Learn as','you play'], ['The guided tutorial teaches','one rule at a time.'], m, 170*u, 830*u, 210*u, BROWN, BROWN, 54*u)
            o += h + dog(1010*u, y-168*u, 500*u, rot=6, tongue=False, glasses=True, shadow=False, name='mascot')
            o += ui(T1, (760,2550), X(w), y, w, H, R, 'tutorial-rules')
        return svg(W, H, CREAM, o, '02 tutorial', 30*u)
    if k == 3:
        o = st('#fff', .15)
        crop = PAD[3] if pad else (180,2050); w = (1800 if pad else 1168)*u; y = bottom(w) if pad else H-76*u-(crop[1]-crop[0])*w/1206
        if pad:
            h, b = head(['A new puzzle','every day'], [], m, 110*u, 1150*u, 200*u, '#fff', '#fff', 60*u)
            o += h + dog(1500*u, y-130*u, 430*u, rot=6, shadow=False, name='mascot')
        else:
            h, b = head(['A new puzzle','every day'], ['Come back and','build a streak.'], m, 170*u, W-2*m, 196*u, '#fff', '#fff', 56*u)
            o += h + dog(960*u, y-138*u, 420*u, rot=6, name='mascot', shadow=False)
        o += ui(D, crop, X(w), y, w, H, R, 'daily-puzzle')
        return svg(W, H, BLUE, o, '03 daily puzzle', 34*u)
    if k == 4:
        o = st('#fff', .06); crop = PAD[4] if pad else (356,2050)
        if pad:
            w = 1904*u; y = bottom(w); s = 400*u
            o += text(['10x10'], m-10*u, y-105*u, s, AMBER, id='headline')
            x = m+tw('10x10', s)+70*u
            o += text(['Work up to','the big one'], x, y-105*u-s*.72+82*u, 112*u, CREAM, lh=1.08, id='headline-2') + text(['Boards start at 4x4.'], x, y-102*u, 54*u, CREAM, 'Poppins', 600, id='supporting-text')
        else:
            w = 1220*u; y = H-50*u-(crop[1]-crop[0])*w/1206; s = fit(['10x10'], W-2*m, 480*u); z = y/2-(150*.72+72+60*1.34+128)*u/2-s*.36+14*u
            o += text(['Work up to'], m, z+150*u*.72, 150*u, CREAM, id='headline-2')
            o += text(['10x10'], m-14*u, z+150*u*.72+72*u+s*.72, s, AMBER)
            o += text(['Boards start at 4x4 and keep','growing as you play.'], m, z+150*u*.72+72*u+s*.72+128*u, 60*u, CREAM, 'Poppins', 600, 1.34, id='supporting-text')
        o += ui(L, crop, X(w), y, w, H, R, 'large-puzzle')
        return svg(W, H, BROWN, o, '04 10x10 challenge', 34*u)
    if k == 5:
        o = st('#fff', .28); crop = PAD[5] if pad else (330,1925); w = (1904 if pad else 1220)*u; y = bottom(w) if pad else H-50*u-(crop[1]-crop[0])*w/1206
        h, b = head(['Celebrate','every win'] , ['Check your score, time and mistakes.'], m, (120 if pad else 200)*u, W-2*m, (235 if pad else 262)*u, BROWN, BROWN, (62 if pad else 57)*u)
        if pad:
            z = fit(['Celebrate','every win'], W-2*m, 370*u); t = (y-(z*1.76+66*u*2.1))/2; h, b = head(['Celebrate','every win'], ['Check your score, time and mistakes.'], m, t, W-2*m, 370*u, BROWN, BROWN, 72*u)
        o += h + ui(Wn, crop, X(w), y, w, H, R, 'win')
        return svg(W, H, AMBER, o, '05 win', 34*u)
    if k == 6:
        o = st('#fff', .15); crop = PAD[6] if pad else (180,2622); w = (1820 if pad else 1140)*u
        y = (770 if pad else 800)*u
        h, b = head(['Fill your','trophy shelves'], ['74 achievements to earn.'], m, (150 if pad else 170)*u, (1230 if pad else 1168)*u, (200 if pad else 190)*u, '#fff', '#fff', (66 if pad else 57)*u)
        d = dog(1640*u, y-150*u, 450*u, rot=4, cup=True, shadow=False, name='mascot') if pad else dog(1080*u, y-96*u, 320*u, rot=4, cup=True, shadow=False, name='mascot')
        o += d + h + ui(Tr, crop, X(w), y, w, H, R, 'trophies')
        return svg(W, H, BLUE, o, '06 trophies', 34*u)
NAMES = {1:'01-gameplay',2:'02-tutorial',3:'03-daily-puzzle',4:'04-10x10-challenge',5:'05-win',6:'06-trophies'}
if __name__ == '__main__':
    from shot import render
    only = sys.argv[1:] or list(SIZES); jobs = []
    for s in only:
        d = ROOT/'out/svg'/s; e = ROOT/'out/png'/s; d.mkdir(parents=True, exist_ok=True); e.mkdir(parents=True, exist_ok=True)
        for k, n in NAMES.items():
            f = f'{n}-{s}'; (d/f'{f}.svg').write_text(make(k, *SIZES[s])); jobs.append((d/f'{f}.svg', e/f'{f}.png'))
    render(jobs)
