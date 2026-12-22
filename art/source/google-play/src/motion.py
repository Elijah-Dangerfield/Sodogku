"""Builds the two looping artworks as self-contained HTML. window.seek(frame) draws any frame; opened in a browser it plays."""
import creative as C, itertools, json, re
from common import *
from mascot import eye, HEAD, EAR
from shot import css

def rig(markup):
    """Split a mascot group into shadow / body / ears / eyes so each part can move. The drawing itself is unchanged."""
    m = re.match(r'<g id="([^"]+)" transform="([^"]+)">(<ellipse[^>]*dgShade[^>]*/>)(.*)</g>$', markup, re.S)
    name, tr, sh, body = m.groups(); closed = []
    for cx in (523, 703):
        o, b = eye(cx, (0,0), False), eye(cx, (0,0), True); shut = b in body; closed.append(shut)
        body = body.replace(b if shut else o, f'<g class="eye" data-cx="{cx}">{o}</g><g class="lid">{b}</g>')
    body = re.sub(r'(<path id="ear-left"[^>]*/>)(<path id="ear-right"[^>]*/>)', r'<g class="earL">\1</g><g class="earR">\2</g>', body)
    ids = {'head','patch','tongue','mouth','nose','ear-left','ear-right'}
    body = re.sub(r' id="([^"]+)"', lambda q: f' data-part="{q[1]}"' if q[1] in ids else q[0], body)
    return f'<g class="dog" id="{name}" data-shut="{int(closed[0])}{int(closed[1])}" transform="{tr}"><g class="shadow">{sh}</g><g class="body">{body}</g></g>'
_dog = C.dog
C.dog = lambda *a, **k: rig(_dog(*a, **k))
_tile = C.tile
def tile(x, y, s, c, lip, cross=False, ring=False):
    t = _tile(x, y, s, c, lip, cross)
    return re.sub(r'<path [^>]*/>', lambda m: f'<g class="x" data-cx="{x+s/2:.2f}" data-cy="{y+s/2:.2f}">{m[0]}</g>', t)
C.tile = tile

