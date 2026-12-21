import sys,re
sys.path.insert(0,'.')
from pbinfo import *
def rd(u,p):
    r=0;sh=0
    while True:
        c=u[p];p+=1
        if c>=0xd800:
            r|=(c&0x1fff)<<sh;sh+=13
        else:
            r|=c<<sh;return r,p
def run(cls,fcount,out=sys.stdout):
    dx,ds=find(cls)
    names=[]
    for i,t in ds:
        m=re.match(r'const-string v\d+, "([A-Za-z_]\w{0,2})"$',t)
        if m: names.append(m.group(1))
        m=re.match(r'const-class v\d+, (L.*;)$',t)
        if m and m.group(1)!=cls+';' and 'Latwz' not in m.group(1): names.append('<'+m.group(1)+'>')
    for si in range(dx.sc):
        try:u=utf16units(mutf8(dx,si))
        except Exception:continue
        if len(u)>12 and u[1]==fcount and u[0] in (0,1,2,3):
            p=0;h=[]
            for _ in range(10):
                v,p=rd(u,p);h.append(v)
            res=[]
            hb=h[3];nm=names[hb:]
            k=0
            for _ in range(h[6]):
                fn,p=rd(u,p);ty,p=rd(u,p)
                t=ty&0xff
                # field types needing 2 ints? (oneof 0x3c: fn,ty,oneofcase)
                ex,p=rd(u,p) if True else (0,p)
                name=nm[k];k+=1
                if t in (0x1b,0x32,0x3b,0x3c,0x3a) or (t==0x3c): pass
                res.append((fn,hex(ty),ex,name))
            return h,res
if __name__=='__main__':
    h,res=run(sys.argv[1],int(sys.argv[2],0))
    print(h)
    for r in res: print(r)
