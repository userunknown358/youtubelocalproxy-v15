import sys,re
import os; sys.path.insert(0,os.path.join(os.path.dirname(os.path.abspath(__file__)),'..'))
from dexdis import *
pats=sys.argv[2:]
for f in sys.argv[1].split(','):
    dx=Dex(f)
    for mi,co,ins,n in dx.methods():
        try: ds=disasm(dx,ins,n)
        except Exception as e: continue
        for i,t in ds:
            if any(p in t for p in pats):
                print(f,dx.method(mi),'%04x'%i,t)
