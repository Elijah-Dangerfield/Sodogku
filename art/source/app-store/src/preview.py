"""App preview: genuine app recordings under the approved caption bands.
usage: preview.py iphone|ipad out.mp4            render the preview
       preview.py iphone|ipad --still N out.png  one output frame
--live-end swaps the full-screen end card for a title panel over live play"""
from common import *
import json, os, subprocess, cv2, numpy as np
from shot import render
V = ROOT/'video'; TL = json.loads((V/'edit.json').read_text()); S = TL['shots']
LIVE = '--live-end' in sys.argv
if LIVE: sys.argv.remove('--live-end')
DEV = sys.argv[1]; C = TL['devices'][DEV]; W, H = C['size']; BH = C['band']; CT = C['crop_top']; K = W/(1206 if DEV == 'iphone' else 2064)
# centre of cell (0,0), pitch and ring radius in capture pixels, by board size
GEO = {'iphone': {6: (148, 895, 182, 182, 68), 10: (111, 858, 109, 109, 49)}, 'ipad': {6: (204, 600, 331, 331, 110), 10: (136, 536, 199, 199, 76)}}[DEV]
PAL = {'amber': (AMBER, BROWN, .28), 'cream': (CREAM, BROWN, 0), 'blue': (BLUE, '#fff', .15), 'brown': (BROWN, CREAM, .06)}
t = 0
for s in S: s['start'] = t; t += s['len']
N = t; O = V/'overlays'/DEV; O.mkdir(parents=True, exist_ok=True)
def end_card():
    ic = base64.b64encode((REF/'08-existing-app-icon.png').read_bytes()).decode(); c = S[-1]['caption']; cx = W/2; top = H*.297; z = 380
    x = cx-z/2
    b = grid(W, H, 190, '#fff', .28)+f'<rect x="{x}" y="{top+22}" width="{z}" height="{z}" rx="84" fill="#7a3d00" opacity=".4" filter="url(#soft)"/><clipPath id="ic"><rect x="{x}" y="{top}" width="{z}" height="{z}" rx="84"/></clipPath><image x="{x}" y="{top}" width="{z}" height="{z}" clip-path="url(#ic)" xlink:href="data:image/png;base64,{ic}"/>'
    b += text([c[0]], cx, top+560, 168, BROWN, anchor='middle')+text([c[1]], cx, top+648, 54, BROWN, 'Poppins', 600, anchor='middle', id='subtitle')
    b += text(['Free with ads.', 'Optional one-time Pro purchase.'], cx, H-190, 38, BROWN, 'Poppins', 600, 1.4, 'middle', 'disclosure')
    return svg(W, H, AMBER, b, 'End card', 26)
def end_panel():
    e = S[-1]['live'][DEV]; h = e['panel']; ic = base64.b64encode((REF/'08-existing-app-icon.png').read_bytes()).decode(); c = S[-1]['caption']; cx = W/2; z = 330 if DEV == 'iphone' else 230; top = 110 if DEV == 'iphone' else 60; x = cx-z/2; n = 168 if DEV == 'iphone' else 140
    b = grid(W, h, 190, '#fff', .28)+f'<clipPath id="ic"><rect x="{x}" y="{top}" width="{z}" height="{z}" rx="{z*.22}"/></clipPath><image x="{x}" y="{top}" width="{z}" height="{z}" clip-path="url(#ic)" xlink:href="data:image/png;base64,{ic}"/>'
    y = top+z+n; b += text([c[0]], cx, y, n, BROWN, anchor='middle')+text([c[1]], cx, y+86, 54, BROWN, 'Poppins', 600, anchor='middle', id='subtitle')
    b += text(['Free with ads.', 'Optional one-time Pro purchase.'], cx, y+190, 38, BROWN, 'Poppins', 600, 1.4, 'middle', 'disclosure')
    return svg(W, h, AMBER, b, 'End panel', 26)
def assets():
    jobs = []
    f = O/'08-panel.svg'; f.write_text(end_panel()); jobs.append((f, f.with_suffix('.png')))
    for s in S:
        f = O/f"{s['id']}-{s['band']}.svg"
        if s['band'] == 'end': f.write_text(end_card())
        else:
            bg, fg, g = PAL[s['band']]; z = fit(s['caption'], W-274, 82); y = BH/2+8-z*.53+z*.36
            b = grid(W, BH, 190, '#fff', g) if g else grid(W, BH, 190, '#e2d3bd', .7)
            if s['id'] == '05': b += text(['Work up to'], 50, 72, 48, fg, id='line-1')+text(['10x10'], 46, 187, 134, AMBER, id='line-2')
            else: b += text(s['caption'], 50, y, z, fg, lh=1.06)
            f.write_text(svg(W, BH, bg, b, s['name']))
        jobs.append((f, f.with_suffix('.png')))
    render(jobs); jd = []
    for n, kw in dict(open={}, blink=dict(blink=(True, True)), glasses=dict(glasses=True, tongue=False), cup=dict(cup=True)).items():
        f = O/f'mascot-{n}.svg'; body = dog(*((100, 132, 150) if n == 'cup' else (120, 120, 176)), rot=5, shadow=False, name='mascot', **kw)
        f.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="280" height="230"><defs>{DEFS}</defs>{body}</svg>'); jd.append((f, f.with_suffix('.png')))
    render(jd, transparent=True)
rd = lambda p, fl=1: cv2.imread(str(p), fl)
yy, xx = np.mgrid[0:46, 0:W]; r = 44; cx = np.clip(xx, r, W-1-r); cy = np.maximum(yy, r)
MASK = np.clip(r+.5-np.hypot(xx-cx, yy-cy), 0, 1).astype(np.float32)[:, :, None]
def cap(s, t):
    p = ROOT/C['frames']/s['take']/f"{s['in'][DEV]+t:04d}.png"; im = rd(p); assert im is not None, p
    return im[CT:CT+H-BH].copy()
