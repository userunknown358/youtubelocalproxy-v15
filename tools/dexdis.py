import struct,sys
class Dex:
    def __init__(s,path):
        s.d=d=open(path,'rb').read()
        u32=lambda o:struct.unpack_from('<I',d,o)[0]
        s.u32=u32
        (s.sc,s.so)=(u32(56),u32(60));(s.tc,s.to)=(u32(64),u32(68));(s.pc,s.po)=(u32(72),u32(76))
        (s.fc,s.fo)=(u32(80),u32(84));(s.mc,s.mo)=(u32(88),u32(92));(s.cc,s.co)=(u32(96),u32(100))
        s._str={}
    def uleb(s,o):
        r=0;sh=0
        while True:
            b=s.d[o];o+=1;r|=(b&0x7f)<<sh;sh+=7
            if not b&0x80:return r,o
    def string(s,i):
        if i in s._str:return s._str[i]
        o=s.u32(s.so+4*i);_,o=s.uleb(o);e=s.d.index(b'\0',o)
        v=s.d[o:e].decode('utf8','replace');s._str[i]=v;return v
    def type(s,i):return s.string(s.u32(s.to+4*i))
    def proto(s,i):
        sh,r,po=struct.unpack_from('<III',s.d,s.po+12*i)
        ps=''
        if po:
            n=s.u32(po);ps=','.join(s.type(struct.unpack_from('<H',s.d,po+4+2*k)[0]) for k in range(n))
        return '(%s)%s'%(ps,s.type(r))
    def method(s,i):
        c,p,n=struct.unpack_from('<HHI',s.d,s.mo+8*i)
        return '%s->%s%s'%(s.type(c),s.string(n),s.proto(p))
    def field(s,i):
        c,t,n=struct.unpack_from('<HHI',s.d,s.fo+8*i)
        return '%s->%s:%s'%(s.type(c),s.string(n),s.type(t))
    def methods(s):
        """yield (class, name, proto, code_off, insns_off, insns_units)"""
        for ci in range(s.cc):
            o=s.co+32*ci
            cls,acc,sup,ifs,src,ann,cd,sv=struct.unpack_from('<8I',s.d,o)
            if not cd:continue
            sf,o2=s.uleb(cd);ifc,o2=s.uleb(o2);dm,o2=s.uleb(o2);vm,o2=s.uleb(o2)
            for _ in range(sf+ifc):
                _,o2=s.uleb(o2);_,o2=s.uleb(o2)
            for cnt in (dm,vm):
                mi=0
                for _ in range(cnt):
                    dlt,o2=s.uleb(o2);mi+=dlt;_,o2=s.uleb(o2);co,o2=s.uleb(o2)
                    if co:
                        n=s.u32(co+12)
                        yield mi,co,co+16,n
OPN={0x32:'if-eq',0x33:'if-ne',0x34:'if-lt',0x35:'if-ge',0x36:'if-gt',0x37:'if-le',0x38:'if-eqz',0x39:'if-nez',0x3a:'if-ltz',0x3b:'if-gez',0x3c:'if-gtz',0x3d:'if-lez',
0x0a:'move-result',0x0c:'move-result-object',0x0e:'return-void',0x0f:'return',0x11:'return-object',0x12:'const/4',0x13:'const/16',0x14:'const',0x15:'const/high16',0x1a:'const-string',0x1b:'const-string/jumbo',0x1c:'const-class',0x1f:'check-cast',0x20:'instance-of',0x22:'new-instance',0x28:'goto',0x29:'goto/16',0x01:'move',0x07:'move-object',0x00:'nop',0x6e:'invoke-virtual',0x6f:'invoke-super',0x70:'invoke-direct',0x71:'invoke-static',0x72:'invoke-interface',0x74:'invoke-virtual/range',0x75:'invoke-super/range',0x76:'invoke-direct/range',0x77:'invoke-static/range',0x78:'invoke-interface/range',0x21:'array-length',0x23:'new-array',0x2b:'packed-switch',0x2c:'sparse-switch',0x27:'throw',0x02:'move/from16',0x08:'move-object/from16',0x1d:'monitor-enter',0x1e:'monitor-exit',0x0d:'move-exception'}
for i,n in enumerate(['iget','iget-wide','iget-object','iget-boolean','iget-byte','iget-char','iget-short','iput','iput-wide','iput-object','iput-boolean','iput-byte','iput-char','iput-short']):OPN[0x52+i]=n
for i,n in enumerate(['sget','sget-wide','sget-object','sget-boolean','sget-byte','sget-char','sget-short','sput','sput-wide','sput-object','sput-boolean','sput-byte','sput-char','sput-short']):OPN[0x60+i]=n
FMT={}
def setf(r,f):
    for x in r:FMT[x]=f
