"""Google Play screenshots: phone 1080x1920 and tablet 2560x1440, built from the 12 supplied app screens."""
from common import *
import os
APP = pathlib.Path(os.environ.get("APP_SCREENS", ROOT/"app-screens"))
FILES = ['01-gameplay','02-tutorial-rules','03-daily-puzzle','04-large-puzzle-10x10','05-win','06-trophies']
NAMES = ['01-gameplay','02-tutorial','03-daily-puzzle','04-10x10-challenge','05-win','06-trophies']
BG = [AMBER, CREAM, BLUE, BROWN, AMBER, BLUE]; FG = [BROWN, BROWN, '#fff', CREAM, BROWN, '#fff']
GR = [('#fff',.28),('#e2d3bd',.7),('#fff',.15),('#fff',.06),('#fff',.28),('#fff',.15)]
SUB = ["Dogs can’t touch, not even diagonally.","The guided tutorial teaches one rule at a time.","Come back and build a streak.","Boards start at 4x4 and keep growing as you play.","Check your score, time and mistakes.","74 achievements to earn."]
POSE = [{}, dict(glasses=True,tongue=False), {}, dict(tongue=False), dict(blink=(True,True)), dict(cup=True)]
def card(kind, k, box, x, y, w, r, pad):
    """One crop of the screen, laid on a card in the screen's own background color so nothing sits against the edge."""
    im = Image.open(APP/kind/f'{FILES[k]}.png').convert('RGB').crop(box); b = io.BytesIO(); im.save(b, 'PNG'); h = w*im.height/im.width; bg = '#%02x%02x%02x' % im.getpixel((3, 3)); H = h+2*pad
    return (f'<g id="app-screen"><rect x="{x:.1f}" y="{y+r*.4:.1f}" width="{w:.1f}" height="{H:.1f}" rx="{r}" fill="#2a1810" opacity=".3" filter="url(#soft)"/><rect id="card" x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{H:.1f}" rx="{r}" fill="{bg}"/>'
            f'<clipPath id="cs"><rect x="{x:.1f}" y="{y:.1f}" width="{w:.1f}" height="{H:.1f}" rx="{r}"/></clipPath>'
            f'<image clip-path="url(#cs)" x="{x:.1f}" y="{y+pad:.1f}" width="{w:.1f}" height="{h:.1f}" xlink:href="data:image/png;base64,{base64.b64encode(b.getvalue()).decode()}"/></g>')
PP, TP = 14, 20
def phone(k):
    W, H = 1080, 1920; m = 56
    box = [(362,2016),(766,2530),(362,2016),(362,2016),(362,1912),(730,2312)][k]
    w = [1040,940,1040,1040,1040,1040][k]; h = w*(box[1]-box[0])/1206+2*PP; y = H-32-h; o = grid(W, H, 205, *GR[k])
    L = [['One dog per row,','column and color'],['Learn as','you play'],['A new puzzle','every day'],None,['Celebrate','every win'],['Fill your','trophy shelves']][k]
    maxw = [W-2*m,620,W-2*m,0,W-2*m,W-2*m][k]; sub = ['The guided tutorial teaches','one rule at a time.'] if k == 1 else [SUB[k]]
    ss = min(44, fit(sub, W-2*m, 44, 'Poppins-SemiBold'))
    if k == 3:
        z = 232; blk = z*.72+64+ss*.72; t = (y-blk)/2+4; bl = t+z*.72; nx = m+tw('Work',112)+0; nx = m+max(tw('Work',112),tw('up to',112))+34
        o += text(['Work','up to'], m, bl-112*1.02, 112, FG[k], lh=1.02, id='headline')+text(['10x10'], nx, bl, fit(['10x10'], W-m-nx, z), AMBER, id='headline-number')
        o += text(sub, m, bl+64+ss*.72, ss, FG[k], 'Poppins', 600, id='supporting-text')
    else:
        z = fit(L, maxw, [130,132,126,0,150,122][k]); g = 52; blk = z*.72+z*1.04+g+ss*.72+(len(sub)-1)*ss*1.3; t = (y-blk)/2-(4 if k else 0)
        o += text(L, m, t+z*.72, z, FG[k])+text(sub, m, t+z*.72+z*1.04+g+ss*.72, ss, FG[k], 'Poppins', 600, 1.3, id='supporting-text')
    D = {1:(850,300,5,.33),2:(900,236,6,.33),5:(912,218,4,.33)}
    if k in D: x, dw, rot, e = D[k]; o += dog(x, y-dw*e, dw, rot=rot, shadow=False, name='mascot', **POSE[k])
    return svg(W, H, BG[k], o+card('phone', k, (0,box[0],1206,box[1]), (W-w)/2, y, w, 48, PP), NAMES[k], 22)
def tablet(k):
    W, H = 2560, 1440; m = 110; M = 36
    box = [(300,2460),(300,2460),(62,2460),(300,2462),(120,1240),(212,2476)][k]; hh = box[1]-box[0]
    w = min((H-2*M-2*TP)*2064/hh, 1500); h = w*hh/2064+2*TP; x = W-M-w; y = (H-h)/2; o = grid(W, H, 300, *GR[k]); cw = x-m-70
    L = [['One dog per','row, column','and color'],['Learn as','you play'],['A new','puzzle','every day'],None,['Celebrate','every win'],['Fill your','trophy','shelves']][k]
    sub = [['Dogs can’t touch,','not even diagonally.'],['The guided tutorial teaches','one rule at a time.'],['Come back and','build a streak.'],['Boards start at 4x4 and','keep growing as you play.'],['Check your score,','time and mistakes.'],['74 achievements to earn.']][k]
    ss = min(62, fit(sub, cw, 62, 'Poppins-SemiBold')); t = 118
    if k == 3:
        a = 168; z = fit(['10x10'], cw, 400); b1 = t+a*.72; b2 = b1+66+z*.72
        o += text(['Work up to'], m, b1, a, FG[k])+text(['10x10'], m-10, b2, z, AMBER, id='headline-number'); b = b2
    else:
        z = fit(L, cw, 215); o += text(L, m, t+z*.72, z, FG[k]); b = t+z*.72+(len(L)-1)*z*1.04
    o += text(sub, m, b+z*.2*(k != 3)+(84 if k == 3 else 62)+ss*.72, ss, FG[k], 'Poppins', 600, 1.32, id='supporting-text')
    dw = [700,760,640,690,760,640][k]; dx = m+cw/2-(30 if k == 5 else 0)
    o += dog(dx, H-dw*.315, dw, rot=5, shadow=False, name='mascot', **POSE[k])
    return svg(W, H, BG[k], o+card('tablet', k, (0,box[0],2064,box[1]), x, y, w, 52, TP), NAMES[k], 30)
if __name__ == '__main__':
    from shot import render
    jobs = []
    for kind, f, s in (('phone',phone,'1080x1920'),('tablet',tablet,'2560x1440')):
        d = ROOT/'play'/kind; v = ROOT/'play'/f'{kind}-svg'; d.mkdir(parents=True, exist_ok=True); v.mkdir(parents=True, exist_ok=True)
        for k, n in enumerate(NAMES): p = v/f'{n}-play-{kind}-{s}.svg'; p.write_text(f(k)); jobs.append((p, d/f'{p.stem}.png'))
    render(jobs)
