"""Rasterise SVG files to opaque sRGB PNG with Chrome. usage: shot.py out_dir a.svg b.svg ..."""
import os, sys, re, io, pathlib
from playwright.sync_api import sync_playwright
from PIL import Image, ImageCms
SRGB = ImageCms.ImageCmsProfile(ImageCms.createProfile('sRGB')).tobytes()
FONTS = pathlib.Path(__file__).resolve().parent.parent / 'fonts'
def css():
    r = ''
    for fam, wt, f in [('Fredoka',600,'Fredoka-SemiBold.woff2'),('Fredoka',700,'Fredoka-Bold.woff2'),('Poppins',500,'Poppins-Medium.woff2'),('Poppins',600,'Poppins-SemiBold.woff2')]:
        r += f"@font-face{{font-family:{fam};font-weight:{wt};src:url('file://{FONTS}/{f}')}}"
    return r
def render(jobs, transparent=False):
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path=os.environ.get('CHROME', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'), args=['--force-color-profile=srgb'])
        for svg, out in jobs:
            t = open(svg).read(); w, h = map(int, re.search(r'<svg[^>]*?width="(\d+)" height="(\d+)"', t).groups())
            pg = b.new_page(viewport={'width': w, 'height': h})
            tmp = pathlib.Path(svg).with_suffix('.tmp.html')
            tmp.write_text(f"<style>{css()}body{{margin:0;background:{'transparent' if transparent else '#fff'}}}svg{{display:block}}</style>{t}")
            pg.goto(f'file://{tmp.resolve()}'); pg.evaluate("Promise.all(['600 20px Fredoka','700 20px Fredoka','500 20px Poppins','600 20px Poppins'].map(f=>document.fonts.load(f))).then(()=>document.fonts.ready)")
            pg.wait_for_function("[...document.fonts].filter(f=>f.status=='loaded').length>=4")
            im = Image.open(io.BytesIO(pg.screenshot(omit_background=transparent)))
            im = im if transparent else im.convert('RGB')
            assert im.size == (w, h)
            im.save(out, icc_profile=SRGB, compress_level=6); pg.close(); tmp.unlink()
        b.close()
if __name__ == '__main__':
    d = pathlib.Path(sys.argv[1]); d.mkdir(parents=True, exist_ok=True)
    render([(s, d / (pathlib.Path(s).stem + '.png')) for s in sys.argv[2:]])
