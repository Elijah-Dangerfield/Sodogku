import os, sys; from scene import *; OUT = R.parent/'raw'; OUT.mkdir(exist_ok=True)
U=os.environ.get('IPHONE_UDID','')
def c6(r,c): return dict(x=(148+182*c)/3, y=(895+182*r)/3)
def c10(r,c): return dict(x=(111+109*c)/3, y=(858+109*r)/3)
def D(at,p): return dict(at=at,kind='double',**p)
def T(at,x,y): return dict(at=at,kind='tap',x=x,y=y)
TK = {
 'win': ('win', [D(1,c6(0,1)),D(2.5,c6(1,3)),D(4.5,c6(3,5)),D(5.5,c6(2,0)),D(6.5,c6(4,2)),D(9.5,c6(5,4)),T(15.5,201,803),T(17.5,332,90),dict(at=20.5,kind='drag',x=201,y=640,x2=201,y2=230,hold=.02,speed=170)], 2.5),
 'daily': ('daily', [T(.2,30,90),T(1.6,130,239),D(5,c6(1,5)),D(8,c6(0,0))], 2.5),
 'tutorial': ('tutorial', [T(.2,201,468),T(3.2,201,597)], 3.5),
 'large': ('large7', [D(1.5,c10(6,8)),D(3.0,c10(8,6))], 3),
}
if __name__=='__main__':
    for n in sys.argv[1:]:
        s, st, tail = TK[n]; stage(U,s); launch(U); time.sleep(6); replay(U,st,OUT/f'iphone-{n}.mov',tail)
