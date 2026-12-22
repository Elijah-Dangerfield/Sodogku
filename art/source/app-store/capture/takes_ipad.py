import takes; from takes import *
takes.U=U=os.environ['IPAD_UDID']
p6=lambda r,c: dict(x=(51+82.8*c)*2,y=(150+82.7*r)*2); p10=lambda r,c: dict(x=(34+49.7*c)*2,y=(134+49.7*r)*2)
TK={
 'daily': ('daily', [T(.2,30,60),T(1.6,130,208),D(5,p6(1,5)),D(8,p6(0,0))], 2.5),
 'tutorial': ('tutorial', [T(.2,516,544),T(3.2,516,926)], 3.5),
 'large': ('large7', [D(1.5,p10(6,8)),D(3.0,p10(8,6))], 3),
 'win': ('win', [D(1,p6(0,1)),D(2.5,p6(1,3)),D(4.5,p6(3,5)),D(5.5,p6(2,0)),D(6.5,p6(4,2)),D(9.5,p6(5,4)),T(15.5,516,1305),T(17.5,956,60),dict(at=20.5,kind='drag',x=516,y=1000,x2=516,y2=480,hold=.02,speed=200)], 2.5)}
for n in sys.argv[1:]:
    s, st, tail = TK[n]; stage(U,s); launch(U); time.sleep(5); replay(U,st,OUT/f'ipad-{n}.mov',tail)
