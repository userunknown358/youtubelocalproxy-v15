import json,sys
sys.argv=['x']
exec(open('extract.py').read().split("hdrre")[0])
raw=json.load(open('raw.json'))
ok=bad=0; out={}
for cls,v in raw.items():
    try:
        h,f=decode_info(v['info'],v['objs'])
        c=h['consumed_all']
        good = (c[2]==c[3])
        if good: ok+=1
        else: bad+=1
        out[cls]=dict(fields=f,ok=good)
    except Exception as e:
        bad+=1; out[cls]=dict(fields=[],ok=False,err=str(e))
print(ok,bad)
json.dump(out,open('decoded.json','w'))
