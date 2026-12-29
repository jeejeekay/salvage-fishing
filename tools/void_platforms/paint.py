"""Candidate sheets for void_platforms.png: 288x144, 72 px cells, 4 cols x (asteroid, obsidian), 2 px texels.
All light is all-round (rims, crater lips), never from one side, because the picture spins."""
import numpy as np, sys
from PIL import Image
from scipy import ndimage as nd
N=36; C=17.5
def hexs(s): return np.array([[int(h[i:i+2],16) for i in (0,2,4)] for h in s.split()],float)
yy,xx=np.mgrid[0:N,0:N].astype(float); dx,dy=xx-C,yy-C; rr=np.hypot(dx,dy); th=np.arctan2(dy,dx)
def noise(r,s):
    a=nd.gaussian_filter(r.standard_normal((N,N)),s,mode='wrap'); return a/a.std()
def clean(m):
    for _ in range(3):
        nb=nd.convolve(m.astype(int),np.array([[0,1,0],[1,0,1],[0,1,0]]),mode='constant'); m=(m&(nb>=2))|(~m&(nb>=3))
    return m
def seats(m,w=4):
    # the four sides are flat and reach 14 texels: things sit there
    ax,ay=np.abs(dx),np.abs(dy)
    m=m|((ax<=w)&(ay<=13.6))|((ay<=w)&(ax<=13.6)); return m&~((ax<=w+1)&(ay>14))&~((ay<=w+1)&(ax>14))
def lumpy(r,amp=1.3):
    a=sum(r.uniform(.4,1)*np.cos(k*th+r.uniform(0,6.28))/k**.6 for k in (2,3,4,5,7)); a/=np.abs(a).max()
    return clean(seats(rr<=13.9+amp*a+.4*noise(r,1.2)))
def boulder(r):   # more angular: cut by random planes
    m=rr<=16
    for k in range(9):
        a=k*2*np.pi/9+r.uniform(-.25,.25); m&=(dx*np.cos(a)+dy*np.sin(a))<=r.uniform(12.8,14.8)
    return clean(seats(m,3))
def blocks(r):    # a lump of whole obsidian blocks (4 texels a block) with stepped corners
    m=np.zeros((N,N),bool)
    bi=np.floor((dx+14)/4).astype(int); bj=np.floor((dy+14)/4).astype(int)
    cut={0:0,6:0}
    ok=np.zeros((7,7),bool)
    for j in range(7):
        for i in range(7):
            q=abs(i-3)+abs(j-3); ok[j,i]= q<=4 or (q==5 and r.random()<.6) 
    ok[3,:]=ok[:,3]=True; ok[2:5,0]=ok[2:5,6]=ok[0,2:5]=ok[6,2:5]=True; ok[1:6,1:6]=True
    i=(bi>=0)&(bi<7)&(bj>=0)&(bj<7); m[i]=ok[bj[i],bi[i]]
    return m
def shard(r):     # broken glass-like lump: few long facets
    m=rr<=17
    for k in range(8):
        a=k*2*np.pi/8+(0 if k%2==0 else r.uniform(-.42,.42)); m&=(dx*np.cos(a)+dy*np.sin(a))<=(14.1 if k%2==0 else r.uniform(12.2,18))
    return clean(m)
def facets(r,m,n,vary):
    pts=[]
    while len(pts)<n:
        p=r.uniform(-13,13,2)
        if np.hypot(*p)<13 and all(np.hypot(*(p-q))>15/np.sqrt(n)*1.1 for q in pts) or r.random()<.002: pts.append(p)
    d=np.array([np.hypot(dx-p[0],dy-p[1]) for p in pts]); o=np.sort(d,0); idx=d.argmin(0)
    lev=r.permutation(np.linspace(-vary,vary,n)); crack=(o[1]-o[0])
    # each facet a little lighter toward the edge of the rock it faces
    return lev[idx],crack,idx
def crater(v,r,spots,floor=-2.2,lip=1.7):
    for (x,y,R) in spots:
        d=np.hypot(dx-x,dy-y)+.35*0; 
        v=np.where(d<=R,floor-(d<R*.45)*.5,v); v=np.where((d>R)&(d<=R+1.05),lip,v)
        v=np.where((d<=R)&(d>R-1)&(rr>np.hypot(x,y)),floor+.9,v)
    return v
