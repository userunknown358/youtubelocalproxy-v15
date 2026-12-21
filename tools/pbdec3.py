import sys,re,struct
sys.path.insert(0,'.')
from pbinfo import *
from pbdec2 import rd
def info(cls):
    for f in ['classes.dex','classes2.dex','classes3.dex','classes4.dex']:
        dx=Dex(f)
        for mi,co,ins,n in dx.methods():
            m=dx.method(mi)
            if m.startswith(cls+';->dynamicMethod'):
                ds=disasm(dx,ins,n)
                names=[];last=None
                for i,t in ds:
                    off=ins+2*i
                    op=dx.d[off]
                    if op==0x1a:
                        idx=struct.unpack_from('<H',dx.d,off+2)[0]
                        s=mutf8(dx,idx)
                        if re.match(r'^[A-Za-z_]\w{0,2}$',s): names.append(s)
                        else: last=s
                    elif op==0x1b:
                        idx=struct.unpack_from('<I',dx.d,off+2)[0]
                        s=mutf8(dx,idx)
                        if re.match(r'^[A-Za-z_]\w{0,2}$',s): names.append(s)
                        else: last=s
                    m2=re.match(r'const-class v\d+, (L.*;)$',t)
                    if m2 and m2.group(1)!=cls+';' and 'Latwz' not in m2.group(1): names.append('<'+m2.group(1)+'>')
                return names,last
def decode(cls):
    names,last=info(cls)
    u=utf16units(last);p=0;h=[]
    for _ in range(10):
        v,p=rd(u,p);h.append(v)
    nm=names[h[3]:]
    out=[];k=0
    for _ in range(h[6]):
        fn,p=rd(u,p);ty,p=rd(u,p)
        ex=None
        if ty&0x1000 or (ty&0xff) in (0x3b,0x3c,0x3a): ex,p=rd(u,p)
        t=ty&0xff
        name=nm[k];k+=1
        extra=None
        pass
        out.append((fn,hex(ty),ex,name))
    return h,out
if __name__=='__main__':
    for cls in sys.argv[1:]:
        h,o=decode(cls)
        print('=====',cls,h)
        for e in o: print('  ',e)