setf([0x00,0x0e],('10x',1));setf([0x01,0x04,0x07,0x21]+list(range(0x7b,0x90))+list(range(0xb0,0xd0)),('12x',1))
setf([0x0a,0x0b,0x0c,0x0d,0x0f,0x10,0x11,0x1d,0x1e,0x27],('11x',1));setf([0x12],('11n',1));setf([0x28],('10t',1))
setf([0x02,0x05,0x08],('22x',2));setf([0x13,0x16],('21s',2));setf([0x15,0x19],('21h',2));setf([0x1a,0x1c,0x1f,0x22]+list(range(0x60,0x6e))+[0xfe,0xff],('21c',2))
setf(list(range(0x38,0x3e)),('21t',2));setf([0x29],('20t',2));setf([0x20,0x23]+list(range(0x52,0x60)),('22c',2));setf(list(range(0x32,0x38)),('22t',2))
setf(list(range(0x2d,0x32))+list(range(0x44,0x52))+list(range(0x90,0xb0)),('23x',2));setf(list(range(0xd0,0xd8)),('22s',2));setf(list(range(0xd8,0xe3)),('22b',2))
setf([0x03,0x06,0x09],('32x',3));setf([0x14,0x17],('31i',3));setf([0x1b],('31c',3));setf([0x26,0x2b,0x2c],('31t',3));setf([0x2a],('30t',3))
setf([0x24]+list(range(0x6e,0x73))+[0xfc],('35c',3));setf([0x25]+list(range(0x74,0x79))+[0xfd],('3rc',3));setf([0x18],('51l',5));setf([0xfa],('45cc',4));setf([0xfb],('4rcc',4))
def s8(x):return x-256 if x>=128 else x
def s16(x):return x-65536 if x>=32768 else x
def disasm(dx,start,units,label=None):
    d=dx.d;i=0;out=[]
    while i<units:
        o=start+2*i
        u=struct.unpack_from('<H',d,o)[0];op=u&0xff
        if u in(0x100,0x200,0x300) and op==0:
            sz=struct.unpack_from('<H',d,o+2)[0]
            n={0x100:4+sz*2,0x200:2+sz*4,0x300:4+((struct.unpack_from('<I',d,o+4)[0]*sz+1)//2 if False else ((struct.unpack_from('<H',d,o+2)[0]*struct.unpack_from('<I',d,o+4)[0]+1)//2))}[u]
            out.append((i,'.payload')); i+=n;continue
        f,l=FMT.get(op,('?',1))
        name=OPN.get(op,'op%02x'%op)
        w=[struct.unpack_from('<H',d,o+2*k)[0] for k in range(l)]
        A=(u>>8)&0xf;B=(u>>12)&0xf;AA=u>>8
        t=''
        if f=='21c':
            idx=w[1]
            t='v%d, %s'%(AA, dx.string(idx) if op==0x1a else dx.type(idx) if op in(0x1c,0x1f,0x22) else dx.field(idx))
            if op==0x1a:t='v%d, "%s"'%(AA,dx.string(idx))
        elif f=='22c':
            idx=w[1];t='v%d, v%d, %s'%(A,B, dx.type(idx) if op in(0x20,0x23) else dx.field(idx))
        elif f=='35c':
            cnt=B;regs=[w[2]&0xf,(w[2]>>4)&0xf,(w[2]>>8)&0xf,(w[2]>>12)&0xf,A][:cnt]
            t='{%s}, %s'%(','.join('v%d'%r for r in regs),dx.method(w[1]) if op!=0x24 else dx.type(w[1]))
        elif f=='3rc':t='{v%d..v%d}, %s'%(w[2],w[2]+AA-1,dx.method(w[1]))
        elif f=='11n':t='v%d, %d'%(A,(B^8)-8)
        elif f=='21s':t='v%d, %d'%(AA,s16(w[1]))
        elif f=='21h':t='v%d, %#x0000'%(AA,w[1])
        elif f=='31i':t='v%d, %#x'%(AA,w[1]|(w[2]<<16))
        elif f=='21t':t='v%d, :%+d'%(AA,s16(w[1]))
        elif f=='22t':t='v%d, v%d, :%+d'%(A,B,s16(w[1]))
        elif f=='10t':t=':%+d'%s8(AA)
        elif f=='11x':t='v%d'%AA
        elif f=='12x':t='v%d, v%d'%(A,B)
        elif f=='23x':t='v%d, v%d, v%d'%(AA,w[1]&0xff,w[1]>>8)
        elif f=='22b':t='v%d, v%d, %d'%(AA,w[1]&0xff,s8(w[1]>>8))
        elif f=='22s':t='v%d, v%d, %d'%(A,B,s16(w[1]))
        elif f=='31t':t='v%d, :%+d'%(AA,w[1]|(w[2]<<16))
        elif f=='22x':t='v%d, v%d'%(AA,w[1])
        out.append((i,'%s %s'%(name,t)))
        i+=l
    return out
if __name__=='__main__':
    dex=Dex(sys.argv[1]);off=int(sys.argv[2],16)
    for mi,co,ins,n in dex.methods():
        if ins<=off<ins+2*n:
            print(dex.method(mi),'units',n,'code@',hex(co))
            for i,t in disasm(dex,ins,n):print('%04x: %s'%(i,t))