def spots(r,sizes):
    out=[]
    for R in sizes:
        for _ in range(300):
            a,q=r.uniform(0,6.28),r.uniform(0,11.3-R); p=(q*np.cos(a),q*np.sin(a))
            if all(np.hypot(p[0]-x,p[1]-y)>R+S+2.2 for x,y,S in out): out.append((*p,R)); break
    return out
def despeck(ix,m,keep=None):
    out=ix.copy()
    for j in range(1,N-1):
        for i in range(1,N-1):
            if not m[j,i] or (keep is not None and keep[j,i]): continue
            nb=[ix[j+a,i+b] for a,b in ((0,1),(1,0),(0,-1),(-1,0)) if m[j+a,i+b]]
            if nb and ix[j,i] not in nb and (hash((i*7,j*13))%10<7): out[j,i]=max(set(nb),key=nb.count)
    return out
def finish(v,m,ramp,over=()):
    ix=despeck(np.clip(np.rint(v),0,len(ramp)-1).astype(int),m)
    im=np.zeros((N,N,4),np.uint8); im[...,:3]=ramp[ix]; im[...,3]=255*m
    for mask,col in over: im[mask&m,:3]=hexs(col)[0]
    return im
def dist(m): return nd.distance_transform_edt(np.pad(m,1))[1:-1,1:-1]
RIMN=None
def rim(v,d,hi,mid,r=None,drop=1.6):
    if r is not None: hi=hi-drop*(noise(r,1.6)>.35)-.6*(noise(r,1.2)>1)
    v=np.where(d<=1.01,hi,v); return np.where((d>1.01)&(d<=2.01),np.maximum(v,mid),v)
def lines(r,m,n,length,start=11):   # wandering cracks/veins from near the edge inward
    out=np.zeros((N,N),bool)
    for _ in range(n):
        a=r.uniform(0,6.28); x,y=C+start*np.cos(a),C+start*np.sin(a); h=a+np.pi+r.uniform(-.6,.6)
        for s in range(length):
            j,i=int(round(y)),int(round(x))
            if 0<=j<N and 0<=i<N: out[j,i]=True
            x+=np.cos(h)*.8; y+=np.sin(h)*.8; h+=r.normal(0,.33)
            if r.random()<.05 and n<9: h+=r.choice([-1,1])*.9
    return out&m
# ---- asteroids
def a_void(r):  # A: the meteors already in the game, larger and with more shape
    m=lumpy(r); d=dist(m); f,c,_=facets(r,m,7,.8)
    v=2.6+f+.35*noise(r,.8)-.05*np.minimum(d,9); v=np.where(c<.9,v-1.1,v); v=crater(v,r,spots(r,[3.1,2,1.4]),.6,4.4); v=rim(v,d,6,4)
    e=(d<=1.01)&(noise(r,1.5)<-.3); v=np.where(e,5,v); return finish(v,m,hexs('1a1624 29243a 383149 463e5a 5a5170 7360a0 a18bd6'))
def a_moon(r):  # B: pale grey, many round craters
    m=lumpy(r,.9); d=dist(m); v=3.3+.45*noise(r,2.2)+.3*noise(r,.7); v=crater(v,r,spots(r,[4,2.7,2,1.5,1.4,1.1]),1.1,5.6); v=rim(v,d,5.6,4,r)
    return finish(v,m,hexs('2f2f3a 454552 5c5c69 757580 8f8f98 acacb2 cfcfd2'))
def a_end(r):   # C: end stone
    m=boulder(r); d=dist(m); f,c,_=facets(r,m,9,.7); v=3.6+f+.55*noise(r,.7); v=np.where(c<.8,1.6,v); v=crater(v,r,spots(r,[2,1.4,1.1]),1,5.3); v=rim(v,d,6,4.4,r)
    return finish(v,m,hexs('4a3f58 7d7460 a39a72 c0ba86 d5d196 e6e4ac f6f6cf'))
def a_endsq(r): # end stone cut as square as the obsidian: the one in use, for the End
    m=shard(r); d=dist(m); f,c,_=facets(r,m,8,.8); v=3.6+f+.5*noise(r,.7); v=np.where(c<.8,1.6,v); v=crater(v,r,spots(r,[2,1.4,1.1]),1,5.3); v=rim(v,d,6,4.4,r)
    return finish(v,m,hexs('4a3f58 7d7460 a39a72 c0ba86 d5d196 e6e4ac f6f6cf'))
