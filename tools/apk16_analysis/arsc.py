import struct,sys
d=open('resources.arsc','rb').read()
u16=lambda o:struct.unpack_from('<H',d,o)[0]
u32=lambda o:struct.unpack_from('<I',d,o)[0]
def pool(o):
    # o = chunk start
    hs=u16(o+2); sc=u32(o+8); fl=u32(o+16); ss=u32(o+20)
    utf8=fl&0x100
    offs=[u32(o+hs+4*i) for i in range(sc)]
    out=[]
    for off in offs:
        p=o+ss+off
        if utf8:
            l=d[p]; p+=1
            if l&0x80: p+=1
            l2=d[p];p+=1
            if l2&0x80: l2=((l2&0x7f)<<8)|d[p];p+=1
            out.append(d[p:p+l2].decode('utf8','replace'))
        else:
            l=u16(p);p+=2
            out.append(d[p:p+l*2].decode('utf-16le','replace'))
    return out
def walk():
    # table header
    o=u16(2)
    o=u32(4) and 0
    pos=u16(2)  # header size
    pos=8+4  # ignore
    pos=u16(2)
    total=u32(4)
    pos=u16(2)
    res={}
    # global string pool
    p=u16(2)
    gp=pool(p); p+=u32(p+4)
    # package
    assert u16(p)==0x200
    pid=u32(p+8)
    hs=u16(p+2); end=p+u32(p+4)
    tsp=u32(p+268); ksp=u32(p+276)
    types=pool(p+tsp); keys=pool(p+ksp)
    q=p+hs
    while q<end:
        t=u16(q); h=u16(q+2); sz=u32(q+4)
        if t==0x201:
            tid=d[q+8]; cnt=u32(q+12); es=u32(q+16)
            for i in range(cnt):
                eo=u32(q+h+4*i)
                if eo==0xffffffff: continue
                e=q+es+eo
                key=u32(e+4)
                esize=u16(e)
                flags=u16(e+2)
                rid=(pid<<24)|(tid<<16)|i
                val=None
                if not flags&1:
                    vo=e+esize
                    vt=d[vo+3]; vd=u32(vo+4)
                    val=(vt,vd)
                res.setdefault(rid,[]).append((types[tid-1],keys[key],val,q))
        q+=sz
    return res,gp
if __name__=='__main__':
    res,gp=walk()
    import pickle;pickle.dump((res,gp),open('res.pkl','wb'))
    print(len(res))