JS = r'''
const $=(s,r=document)=>[...r.querySelectorAll(s)], cl=(x,a=0,b=1)=>Math.min(b,Math.max(a,x));
const io=x=>{x=cl(x);return x*x*x*(x*(6*x-15)+10)}, out=x=>1-Math.pow(1-cl(x),3), inn=x=>Math.pow(cl(x),2);
const back=x=>{x=cl(x);const c=1.35;return 1+(c+1)*Math.pow(x-1,3)+c*Math.pow(x-1,2)};
const bump=(f,a,b,c,d)=>f<=a||f>=d?0:f<b?io((f-a)/(b-a)):f<=c?1:1-io((f-c)/(d-c));   // ease up, hold, ease back
const wob=(f,a,n,k)=>f<a||f>a+n?0:Math.sin((f-a)/n*Math.PI*2*k)*Math.pow(1-(f-a)/n,2);  // settles to exactly 0
// lid: 0 open .. 1 closed
const blink=(f,at)=>f<at||f>at+11?0:f<at+4?io((f-at)/4):f<=at+6?1:1-io((f-at-6)/5);
class Dog{constructor(e){this.e=e;[this.sh]=$(':scope>.shadow',e);[this.b]=$(':scope>.body',e);[this.l]=$('.earL',e);[this.r]=$('.earR',e);this.eyes=$('.eye',e);this.lids=$('.lid',e);this.shut=[...e.dataset.shut].map(Number)}
 set({y=0,rot=0,sx=1,sy=1,ear=0,lid=[0,0],a=1,s=1}={}){
  this.e.style.display=a<=0?'none':'';this.b.setAttribute('opacity',a);
  this.b.setAttribute('transform',`translate(609 ${880+y}) rotate(${rot}) scale(${s*sx} ${s*sy}) translate(-609 -880)`);
  const lift=cl(-y/420);this.sh.setAttribute('opacity',a*(1-.55*lift));this.sh.setAttribute('transform',`translate(609 850) scale(${s*(1-.18*lift)}) translate(-609 -850)`);
  this.l.setAttribute('transform',`rotate(${ear} 400 310)`);this.r.setAttribute('transform',`rotate(${-ear} 818 310)`);
  this.eyes.forEach((e,i)=>{const q=lid[i];e.setAttribute('transform',`translate(0 ${540}) scale(1 ${1-.86*cl(q/.8)}) translate(0 -540)`);e.setAttribute('opacity',cl((1-q)/.25));this.lids[i].setAttribute('opacity',cl((q-.7)/.3))})}}
const X=(e,k)=>{e.style.display=k<=.001?'none':'';e.setAttribute('transform',`translate(${e.dataset.cx} ${e.dataset.cy}) scale(${k}) translate(${-e.dataset.cx} ${-e.dataset.cy})`)};
'''
HEADER = r'''
const N=300, dogs={}; $('.dog').forEach(e=>dogs[e.id]=new Dog(e)); const xs=$('.x');
const hero=dogs['hero-dog'], L=dogs['dog-row-5'], R=dogs['dog-row-7'];
xs.forEach(e=>e.d=Math.round(Math.hypot(+e.dataset.cx,+e.dataset.cy)/470));
window.seek=f=>{f=((f%N)+N)%N;
 for(const d of Object.values(dogs))d.set({lid:d.shut});
 // hero: blink, look to one side, nod that sends the X marks out, look to the other side
 const land=158, up=bump(f,136,148,148,land), dip=bump(f,122,134,134,142), hit=bump(f,land-2,land+3,land+4,land+16);
 const lid=Math.max(blink(f,20),blink(f,land+34),blink(f,262));
 hero.set({rot:4.2*bump(f,38,58,78,100)-3.4*bump(f,212,232,250,274),y:-20*up,sx:1+.028*dip-.012*up+.032*hit,sy:1-.04*dip+.012*up-.045*hit,ear:3*up-2*hit+2.2*wob(f,land+4,34,1.5)+1.2*bump(f,38,58,78,100)+1.2*bump(f,212,232,250,274),lid:[lid,lid]});
 // X marks fade back toward the dog, then pop out from it
 xs.forEach(e=>{const a=100+(5-Math.min(5,e.d))*3, b=land+2+(e.d-1)*6;X(e,f<a?1:f<b?1-io((f-a)/14):back((f-b)/15))});
 // left dog opens its eyes for a while; right dog hops in its tile
 const o=bump(f,64,69,112,117);L.set({rot:-4*bump(f,60,80,104,124),lid:[1-o,1-o],ear:2*bump(f,60,80,104,124)});
 const h=206,air=f>h&&f<h+18?Math.sin((f-h)/18*Math.PI):0,cr=bump(f,h-12,h-3,h-3,h+3),ld=bump(f,h+15,h+20,h+21,h+34);
 R.set({y:-150*air,sx:1+.04*cr+.05*ld-.02*air,sy:1-.06*cr-.07*ld+.03*air,ear:4*air-2.5*ld+2.5*wob(f,h+20,32,1.5),lid:[blink(f,132),blink(f,132)]});
};'''
SEARCH = r'''
const N=360, ORDER=__ORDER__, ANS=__ANS__, REG=__REG__, LAND=ORDER.map((_,i)=>24+i*35), OUT=304;
const all=$('.dog').map(e=>new Dog(e)), board=[...Array(6)].map((_,r)=>all.find(d=>d.e.id=='dog-row-'+(r+1))), corner=all.filter(d=>d.e.id=='corner-dog');
const g=document.getElementById('board-level-57'), xs=$('.x',g);let i=0;
for(let r=0;r<6;r++)for(let c=0;c<6;c++)if(ANS[r]!=c){const e=xs[i++];e.r=r;e.c=c;
 for(let k=0;k<6;k++){const R=ORDER[k],C=ANS[R];if(r==R||c==C||REG[r][c]==REG[R][C]){e.at=LAND[k]+2+3.2*(Math.max(Math.abs(r-R),Math.abs(c-C))-1);break}}}
window.seek=f=>{f=((f%N)+N)%N;
 xs.forEach(e=>{const a=OUT+(e.r+e.c)*2.2;X(e,f<e.at?0:f<a?back((f-e.at)/13):1-io((f-a)/14))});
 ORDER.forEach((r,k)=>{const d=board[r],l=LAND[k],a=OUT+4+(r+ANS[r])*2.2,t=(f-(l-11))/11;
  if(t<=0||f>=a+15)return d.set({a:0,lid:d.shut});
  if(t<1)return d.set({a:cl(t*2.6),y:-150*(1-inn(t)),s:1+.16*(1-inn(t)),ear:4*(1-t*.4),lid:d.shut});
  const hit=bump(f,l-1,l+3,l+4,l+15),q=1-io((f-a)/15), happy=d.shut[0]?0:blink(f,262+k*3);
  d.set({s:q,a:cl(q*3),sx:1+.07*hit,sy:1-.09*hit,ear:2.4*(1-cl((f-l)/5))-2.5*hit+2.5*wob(f,l+4,30,1.5),lid:d.shut.map(s=>Math.max(s,happy))})});
 // corner dogs: one slow tilt or blink each, never at the same time as another
 corner.forEach((d,k)=>{const s=[60,142,222,302][k],b=bump(f,s,s+18,s+30,s+50)*(k%2?-1:1);const l=blink(f,s+20);
  d.set({rot:4*b,ear:2*Math.abs(b),lid:d.shut.map(v=>k==0?v:Math.max(v,l))})});
};'''
def order():
    n = 6; sees = lambda r: {(a,b) for a in range(n) for b in range(n) if (a == r or b == C.A57[r] or C.L57[a][b] == C.L57[r][C.A57[r]]) and C.A57[a] != b}
    best = None
    for p in itertools.permutations(range(n)):
        if p[0] != 2: continue          # the one-square blue region is the natural first move
        seen, new = set(), []
        for r in p: q = sees(r); new.append(len(q-seen)); seen |= q
        k = (min(new), -max(new))
        if len(seen) == 30 and (best is None or k > best[0]): best = (k, p, new)
    print('order', best); return list(best[1])
