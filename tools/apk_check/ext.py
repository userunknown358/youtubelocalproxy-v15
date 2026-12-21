import re,json
exts=[]
for fn in ['d.txt','d2.txt','d3.txt','d4.txt','d5.txt','d6.txt']:
    cur=None; num=None; cls=None; kind=None; regs={}
    for line in open('/home/claude/'+fn,encoding='utf-8',errors='replace'):
        m=re.search(r'\|\[[0-9a-f]+\] (\S+)\.<clinit>:\(\)V',line)
        if m: cur=m.group(1); num=None; cls=None; kind=None; regs={}; continue
        if cur is None:
            continue
        if re.search(r'\|\[[0-9a-f]+\] \S+\.\S+:\(',line) and '<clinit>' not in line: cur=None; continue
        m=re.search(r'\|[0-9a-f]+: const v(\d+), #float \S+ // #([0-9a-f]+)',line)
        if m: regs[int(m.group(1))]=int(m.group(2),16); continue
        m=re.search(r'\|[0-9a-f]+: const(?:/16|/4)? v(\d+), #int (-?\d+)',line)
        if m: regs[int(m.group(1))]=int(m.group(2)); continue
        m=re.search(r'const-class v(\d+), (\S+);? //',line)
        if m: cls=m.group(2); continue
        m=re.search(r'invoke-static(?:/range)? \{([^}]*)\}, Ladpf;\.new(\w*)GeneratedExtension',line)
        if m:
            kind=m.group(2)
            args=[a.strip() for a in m.group(1).replace(' ..',',').split(',')]
            # number is 5th arg (index 4) for singular/repeated
            if '..' in m.group(1):
                a=m.group(1).split('..'); s=int(a[0].strip()[1:]); args=['v%d'%(s+i) for i in range(7)]
            try: num=regs.get(int(args[4][1:]))
            except Exception: num=None
            continue
        m=re.search(r'sput-object v\d+, L(\S+?);\.(\w+):L\w+; ',line)
        if m and num is not None:
            exts.append(dict(cls=m.group(1).replace('/','.'),name=m.group(2),num=num,msg=cls,kind=kind)); num=None; cls=None
json.dump(exts,open('exts.json','w'))
print(len(exts))
