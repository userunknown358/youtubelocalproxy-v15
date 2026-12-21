import re, struct, json, sys

def load_strings(path):
    d = open(path,'rb').read()
    n, off = struct.unpack_from('<II', d, 0x38)
    out = []
    for i in range(n):
        so, = struct.unpack_from('<I', d, off+4*i)
        p = so
        # uleb128 utf16 size
        sz=0; sh=0
        while True:
            b=d[p]; p+=1; sz |= (b&0x7f)<<sh; sh+=7
            if not b&0x80: break
        e = d.index(b'\0', p)
        raw = d[p:e]
        units=[]; j=0
        while j < len(raw):
            b=raw[j]
            if b<0x80: units.append(b); j+=1
            elif b&0xe0==0xc0: units.append(((b&0x1f)<<6)|(raw[j+1]&0x3f)); j+=2
            else: units.append(((b&0x0f)<<12)|((raw[j+1]&0x3f)<<6)|(raw[j+2]&0x3f)); j+=3
        out.append(units)
    return out

def decode_info(s, objs):
    i=0
    def nxt():
        nonlocal i
        c=s[i]; i+=1
        if c<0xd800: return c
        r=c&0x1fff; sh=13
        while True:
            c=s[i]; i+=1
            if c>=0xd800: r|=(c&0x1fff)<<sh; sh+=13
            else: return r|(c<<sh)
    flags=nxt(); fc=nxt()
    hdr=dict(flags=flags,fc=fc)
    if fc==0:
        oneofs=0
    else:
        oneofs=nxt(); hb=nxt(); mn=nxt(); mx=nxt(); ne=nxt(); mapc=nxt(); rep=nxt(); chk=nxt()
    op=oneofs*2
    fields=[]; lastgrp=-1
    for _ in range(fc):
        num=nxt(); tf=nxt(); t=tf&0xff
        f=dict(num=num,type=t,flags=tf&~0xff)
        if t>=51:
            f['oneof']=nxt()
            f['name']=objs[op] if op<len(objs) else None; op+=1
            if t in (51+9,51+17): f['cls']=objs[op]; op+=1
            elif t==51+12: f['enum']=objs[op]; op+=1
        else:
            if tf&0x1000:
                hbi=nxt(); f['hasbit']=hbi
                if hbi//32!=lastgrp:
                    lastgrp=hbi//32; op+=1
            f['name']=objs[op] if op<len(objs) else None; op+=1
            if t in (27,49): f['cls']=objs[op]; op+=1
            elif t in (12,30,44): f['enum']=objs[op]; op+=1
            elif t==50: f['map']=objs[op]; op+=1
        fields.append(f)
    hdr['consumed_all']=(i==len(s) or True, op==len(objs), i, len(s), op, len(objs))
    return hdr, fields

hdrre = re.compile(r'^\w+: .*\|\[[0-9a-f]+\] (\S+?)\.(\S+?):\(')
res={}
for idx,name in enumerate(['d.txt','d2.txt','d3.txt','d4.txt'],0):
    dexname=['classes.dex','classes2.dex','classes3.dex','classes4.dex'][idx]
    strs=load_strings('/home/claude/apk/'+dexname)
    cur=None; regs={}; arr=None; objs=[]; info=None; incall=False
    for line in open('/home/claude/'+name,encoding='utf-8',errors='replace'):
        if '|[' in line and ']' in line and ':(' in line and 'insns' not in line:
            m=re.search(r'\|\[[0-9a-f]+\] (\S+)\.(\S+?):\(',line)
            if m and not line.split('|')[0].strip().split(':')[1:] == []:
                pass
            if m: cur=(m.group(1),m.group(2)); regs={}; objs=[]; arr=None; continue
        if cur is None: continue
        m=re.search(r'\|[0-9a-f]+: const-string v(\d+), "(.*)" // string@([0-9a-f]+)',line)
        if m:
            regs[int(m.group(1))]=('s',int(m.group(3),16)); continue
        m=re.search(r'\|[0-9a-f]+: const(?:/\d+|/high16)? v(\d+), #int (-?\d+)',line)
        if m: regs[int(m.group(1))]=('i',int(m.group(2))); continue
        m=re.search(r'\|[0-9a-f]+: sget-object v(\d+), (\S+);\.(\S+):(\S+) //',line)
        if m: regs[int(m.group(1))]=('f',m.group(2)+'.'+m.group(3)); continue
        m=re.search(r'\|[0-9a-f]+: const-class v(\d+), (\S+) //',line)
        if m: regs[int(m.group(1))]=('c',m.group(2)); continue
        m=re.search(r'\|[0-9a-f]+: aput-object v(\d+), v(\d+), v(\d+)',line)
        if m:
            v=regs.get(int(m.group(1))); ix=regs.get(int(m.group(3)))
            if v:
                if ix and ix[0]=="i" and 0<=ix[1]<5000: k=ix[1]
                else: k=len(objs)
                while len(objs)<=k: objs.append(None)
                objs[k]=v
            continue
        if 'invoke-static' in line and '.newMessageInfo:(Ladqq;Ljava/lang/String;[Ljava/lang/Object;)' in line or ('invoke-static' in line and 'newMessageInfo:(L' in line and 'Ljava/lang/String;[Ljava/lang/Object;' in line):
            m=re.search(r'invoke-static \{v(\d+), v(\d+), v(\d+)\}',line)
            if m:
                sv=regs.get(int(m.group(2)))
                if sv and sv[0]=='s':
                    o=[]
                    for v in objs:
                        if v is None: o.append(None)
                        elif v[0]=='s': o.append(''.join(chr(c) for c in strs[v[1]]) if all(c<0xd800 for c in strs[v[1]]) else '?')
                        else: o.append(v[1] if v[0] in 'cf' else v[1])
                    res[cur[0]]=dict(info=strs[sv[1]],objs=o)
            continue
json.dump(res,open('/home/claude/work/raw.json','w'))
print(len(res))
