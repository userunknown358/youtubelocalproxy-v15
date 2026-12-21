import sys,glob,json,os
sys.path.insert(0,'/home/claude/src/tools')
import protoc_java as P
dec=json.load(open('decoded.json'))
ext={x['num'] for x in json.load(open('exts.json'))}
# 17.03 wire kind per type id
def kind(t):
    base=t%1000
    if t>=51: t=t-51
    if t in (0,5,14,16+0) and False: pass
    return t
# type id -> wire class
WIRE={0:1,1:5,2:0,3:0,4:0,5:1,6:5,7:0,8:2,9:2,10:2,11:0,12:0,13:5,14:1,15:0,16:0,17:3}
def wire(t):
    if t>=51: t-=51
    if t>=18: return 2   # repeated/packed
    return WIRE.get(t)
PW={'string':2,'bytes':2,'bool':0,'int32':0,'uint32':0,'sint32':0,'int64':0,'uint64':0,'sint64':0,'fixed32':5,'sfixed32':5,'fixed64':1,'sfixed64':1,'float':5,'double':1}
cls_fields={}
for c,v in dec.items():
    if v['ok']: cls_fields[c]={f['num']:f for f in v['fields']}
files=[]
for pth in sorted(glob.glob('/home/claude/src/app/src/main/proto/*.proto')):
    files.append(P.parse(pth))
P.resolve(files)
rep=[]
def walk(msgs,prefix,fname):
    for m in msgs:
        name=prefix+m.name
        req=[]
        for f in m.fields:
            if f.resolved is None: continue
            kindf=f.resolved[0]
            if kindf=='scalar': w=PW.get(f.type_name)
            elif kindf=='enum': w=0
            else: w=2
            req.append((f.number,f.name,w,f.label))
        rep.append((fname,name,req))
        walk(m.messages,name+'.',fname)
for pf in files: walk(pf.messages,'',os.path.basename(pf.path) if hasattr(pf,'path') else '?')
out=[]
for fname,name,req in rep:
    real=[r for r in req if r[0]<1000000]
    big=[r for r in req if r[0]>=1000000]
    if not real: 
        out.append((fname,name,'ext-only',len(big),[])); continue
    cands=[]
    for c,fs in cls_fields.items():
        if all(n in fs and (fs[n]['type']>=0 and (wire(fs[n]['type'])==w or w is None)) for n,_,w,_ in real):
            cands.append(c)
    # candidates sorted by closeness (fewest extra fields)
    cands.sort(key=lambda c: len(cls_fields[c]))
    out.append((fname,name,'ok' if cands else 'NOMATCH',len(real),cands[:4]))
json.dump(out,open('verify.json','w'))
import collections
print(collections.Counter(o[2] for o in out))
for o in out:
    if o[2]=='NOMATCH': print(o[0],o[1],o[3])

print('=== detail')
for fname,name,req in rep:
    real=[r for r in req if r[0]<1000000]
    if not real: continue
    cands=[]
    for c,fs in cls_fields.items():
        if all(n in fs and (wire(fs[n]['type'])==w or w is None) for n,_,w,_ in real): cands.append(c)
    if cands: continue
    best=None
    for c,fs in cls_fields.items():
        sc=sum(1 for n,_,w,_ in real if n in fs and wire(fs[n]['type'])==w)
        sc-=0.001*len(fs)
        if best is None or sc>best[0]: best=(sc,c)
    c=best[1]; fs=cls_fields[c]
    miss=[(n,nm,w) for n,nm,w,_ in real if n not in fs]
    badw=[(n,nm,w,wire(fs[n]['type'])) for n,nm,w,_ in real if n in fs and wire(fs[n]['type'])!=w]
    print(fname,name,'best',c,'of',len(real),'missing',miss,'wire-mismatch',badw)
