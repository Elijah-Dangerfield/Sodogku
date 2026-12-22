"""Checks a delivery folder against Apple's published sizes and its own MANIFEST.csv.
usage: validate.py <Sodogku-AppStore-Replacement folder>"""
import csv, hashlib, io, json, pathlib, subprocess, sys
from PIL import Image, ImageCms
Image.MAX_IMAGE_PIXELS = None
root = pathlib.Path(sys.argv[1]); bad = 0; F = root/'01-final-assets'
def check(ok, what):
    global bad
    bad += not ok; print('PASS' if ok else 'FAIL', what)
def png(p, size, square=False):
    im = Image.open(p); im.load(); icc = im.info.get('icc_profile'); name = ImageCms.getProfileDescription(ImageCms.ImageCmsProfile(io.BytesIO(icc))).strip() if icc else 'no profile'
    check(im.size == size and im.mode == 'RGB' and im.format == 'PNG' and 'sRGB' in name, f'{p.relative_to(root)} {im.size[0]}x{im.size[1]} {im.mode}, {name}, no alpha')
for d in sorted((F/'screenshots').iterdir()):
    w, h = map(int, d.name.rsplit('-', 1)[1].split('x')); fs = sorted(d.glob('*.png')); check(len(fs) == 6, f'{d.name}: {len(fs)} screenshots')
    check((w, h) in {(1320, 2868), (1206, 2622), (1284, 2778), (2064, 2752)}, f'{d.name}: accepted size')
    for f in fs: png(f, (w, h))
for n, s in {'product-page-header': (3840, 1646), 'search-results': (3840, 2560), 'universal-asset': (5244, 2950)}.items(): png(F/'creative-assets'/f'{n}-{s[0]}x{s[1]}.png', s)
for f in sorted((F/'app-preview').rglob('*')):
    if f.suffix == '.png': png(f, (886, 1920) if 'iphone' in f.name else (1200, 1600))
    if f.suffix != '.mp4': continue
    p = json.loads(subprocess.run(['ffprobe','-v','error','-count_frames','-show_streams','-show_format','-of','json',f], capture_output=True, text=True).stdout)
    v = next(s for s in p['streams'] if s['codec_type'] == 'video'); a = next(s for s in p['streams'] if s['codec_type'] == 'audio'); size = (886, 1920) if 'iphone' in f.name else (1200, 1600)
    pts = subprocess.run(['ffprobe','-v','error','-select_streams','v','-show_entries','packet=pts_time','-of','csv=p=0',f], capture_output=True, text=True).stdout.split(); t = sorted(float(x.strip(',')) for x in pts)
    steady = max(abs(b-a_-1/30) for a_, b in zip(t, t[1:])) < .001
    dec = subprocess.run(['ffmpeg','-v','error','-i',f,'-f','null','-'], capture_output=True, text=True)
    check((v['width'], v['height']) == size and v['codec_name'] == 'h264' and v['profile'] == 'High' and v['level'] <= 40 and v['field_order'] == 'progressive' and v['r_frame_rate'] == v['avg_frame_rate'] == '30/1' and steady, f'{f.relative_to(root)} {size[0]}x{size[1]} H.264 High L{v["level"]/10}, constant 30 fps, progressive')
    check(15 <= float(p['format']['duration']) <= 30 and int(p['format']['size']) < 500e6, f'  {float(p["format"]["duration"]):.2f} s, {int(p["format"]["size"])/1e6:.1f} MB')
    check(10e6 <= int(v['bit_rate']) <= 12e6, f'  video {int(v["bit_rate"])/1e6:.2f} Mbps'); check(a['codec_name'] == 'aac' and a['channels'] == 2 and a['sample_rate'] == '48000', '  stereo AAC 48 kHz (silent)')
    check(dec.returncode == 0 and not dec.stderr, f'  decodes cleanly, {v["nb_read_frames"]} frames')
for n, m in {'name': 30, 'subtitle': 30, 'promotional-text': 170, 'description': 4000, 'keywords': 100}.items():
    s = (F/'listing-copy-en-US'/f'{n}.txt').read_text(); check(0 < len(s) <= m and s == s.strip(), f'{n}: {len(s)} of {m}')
kw = (F/'listing-copy-en-US/keywords.txt').read_text().split(','); used = 'sodogku daily dog logic puzzles puzzle'.split(); words = ' '.join(kw).split()
check(len(words) == len(set(words)) and not set(words) & set(used), 'keywords do not repeat each other, the name or the subtitle')
rows = list(csv.DictReader(open(root/'MANIFEST.csv'))); listed = {r['file'] for r in rows}
have = {str(p.relative_to(root)) for p in F.rglob('*') if p.is_file() and p.name != '.DS_Store'}
check(have == {x for x in listed if x.startswith('01-')}, f'MANIFEST.csv lists all {len(have)} final files')
check(all(hashlib.sha256((root/r['file']).read_bytes()).hexdigest() == r['sha256'] for r in rows), 'manifest checksums match')
check(all(Image.open(root/r['file']).size == (int(r['width']), int(r['height'])) for r in rows if r['file'].endswith('.png')), 'manifest image sizes match')
print('\nAll checks passed.' if not bad else f'\n{bad} checks failed.'); sys.exit(bool(bad))
