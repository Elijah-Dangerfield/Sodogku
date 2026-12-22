"""Native stills for the screenshots. usage: stills.py iphone|ipad"""
import sys; dev=sys.argv[1]; sys.argv=[sys.argv[0]]
if dev=='iphone': import takes as K; from takes import *; p6,p10=c6,c10
else: import takes as K; from takes import *; from takes_ipad import p6,p10,U
import os; O=str(R.parent/'stills'/dev); os.makedirs(O,exist_ok=True)
ip=dev=='ipad'
W=[D(1,p6(0,1)),D(2.5,p6(1,3)),D(4,p6(2,0)),D(5.5,p6(3,5))]
F=[D(1,p6(0,1)),D(2.5,p6(1,3)),D(4.5,p6(3,5)),D(5.5,p6(2,0)),D(6.5,p6(4,2)),D(9.5,p6(5,4))]
nxt=T(15.5,516,1305) if ip else T(15.5,201,803); tro=T(17.5,956,60) if ip else T(17.5,332,90)
S={
 '01-gameplay':('win',W,3),
 '02-tutorial-rules':('tutorial',[T(.2,516,544)] if ip else [T(.2,201,468),T(3.2,201,597)],3),
 '03-daily-puzzle':('daily',[T(.2,30,60 if ip else 90),T(1.6,130,208 if ip else 239),D(5,p6(1,5)),D(8,p6(0,0))],3),
 '04-large-puzzle-10x10':('large7',[D(1.5,p10(6,8))],3),
 '05-win':('win',F,6),
 '06-trophies':('win',F+[nxt,tro],3)}
for n,(s,st,tail) in S.items():
    stage(U,s); launch(U); time.sleep(6); replay(U,st,None,tail); sh('xcrun','simctl','io',U,'screenshot',f'{O}/{n}.png')
