import json,sys
r=json.load(open('raw.json'))
def dec(cls):
    v=r[cls]; s=v['info']; objs=v['objs']
    i=0
    def nxt():
        nonlocal i
        c=s[i]; i+=1
        if c<0xd800: return c
        x=c&0x1fff; sh=13
        while True:
            c=s[i]; i+=1
            if c>=0xd800: x|=(c&0x1fff)<<sh; sh+=13
            else: return x|(c<<sh)
    flags=nxt();fc=nxt();oneofs=nxt();hb=nxt();mn=nxt();mx=nxt();ne=nxt();mapc=nxt();rep=nxt();chk=nxt()
    op=oneofs*2+hb
    out=[]
    for _ in range(fc):
        num=nxt(); tf=nxt(); t=tf&0xff
        f=dict(num=num,t=t)
        if t>=51:
            f['oneof']=nxt(); 
            if t in (60,63,68): f['cls']=objs[op]; op+=1   # message/group in oneof
            else: pass
        else:
            if tf&0x1000: nxt()
            f['name']=objs[op]; op+=1
            if t in (27,49): f['cls']=objs[op]; op+=1
            elif t in (12,30,44): f['enum']=objs[op]; op+=1
        out.append(f)
    return out,(i,len(s),op,len(objs))
if __name__=='__main__':
    for c in sys.argv[1:]:
        o,chk=dec(c); print(c,chk)
        for f in o: print(' ',f)
