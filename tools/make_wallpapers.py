# Generates the three built-in Home wallpapers (original procedural art, no third-party images).
# Usage: python3 tools/make_wallpapers.py  (writes w_gunung.jpg, w_bukit.jpg, w_gurun.jpg; copy to launcher/src/main/assets/wall-*.jpg)
import numpy as np
from PIL import Image, ImageFilter
W,H=1920,1080
Y,X=np.mgrid[0:H,0:W].astype(np.float32)
def lerp(a,b,t):return a+(b-a)*t
def C(*c):return np.array(c,np.float32)/255
def ridge(seed,base,amp,octaves=6,rough=0.5,scale=1.0):
    r=np.random.default_rng(seed);x=np.arange(W,dtype=np.float32)/W
    y=np.zeros(W,np.float32);a=amp;f=1.5*scale
    for _ in range(octaves):
        y+=a*np.sin(2*np.pi*(f*x+r.random()))+a*0.5*np.sin(2*np.pi*(f*1.7*x+r.random()));a*=rough;f*=2.1
    return base*H+y*H
def sky(top,bottom,curve=1.0):
    t=(Y/H)**curve;return lerp(top[None,None,:],bottom[None,None,:],t[...,None])
def put(img,mask,color,alpha=1.0):
    m=mask[...,None].astype(np.float32)*alpha;return img*(1-m)+color[None,None,:]*m
def glow(img,cx,cy,r,color,strength):
    d=np.sqrt((X-cx*W)**2+(Y-cy*H)**2)/(r*H);a=np.exp(-d*d)*strength
    return img*(1-a[...,None])+color[None,None,:]*a[...,None]
def disc(img,cx,cy,r,color):
    d=np.sqrt((X-cx*W)**2+(Y-cy*H)**2);m=np.clip(r*H-d+1,0,1);return put(img,m,color)
def crescent(img,cx,cy,r,color,off=0.32):
    d1=np.sqrt((X-cx*W)**2+(Y-cy*H)**2);d2=np.sqrt((X-(cx+off*r*H/W)*W)**2+(Y-(cy-0.12*r)*H)**2)
    m=np.clip(r*H-d1+1,0,1)*np.clip(d2-r*H*0.92+1,0,1);return put(img,m,color)
def stars(img,seed,n,maxy,color):
    r=np.random.default_rng(seed)
    for _ in range(n):
        x=int(r.random()*W);y=int(r.random()**1.6*maxy*H);b=0.25+0.6*r.random()
        img[y:y+2,x:x+2]=img[y:y+2,x:x+2]*(1-b)+color*b
    return img
def mist(img,y0,h,color,strength):
    a=np.exp(-((Y-y0*H)/(h*H))**2)*strength;return img*(1-a[...,None])+color[None,None,:]*a[...,None]
def finish(img,name,seed):
    v=1-0.28*(((X/W-0.5)**2+(Y/H-0.5)**2)*1.7);img=img*v[...,None]
    img+=np.random.default_rng(seed).normal(0,0.005,img.shape)
    Image.fromarray((np.clip(img,0,1)*255).astype(np.uint8)).save(name,quality=93)

# 1. Gunung senja (blue-teal layered ranges, moon)
img=sky(C(9,14,28),C(46,78,96),1.3)
img=glow(img,0.56,0.30,0.55,C(120,150,160),0.35)
img=stars(img,1,140,0.45,C(230,236,240))
img=disc(img,0.56,0.25,0.04,C(232,236,226));img=glow(img,0.56,0.25,0.12,C(200,215,210),0.25)
layers=[(11,0.50,0.035,C(52,80,98)),(12,0.58,0.045,C(38,60,78)),(13,0.66,0.05,C(27,44,60)),(14,0.75,0.05,C(18,30,44)),(15,0.86,0.04,C(11,18,28))]
for i,(s,b,a,c) in enumerate(layers):
    img=put(img,Y>ridge(s,b,a)[None,:],c)
    img=mist(img,b+0.03,0.035,C(90,120,135),0.22 if i<4 else 0)
finish(img,'w_gunung.jpg',1)

# 2. Bukit hijau subuh (soft green hills, dawn glow)
img=sky(C(14,24,30),C(120,140,120),1.6)
img=glow(img,0.56,0.62,0.6,C(214,196,150),0.45)
img=disc(img,0.56,0.55,0.035,C(246,232,200))
hills=[(21,0.56,0.03,C(70,96,84)),(22,0.63,0.035,C(52,78,66)),(23,0.71,0.04,C(36,58,48)),(24,0.80,0.035,C(24,40,33)),(25,0.90,0.03,C(14,24,20))]
for i,(s,b,a,c) in enumerate(hills):
    img=put(img,Y>ridge(s,b,a,octaves=4,rough=0.4,scale=0.6)[None,:],c)
    img=mist(img,b+0.025,0.03,C(160,170,150),0.25 if i<4 else 0)
finish(img,'w_bukit.jpg',2)

# 3. Gurun malam (warm dunes, crescent, stars)
img=sky(C(12,12,24),C(70,50,58),1.4)
img=stars(img,3,260,0.6,C(240,235,225))
img=glow(img,0.56,0.24,0.18,C(240,220,180),0.18)
img=crescent(img,0.56,0.24,0.045,C(244,228,190))
dunes=[(31,0.62,0.03,C(92,62,56)),(32,0.70,0.04,C(70,46,44)),(33,0.80,0.045,C(48,32,32)),(34,0.91,0.03,C(28,20,22))]
for s,b,a,c in dunes:
    img=put(img,Y>ridge(s,b,a,octaves=3,rough=0.35,scale=0.5)[None,:],c)
finish(img,'w_gurun.jpg',3)
