import sys,struct
sys.path.insert(0,'/home/claude/work/proxysrc/tools')
from dexdis import *
def mutf8_units(b):
    out=[];i=0
    while i<len(b):
        c=b[i]
        if c<0x80: out.append(c);i+=1
        elif c&0xE0==0xC0: out.append(((c&0x1F)<<6)|(b[i+1]&0x3F));i+=2
        else: out.append(((c&0x0F)<<12)|((b[i+1]&0x3F)<<6)|(b[i+2]&0x3F));i+=3
    return out
def raw_string_units(dx,idx):
    o=dx.u32(dx.so+4*idx);_,o=dx.uleb(o);e=dx.d.index(b'\0',o)
    return mutf8_units(dx.d[o:e])
class Rd:
    def __init__(s,u):s.u=u;s.p=0
    def nxt(s):
        c=s.u[s.p];s.p+=1
        if c<0xD800:return c
        r=c&0x1FFF;sh=13
        while True:
            c=s.u[s.p];s.p+=1
            if c>=0xD800: r|=(c&0x1FFF)<<sh;sh+=13
            else: r|=c<<sh;break
        return r
TYPES={0:'double',1:'float',2:'int64',3:'uint64',4:'int32',5:'fixed64',6:'fixed32',7:'bool',8:'string',9:'MSG',10:'bytes',11:'uint32',12:'enum',13:'sint32',14:'sint64',15:'sfixed32',16:'sfixed64',17:'group',18:'double[]',27:'MSG[]',50:'map'}
def decode(dx,cls):
    # find info string via dynamicMethod const-string longest starting with \x01
    info=None
    for mi,co,ins,n in dx.methods():
        if dx.method(mi).startswith(cls+'->dynamicMethod'):
            d=dx.d
            for i,t in disasm(dx,ins,n):pass
            # scan const-string ops to find candidate
            import re
            i=0
            while i<n:
                o=ins+2*i;u=struct.unpack_from('<H',d,o)[0];op=u&0xff
                if op in(0x1a,0x1b):
                    idx=struct.unpack_from('<H',d,o+2)[0] if op==0x1a else struct.unpack_from('<I',d,o+2)[0]
                    us=raw_string_units(dx,idx)
                    if len(us)>8 and us[0] in(0,1,2,3) and us[1]>0 and us[1]<80 and max(us)>200 :
                        info=us
                    i+=2 if op==0x1a else 3
                else:
                    f,l=FMT.get(op,('?',1));i+=l
    if not info:return None
    r=Rd(info)
    flags=r.nxt();fc=r.nxt()
    oneof=r.nxt();hasb=r.nxt();mn=r.nxt();mx=r.nxt();ne=r.nxt();mp=r.nxt();rep=r.nxt();chk=r.nxt()
    ents=[]
    for _ in range(ne):
        num=r.nxt();t=r.nxt();typ=t&0xFF
        extra=[]
        if typ in range(51,69): extra=[r.nxt()]   # oneof: object idx
        elif typ==9 or typ==10 or typ==12 or 0<=typ<=17:
            if t&0x1000 or True: extra=[r.nxt()]
        ents.append((num,t,typ,extra))
    return dict(flags=flags,fc=fc,oneof=oneof,hasb=hasb,mn=mn,mx=mx,ne=ne,ents=ents,rest=info[r.p:])
if __name__=='__main__':
    dx=Dex(sys.argv[1])
    for cls in sys.argv[2:]:
        res=decode(dx,cls)
        print(cls,res and {k:v for k,v in res.items() if k!='ents'})
        if res:
            for e in res['ents']:print('  ',e[0],hex(e[1]),TYPES.get(e[2],e[2]),e[3])
