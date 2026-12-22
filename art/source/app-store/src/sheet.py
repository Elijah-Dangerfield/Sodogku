"""Contact sheet of out/png. usage: sheet.py out.png [height]"""
import sys, pathlib
from PIL import Image
R=pathlib.Path(__file__).resolve().parent.parent/'out/png'; h=int(sys.argv[2]) if len(sys.argv)>2 else 560
rows=[[Image.open(f).convert('RGB') for f in sorted(d.glob('0*.png'))] for d in sorted(R.iterdir()) if d.is_dir()]
rows=[[i.resize((round(i.width*h/i.height),h),Image.LANCZOS) for i in r] for r in rows]
W=max(sum(i.width+16 for i in r) for r in rows)+16; s=Image.new('RGB',(W,len(rows)*(h+16)+16),'#222')
for y,r in enumerate(rows):
    x=16
    for i in r: s.paste(i,(x,16+y*(h+16))); x+=i.width+16
s.save(sys.argv[1])