def a_debris(r):# D: scorched rock with ancient-debris swirls showing through
    m=boulder(r); d=dist(m); f,c,_=facets(r,m,8,.7); v=2.6+f+.45*noise(r,.8); v=np.where(c<.8,.7,v)
    ov=[]; ring=np.zeros((N,N),bool); core=ring.copy(); bed=ring.copy()
    for x,y,R in spots(r,[4.2,3,3]):
        q=np.maximum(np.abs(dx-x),np.abs(dy-y)); q=np.where((np.abs(np.abs(dx-x)-np.abs(dy-y))<.8)&(q>R-.6),99,q)
        k=np.floor(q+.5); bed|=q<=R+.5; ring|=(q<=R+.5)&(k%2==(int(R)%2)); core|=q<.8
    v=rim(v,d,5.6,3.6,r)
    return finish(v,m,hexs('1f1414 33211f 4a302b 5f3f37 785246 966a59 bd8f78'),[(bed&(d>2),'3a2420'),(ring&(d>2),'a87c68'),(core&(d>2),'e0b9a0')])
def a_crystal(r):# E: near-black rock split by glowing crystal
    m=boulder(r); d=dist(m); f,c,_=facets(r,m,7,.7); v=2.1+f+.3*noise(r,.8); v=rim(v,d,5,3.2,r)
    ck=(c<1.05)&(d>1.5); br=ck&(noise(r,1.3)>.1); halo=nd.binary_dilation(ck)&~ck
    v=np.where(halo&(d>1.01),np.maximum(v,3),v)
    return finish(v,m,hexs('0f0e18 1b1928 28253a 39324f 4f4670 6d62a0'),[(ck,'b03ce0'),(br,'f29bff'),(br&(c<.45),'fff0ff')])
def a_ice(r):   # F: a comet: dark core, frost crust
    m=lumpy(r); d=dist(m); w=4.2+1.6*noise(r,2.4); ice=d<w; f,c,_=facets(r,m,8,.6)
    v=np.where(ice,5.2+f+.35*noise(r,.8)-.25*d,1.3+f+.35*noise(r,.8)); v=np.where(ice&(d>w-1),3,v); v=np.where((c<.8)&ice&(d>1),4,v); v=rim(v,d,7,5.4,r)
    return finish(v,m,hexs('1c2233 2a3347 3b4860 5679a0 7aa7cc 9ccbe6 c4e6f5 f0fcff'))