def page(svgt, js, title):
    fonts = css()
    for f in FONTF: fonts = fonts.replace(f'file://{ROOT}/fonts/{f}', 'data:font/woff2;base64,'+base64.b64encode((ROOT/'fonts'/f).read_bytes()).decode())
    return (f'<!doctype html><meta charset="utf-8"><title>{title}</title><style>{fonts}body{{margin:0;background:#fff}}svg{{display:block}}body.play svg{{width:100vw;height:auto}}</style>{svgt}<script>{JS}{js}\n'
            "seek(0);if(!location.hash.includes('film')){document.body.className='play';const t0=performance.now();(function go(t){seek(Math.floor((t-t0)*.03));requestAnimationFrame(go)})(t0)}</script>")
FONTF = ['Fredoka-SemiBold.woff2','Fredoka-Bold.woff2','Poppins-Medium.woff2','Poppins-SemiBold.woff2']
def build(d):
    d = pathlib.Path(d); d.mkdir(parents=True, exist_ok=True); o = order()
    s = SEARCH.replace('__ORDER__', json.dumps(o)).replace('__ANS__', json.dumps(C.A57)).replace('__REG__', json.dumps(C.L57))
    (d/'header-motion.html').write_text(page(C.header(), HEADER, 'Header motion'))
    (d/'search-motion.html').write_text(page(C.search(), s, 'Search motion'))
if __name__ == '__main__': build(ROOT/'motion')
