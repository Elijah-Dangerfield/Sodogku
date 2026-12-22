"""film.py header|search still F.. | film.py header|search video   (two Chrome pages in two processes feed one x264 encode)"""
import sys, io, subprocess, pathlib, time
from multiprocessing import Process
from playwright.sync_api import sync_playwright
ROOT = pathlib.Path(__file__).resolve().parent.parent
SPEC = {'header': (3840,1646,300), 'search': (3840,2560,360)}
def pages(name, frames, out, ext):
    W, H, N = SPEC[name]
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox','--force-color-profile=srgb','--disable-lcd-text'])
        pg = b.new_page(viewport={'width':W,'height':H}); pg.goto(f'file://{ROOT}/motion/{name}-motion.html#film'); pg.evaluate("document.fonts.load('700 20px Fredoka').then(()=>document.fonts.ready)")
        last = None
        for f in frames:
            st = pg.evaluate("f=>{seek(f);return document.querySelector('svg').outerHTML.length+':'+[...document.querySelectorAll('svg [transform],svg [opacity],svg [style]')].map(e=>(e.getAttribute('transform')||'')+(e.getAttribute('opacity')||'')+e.style.display).join()}", f)
            q = out/f'{f:04d}.{ext}'
            if last and last[0] == st: q.unlink(missing_ok=True); q.hardlink_to(last[1])
            else: pg.screenshot(path=str(q), **({'type':'jpeg','quality':100} if ext == 'jpg' else {}))
            last = (st, q)
        b.close()
if __name__ == '__main__':
    name, mode = sys.argv[1:3]; W, H, N = SPEC[name]; out = ROOT/'motion'/f'{name}-{mode}'; out.mkdir(parents=True, exist_ok=True)
    if mode == 'still': pages(name, [int(x) for x in sys.argv[3:]], out, 'png')
    else:
        ps = [Process(target=pages, args=(name, range(a, b), out, 'jpg')) for a, b in ((0, N//2), (N//2, N))]
        [p.start() for p in ps]; [p.join() for p in ps]; assert all(p.exitcode == 0 for p in ps)