# ---- obsidian
OB='0a0713 120d1f 1c142e 291d42 3b2a5e 553e85 7d62b8'
def o_blocks(r,ramp=OB,cry=0,line=5):   # whole Minecraft obsidian blocks
    m=blocks(r); d=dist(m); bi=((dx+14)//4); bj=((dy+14)//4); u=(dx+14)%4; w=(dy+14)%4
    lev=r.uniform(-.5,.5,(9,9))[bj.astype(int)%9,bi.astype(int)%9]
    v=1.6+lev+.75*noise(r,.8); v=np.where((u<1)|(w<1),v-1,v); v=np.where((noise(r,.9)>1.35),3.6,v); v=rim(v,d,line,1,r)
    ov=[]
    if cry:
        t=(noise(r,.75)>1.15)&(d>1.5); ov=[(t,'7a14d6'),(t&(noise(r,.6)>.2),'c65cff')]
    return finish(v,m,hexs(ramp),ov)
def o_shard(r,ramp=OB,cry=0):   # volcanic glass: big flat faces with bright edges
    m=shard(r); d=dist(m); f,c,g=facets(r,m,8,1.3); v=1.9+f+.9*((dx*np.cos(g*2.4)+dy*np.sin(g*2.4))%9<1.1)*(f>.2); v=np.where(c<.75,4.2,v); v=np.where((c>=.75)&(c<1.6),v+.7,v); v=rim(v,d,6,2.4); v=np.where((d<=1.01)&(noise(r,1.6)<0),5,v)
    ov=[]
    if cry:
        sel=np.isin(g,r.permutation(8)[:3]); t=(c<.95)&nd.binary_dilation(sel)&(d>1.5); ov=[(nd.binary_dilation(t)&(d>1.5),'3d1378'),(t,'9a35ee'),(t&(noise(r,1)>.2),'e08cff')]
    return finish(v,m,hexs(ramp),ov)
ST={'A':(a_void,lambda r:o_shard(r)),'B':(a_moon,lambda r:o_blocks(r)),'C':(a_end,lambda r:o_blocks(r,cry=1)),
    'D':(a_debris,lambda r:o_shard(r,'0b0810 15101c 221829 33233b 4a3350 6b4c6e 9a7694')),'E':(a_crystal,lambda r:o_shard(r,cry=1)),'F':(a_ice,lambda r:o_blocks(r,'070a16 0d1224 161d38 212b50 32406e 4c6196 86a4d4',line=6))}
def sheet(k):
    s=np.zeros((72,144,4),np.uint8)
    for row,fn in enumerate(ST[k]):
        for c in range(4): s[row*36:row*36+36,c*36:c*36+36]=fn(np.random.default_rng(ord(k)*1000+row*100+c))
    return Image.fromarray(s).resize((288,144),0)
def meteors():   # void_meteors.png: the same two rocks, small (radius 18, 12, 7 px), 48 px cells
    global N,C,yy,xx,dx,dy,rr,th
    N,C=24,11.5; yy,xx=np.mgrid[0:N,0:N].astype(float); dx,dy=xx-C,yy-C; rr=np.hypot(dx,dy); th=np.arctan2(dy,dx)
    out=np.zeros((144,96,4),np.uint8)
    for size,(R,n) in enumerate(((9.6,6),(6.6,4),(4.1,3))):
        for c in range(4):
            r=np.random.default_rng(9000+size*10+c); m=rr<=R*1.22
            for k in range(8):
                a=k*np.pi/4+(0 if k%2==0 else r.uniform(-.42,.42)); m&=(dx*np.cos(a)+dy*np.sin(a))<=(R if k%2==0 else R*r.uniform(.9,1.25))
            m=clean(m); d=dist(m); pts=[]; gap=R*.8
            while len(pts)<n:
                gap*=.98
                p=r.uniform(-R,R,2)*.8
                if all(np.hypot(*(p-q))>gap for q in pts): pts.append(p)
            D=np.array([np.hypot(dx-p[0],dy-p[1]) for p in pts]); o=np.sort(D,0); idx=D.argmin(0); crack=o[1]-o[0]
            f=r.permutation(np.linspace(-1,1,n))[idx]
            v=3.7+.7*f+.45*noise(r,.7); v=np.where((crack<.8)&(d>1),2,v)
            for x,y,q in ([(*(r.uniform(-.45,.45,2)*R),1.5),(*(r.uniform(-.5,.5,2)*R),1)] if size==0 else [(*(r.uniform(-.35,.35,2)*R),1)] if size==1 else []):
                e=np.hypot(dx-x,dy-y); v=np.where((e>q)&(e<=q+1.05),5.2,v); v=np.where(e<=q,.8,v)
            v=rim(v,d,6,4.4,r)
            out[size*24:size*24+24,c*24:c*24+24]=finish(v,m,hexs('4a3f58 7d7460 a39a72 c0ba86 d5d196 e6e4ac f6f6cf'))
            v=1.9+1.2*f; v=np.where((crack<.8)&(d>1),3.8,v); v=rim(v,d,6,2.4); v=np.where((d<=1.01)&(noise(r,1.6)<0),5,v)
            out[72+size*24:96+size*24,c*24:c*24+24]=finish(v,m,hexs(OB))
    Image.fromarray(out).resize((192,288),0).save('meteors.png')
ST['use']=(a_endsq,ST['A'][1])
if __name__=='__main__' and sys.argv[1:]==['use']:   # the sheet in the mod: row 0 square end stone, row 1 A's obsidian
    s=np.zeros((72,144,4),np.uint8)
    for c in range(4):
        s[:36,c*36:c*36+36]=a_endsq(np.random.default_rng(65100+c)); s[36:,c*36:c*36+36]=ST['A'][1](np.random.default_rng(65100+c))
    Image.fromarray(s).resize((288,144),0).save('use.png'); meteors(); sys.exit()
if __name__=='__main__':
    ov=Image.new('RGBA',(288*2+12,(144+8)*3),(10,7,20,255))
    for n,k in enumerate('ABCDEF'):
        im=sheet(k); im.save(f'{k}.png'); ov.alpha_composite(im,((n%2)*300,(n//2)*152+4))
    ov.resize((ov.width*2,ov.height*2),0).save('all.png')
