"""Vertical social cut (1080x1920) from the same takes and timing as the App Store preview.
The app sits in a card clear of Instagram's top and bottom controls.
usage: reel.py out.mp4 | reel.py --still N out.png"""
import sys; ARGS = sys.argv[1:]; sys.argv = [sys.argv[0], 'iphone']
from preview import *
import preview as P
RW, RH = 1080, 1920; CW = 730; TOP, SPAN = {'02': 430, '06': 160}, 1364; CX = (RW-CW)//2; CY = 575; CH = round(SPAN*CW/886); Rr = 40
E = V/'overlays'/'reel'; E.mkdir(parents=True, exist_ok=True)
def backs():
    jobs = []
    for s in S:
        f = E/f"{s['id']}.svg"
        if s['band'] == 'end':
            ic = base64.b64encode((REF/'08-existing-app-icon.png').read_bytes()).decode(); z = 400; x = (RW-z)/2; y = 500
            b = grid(RW, RH, 220, '#fff', .28)+f'<clipPath id="ic"><rect x="{x}" y="{y}" width="{z}" height="{z}" rx="88"/></clipPath><image x="{x}" y="{y}" width="{z}" height="{z}" clip-path="url(#ic)" xlink:href="data:image/png;base64,{ic}"/>'
            b += text(['Sodogku'], RW/2, y+590, 190, BROWN, anchor='middle')+text(['Daily dog logic puzzles'], RW/2, y+690, 60, BROWN, 'Poppins', 600, anchor='middle', id='subtitle')
            b += text(['Free on the App Store', 'and Google Play'], RW/2, y+840, 50, BROWN, 'Poppins', 600, 1.35, 'middle', 'stores')
            f.write_text(svg(RW, RH, AMBER, b, 'End card'))
        else:
            bg, fg, g = P.PAL[s['band']]; z = fit(s['caption'], 820, 104)
            b = grid(RW, RH, 220, '#fff', g) if g else grid(RW, RH, 220, '#e2d3bd', .7)
            b += text(s['caption'], 130, 370-z*1.06, z, fg, lh=1.06)
            b += f'<rect x="{CX}" y="{CY+14}" width="{CW}" height="{CH}" rx="{Rr}" fill="#2a1810" opacity=".3" filter="url(#soft)"/>'
            f.write_text(svg(RW, RH, bg, b, s['name'], 24))
        jobs.append((f, f.with_suffix('.png')))
    render(jobs)
m = np.zeros((CH*4, CW*4), np.uint8); q4 = Rr*4
cv2.rectangle(m, (q4, 0), (CW*4-q4, CH*4), 255, -1); cv2.rectangle(m, (0, q4), (CW*4, CH*4-q4), 255, -1)
for a, b in ((q4, q4), (CW*4-q4, q4), (q4, CH*4-q4), (CW*4-q4, CH*4-q4)): cv2.circle(m, (a, b), q4, 255, -1)
CM = (cv2.resize(m, (CW, CH), interpolation=cv2.INTER_AREA)/255).astype(np.float32)[:, :, None]
def rfull(B, M, s, t):
    img = B[s['id']].copy()
    if s['band'] == 'end': return img
    c = cv2.resize(ring(cap(s, t), s, t)[TOP.get(s['id'], 36):][:SPAN], (CW, CH), interpolation=cv2.INTER_AREA)
    g = img[CY:CY+CH, CX:CX+CW]; g[:] = (c*CM+g*(1-CM)+.5).astype(np.uint8); hop = 0
    for f, *_ in s['taps']['iphone']:
        if 0 <= t-f < 14: hop = int(34*np.sin(np.pi*(t-f)/14))
    k = {'02': 'glasses', '07': 'cup'}.get(s['id'], 'open')
    if k == 'open' and (hop or (s['start']+t) % 80 in range(50, 56)): k = 'blink'
    sp = M[k]; h = min(sp.shape[0], 176+hop); x, y = CX+CW-226, CY-176-hop; a = sp[:h, :, 3:4]/255; g = img[y:y+h, x:x+sp.shape[1]]; a = a[:, :g.shape[1]]
    g[:] = (g*(1-a)+sp[:h, :g.shape[1], :3]*a+.5).astype(np.uint8); return img
def rframe(B, M, n):
    i = max(k for k, s in enumerate(S) if s['start'] <= n); s = S[i]; t = n-s['start']; img = rfull(B, M, s, t)
    if i and t < 7: p = S[i-1]; q = (t+1)/8; img = cv2.addWeighted(img, q, rfull(B, M, p, p['len']-1), 1-q, 0)
    return img
if __name__ == '__main__':
    assets(); backs(); B = {s['id']: rd(E/f"{s['id']}.png") for s in S}; M = {n: rd(P.O/f'mascot-{n}.png', -1) for n in ('open', 'blink', 'glasses', 'cup')}
    if ARGS[0] == '--still': cv2.imwrite(ARGS[2], rframe(B, M, int(ARGS[1]))); sys.exit()
    ff = os.environ.get('FFMPEG', '/opt/homebrew/opt/ffmpeg-full/bin/ffmpeg')
    p = subprocess.Popen([ff,'-v','error','-y','-f','rawvideo','-pix_fmt','bgr24','-s',f'{RW}x{RH}','-r','30','-i','-','-f','lavfi','-t',str(P.N/30),'-i','anullsrc=r=48000:cl=stereo',
        '-vf','scale=out_color_matrix=bt709:out_range=tv,format=yuv420p','-c:v','libx264','-profile:v','high','-preset','slow','-crf','16','-colorspace','bt709','-color_primaries','bt709','-color_trc','bt709','-color_range','tv','-c:a','aac','-b:a','128k','-movflags','+faststart','-frames:v',str(P.N),ARGS[0]], stdin=subprocess.PIPE)
    for n in range(P.N): p.stdin.write(rframe(B, M, n).tobytes())
    p.stdin.close(); assert p.wait() == 0
