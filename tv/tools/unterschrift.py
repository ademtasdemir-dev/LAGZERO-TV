# Zerlegt die Unterschrift in Federstriche: Bild (Deckkraft) + Mittellinien in Schreibreihenfolge
import json,sys,numpy as np,cv2
from PIL import Image,ImageDraw,ImageFont
from skimage.morphology import skeletonize
FONT,TEXT,OUT=sys.argv[1:4]; S=420
ft=ImageFont.truetype(FONT,S)
x0,y0,x1,y1=ft.getbbox(TEXT); P=40; W,H=x1-x0+2*P,y1-y0+2*P
full=Image.new('L',(W,H),0); ImageDraw.Draw(full).text((P-x0,P-y0),TEXT,font=ft,fill=255)
N8=[(-1,-1),(0,-1),(1,-1),(-1,0),(1,0),(-1,1),(0,1),(1,1)]
def trace(mask):
    sk=skeletonize(mask>110); pts={(x,y) for y,x in zip(*np.nonzero(sk))}
    left=set(pts); out=[]
    nb=lambda p,s:[(p[0]+a,p[1]+b) for a,b in N8 if (p[0]+a,p[1]+b) in s]
    while left:
        ends=[p for p in left if len(nb(p,left))<=1] or list(left)
        if out: q=out[-1][-1]; cur=min(ends,key=lambda p:(p[0]-q[0])**2+(p[1]-q[1])**2)
        else: cur=min(ends,key=lambda p:p[0]-.15*p[1])
        path=[cur]; left.discard(cur)
        while True:
            c=nb(cur,left)
            if not c:
                c=[p for p in left if max(abs(p[0]-cur[0]),abs(p[1]-cur[1]))<=3]   # über Kreuzungen springen
                if not c: break
            k=path[max(0,len(path)-14)]; dx,dy=cur[0]-k[0],cur[1]-k[1]
            n=max(c,key=lambda p:((p[0]-cur[0])*dx+(p[1]-cur[1])*dy)/(1e-6+np.hypot(p[0]-cur[0],p[1]-cur[1])))
            for p in nb(cur,left):
                if p!=n and abs(p[0]-n[0])+abs(p[1]-n[1])<=1: left.discard(p)
            cur=n; path.append(cur); left.discard(cur)
        if len(path)>6: out.append(path)
        elif not out: out.append(path)
    return out
strokes=[]; adv=0
for i,ch in enumerate(TEXT):
    if ch!=' ':
        im=Image.new('L',(W,H),0); ImageDraw.Draw(im).text((P-x0+ft.getlength(TEXT[:i]),P-y0),ch,font=ft,fill=255)
        for s in trace(np.array(im)): strokes.append(s[::4]+[s[-1]])
json.dump({"w":W,"h":H,"s":[[c for p in s for c in map(int,p)] for s in strokes]},open(OUT+'.json','w'),separators=(',',':'))
rgba=np.zeros((H,W,4),np.uint8); rgba[...,:3]=255; rgba[...,3]=np.array(full); Image.fromarray(rgba).save(OUT+'.png')
# Abdeckung prüfen
m=np.zeros((H,W),np.uint8)
for s in strokes: cv2.polylines(m,[np.array(s,np.int32)],False,255,34)
a=np.array(full)>60; print(W,H,len(strokes),'Striche, Abdeckung %.3f'%((m>0)&a).__and__(True).sum().__truediv__(a.sum()))
rows=[]
for fr in (.15,.35,.6,.85):
    n=int(fr*sum(map(len,strokes))); m=np.zeros((H,W),np.uint8)
    for s in strokes:
        if n<=0: break
        cv2.polylines(m,[np.array(s[:n] if n>1 else s[:1]*2,np.int32)],False,255,34); n-=len(s)
    rows.append(cv2.resize(cv2.bitwise_and(np.array(full),m),(W//2,H//2),interpolation=cv2.INTER_AREA))
cv2.imwrite('/tmp/strich.png',np.vstack(rows))
