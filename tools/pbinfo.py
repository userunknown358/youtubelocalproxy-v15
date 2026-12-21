import sys,re
sys.path.insert(0,'.')
from dexdis import *
def mutf8(dx,i):
    o=dx.u32(dx.so+4*i);_,o=dx.uleb(o);e=dx.d.index(b'\0',o)
    b=dx.d[o:e].replace(b'\xc0\x80',b'\x00')
    return b.decode('utf-8','surrogatepass') if True else ''
def utf16units(s):
    u=[]
    for ch in s:
        c=ord(ch)
        if c>=0x10000:
            c-=0x10000;u+= [0xd800+(c>>10),0xdc00+(c&0x3ff)]
        else:u.append(c)
    return u
def find(cls):
    for f in ['classes.dex','classes2.dex','classes3.dex','classes4.dex']:
        dx=Dex(f)
        for mi,co,ins,n in dx.methods():
            m=dx.method(mi)
            if m.startswith(cls+';->dynamicMethod'):
                ds=disasm(dx,ins,n)
                return dx,ds
def decode(cls):
    dx,ds=find(cls)
    objs=[];strs=[]
    # collect const-string / const-class in order of appearance after array creation
    seq=[]
    for i,t in ds:
        m=re.match(r'const-string v\d+, (.*)$',t)
        if m: seq.append(('s',i,t))
        m=re.match(r'const-class v\d+, (L.*;)$',t)
        if m: seq.append(('c',m.group(1),t))
    return dx,ds
if __name__=='__main__':
    cls=sys.argv[1]
    dx,ds=find(cls)
    # find info string: the last const-string with len>8 following newMessageInfo; re-extract raw by index
    # parse names/classes from the disasm (before the info string)
    objs=[];info=None
    import ast
    for i,t in ds:
        m=re.match(r'const-string v\d+, "(.*)"$',t)
        if m:
            s=m.group(1)
            if len(s)<=3 and re.match(r'^[A-Za-z_]\w*$',s): objs.append(s)
            else: info=('?',i)
        m=re.match(r'const-class v\d+, (L.*;)$',t)
        if m and 'Latwz' not in m.group(1) and m.group(1)!=cls+';': objs.append('<'+m.group(1)+'>')
    # raw info string: look through string pool for one that matches disasm text prefix
    # find string whose first units are in header form
    cand=[]
    for si in range(dx.sc):
        try: s=mutf8(dx,si)
        except Exception: continue
        u=utf16units(s)
        if len(u)>=10 and u[0] in (0,1,2,3) and u[1]<200 and any(x in (0x1409,0x1008,0x1004,0x1007,0x1000,0x100a,0x1009,0x1003,0x1002,0x143c,0x103c,0x41b,0x1b,0x100b,0x100c) for x in u[10:]):
            cand.append((si,u))
    print('objs',objs)
    print(len(cand),'candidate info strings')
    for si,u in cand:
        print(si,u[:40])