def blob(img, x, y, R, a):
    o = img.copy(); cv2.circle(o, (x, y), R, (255, 255, 255), -1, cv2.LINE_AA); cv2.circle(o, (x, y), R, (30, 42, 63), 6, cv2.LINE_AA)
    return cv2.addWeighted(o, a, img, 1-a, 0)
def ring(img, s, t):
    for f, row, col, n in s['taps'][DEV]:
        x0, y0, px, py, rad = GEO[n]; x, y = int((x0+px*col)*K), int((y0+py*row)*K)-CT
        for d in (-17, -8):
            q = (t-(f+d))/8
            if 0 <= q <= 1: img = blob(img, x, y, int(rad*K*(.45+.8*q)), .62*(1-q))
    if 'button' in s:
        q = (t-(s['button'][DEV]-9))/8; bx, by = {'iphone': (443, 1315), 'ipad': (600, 1077)}[DEV]
        if 0 <= q <= 1: img = blob(img, bx, by-CT, int(46*(.45+.8*q)), .62*(1-q))
    return img
def paste(img, sp, x, y, ymax):
    h = min(sp.shape[0], ymax-y); y0 = max(0, -y); w = min(sp.shape[1], W-x)
    a = sp[y0:h, :w, 3:4].astype(np.float32)/255; g = img[y+y0:y+h, x:x+w]; g[:] = (g*(1-a)+sp[y0:h, :w, :3]*a+.5).astype(np.uint8)
def full(B, M, s, t):
    if s['band'] == 'end':
        if not LIVE: return B[s['id']].copy()
        e = s['live'][DEV]; h = e['panel']; im = rd(ROOT/C['frames']/s['live']['take']/f"{e['in']+t:04d}.png"); img = np.empty((H, W, 3), np.uint8); img[:h] = B['panel']
        c = im[e['crop']:e['crop']+H-h].copy(); f, row, col, n = e['tap']; x0, y0, px, py, rad = GEO[n]
        for d in (-17, -8):
            q = (t-(f+d))/8
            if 0 <= q <= 1: c = blob(c, int((x0+px*col)*K), int((y0+py*row)*K)-e['crop'], int(rad*K*(.45+.8*q)), .62*(1-q))
        c[:46] = (c[:46]*MASK+B['panel'][h-1:h].astype(np.float32)*(1-MASK)).astype(np.uint8); img[h:] = c; return img
    img = np.empty((H, W, 3), np.uint8); img[:BH] = B[s['id']]; c = ring(cap(s, t), s, t)
    bg = B[s['id']][BH-1:BH].astype(np.float32); c[:46] = (c[:46]*MASK+bg*(1-MASK)).astype(np.uint8); img[BH:] = c; hop = 0
    for f, *_ in s['taps'][DEV]:
        if 0 <= t-f < 14: hop = int(34*np.sin(np.pi*(t-f)/14))
    k = {'02': 'glasses', '07': 'cup'}.get(s['id'], 'open')
    if k == 'open' and (hop or (s['start']+t) % 80 in range(50, 56)): k = 'blink'
    paste(img, M[k], W-214, BH-176-hop, BH); return img
def frame(B, M, n):
    i = max(k for k, s in enumerate(S) if s['start'] <= n); s = S[i]; t = n-s['start']; img = full(B, M, s, t); D = 7
    if i and t < D:
        p = S[i-1]; old = full(B, M, p, p['len']-1); q = (t+1)/(D+1); e = 1-(1-q)**3; out = cv2.addWeighted(img, q, old, 1-q, 0)
        if s['band'] != 'end': x = int(W*e); out[:BH, :x] = img[:BH, :x]; out[:BH, x:] = old[:BH, x:]
        img = out
    return img
if __name__ == '__main__':
    assets(); B = {s['id']: rd(O/f"{s['id']}-{s['band']}.png") for s in S}; B['panel'] = rd(O/'08-panel.png'); M = {n: rd(O/f'mascot-{n}.png', -1) for n in ('open', 'blink', 'glasses', 'cup')}
    if sys.argv[2] == '--still':
        im = Image.fromarray(cv2.cvtColor(frame(B, M, int(sys.argv[3])), cv2.COLOR_BGR2RGB)); from shot import SRGB; im.save(sys.argv[4], icc_profile=SRGB); sys.exit()
    ff = os.environ.get('FFMPEG', '/opt/homebrew/opt/ffmpeg-full/bin/ffmpeg')
    p = subprocess.Popen([ff,'-v','error','-y','-f','rawvideo','-pix_fmt','bgr24','-s',f'{W}x{H}','-r','30','-i','-','-f','lavfi','-t',str(N/30),'-i','anullsrc=r=48000:cl=stereo',
        '-vf','scale=out_color_matrix=bt709:out_range=tv:flags=lanczos+accurate_rnd,format=yuv420p','-c:v','libx264','-profile:v','high','-level','4.0','-preset','slow','-b:v','11M','-minrate','11M','-maxrate','11M','-bufsize','11M','-x264-params','nal-hrd=cbr:force-cfr=1','-g','30','-fps_mode','cfr','-r','30',
        '-colorspace','bt709','-color_primaries','bt709','-color_trc','bt709','-color_range','tv','-c:a','aac','-b:a','256k','-ac','2','-ar','48000','-movflags','+faststart','-frames:v',str(N),sys.argv[2]], stdin=subprocess.PIPE)
    for n in range(N): p.stdin.write(frame(B, M, n).tobytes())
    p.stdin.close(); assert p.wait() == 0
