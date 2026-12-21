import struct,sys,pickle
res,gp=pickle.load(open('res.pkl','rb'))   # produced by: python3 arsc.py (in the dir holding resources.arsc)
d=open(sys.argv[1],'rb').read()
u16=lambda o:struct.unpack_from('<H',d,o)[0]
u32=lambda o:struct.unpack_from('<I',d,o)[0]
def pool(o):
    hs=u16(o+2); sc=u32(o+8); fl=u32(o+16); ss=u32(o+20)
    utf8=fl&0x100
    out=[]
    for i in range(sc):
        off=u32(o+hs+4*i);p=o+ss+off
        if utf8:
            l=d[p];p+=1
            if l&0x80:p+=1
            l2=d[p];p+=1
            if l2&0x80:l2=((l2&0x7f)<<8)|d[p];p+=1
            out.append(d[p:p+l2].decode('utf8','replace'))
        else:
            l=u16(p);p+=2;out.append(d[p:p+2*l].decode('utf-16le'))
    return out
ANAMES={0x10100f4:'layout_width',0x10100f5:'layout_height',0x10100f6:'layout_margin',0x10100f7:'layout_marginLeft',0x10100f8:'layout_marginTop',0x10100f9:'layout_marginRight',0x10100fa:'layout_marginBottom',0x10100d5:'padding',0x10100d6:'paddingLeft',0x10100d7:'paddingTop',0x10100d8:'paddingRight',0x10100d9:'paddingBottom',0x10103b3:'layout_marginStart',0x10103b4:'layout_marginEnd',0x10103b5:'paddingStart',0x10103b6:'paddingEnd',0x10100d0:'id',0x10100f2:'layout',0x10100f3:'layout_x',0x10100ab:'visibility?',0x10100c4:'orientation',0x10100d4:'background',0x10100dc:'clipToPadding?',0x10100eb:'layout_gravity',0x1010119:'src?',0x101011d:'scaleX?',0x1010034:'textAppearance',0x1010097:'textStyle',0x1010098:'textColor',0x1010001:'?',0x10101a5:'?',0x1010095:'textSize',0x101011f:'maxWidth',0x1010120:'maxHeight',0x1010125:'?',0x10101ff:'?',0x1010109:'?'}
o=8;strs=[];rmap=[]
depth=0
def rname(v):
    l=res.get(v)
    return ('%s/%s'%(l[0][0],l[0][1])) if l else hex(v)
while o<len(d):
    t=u16(o);sz=u32(o+4)
    if t==0x1:strs=pool(o)
    elif t==0x180:
        rmap=[u32(o+8+4*i) for i in range((sz-8)//4)]
    elif t==0x102:
        ns=u32(o+16);name=strs[u32(o+20)]
        ac=u16(o+28);
        print('  '*depth+'<'+name)
        for i in range(ac):
            a=o+36+20*i
            an=u32(a+4);nm=u32(a+4);vt=d[a+15];vd=u32(a+16)
            aname=strs[nm] if nm<len(strs) and strs[nm] else ('attr_%x'%rmap[nm] if nm<len(rmap) else '?')
            aname=ANAMES.get(rmap[nm] if nm<len(rmap) else 0, aname)
            if rmap and nm<len(rmap) and nm<len(strs):
                pass
            if vt==1: v='@'+rname(vd)
            elif vt==2: v='?'+rname(vd)
            elif vt==3: v='"%s"'%strs[vd]
            elif vt==0x10: v=str(vd)
            elif vt==0x12: v=str(bool(vd))
            elif vt==5:
                unit=vd&0xf; mult=[0.00390625,3.051758E-5,1.192093E-7,4.656613E-10][(vd>>4)&3]
                sv=vd&0xffffff00
                if sv>=0x80000000: sv-=1<<32
                v='%g%s'%(round(sv*mult,2),['px','dp','sp','pt','in','mm'][unit] if unit<6 else unit)
            elif vt==4: v='%g'%struct.unpack('<f',struct.pack('<I',vd))[0]
            elif vt==6: v='frac%x'%vd
            else: v='%x/%x'%(vt,vd)
            print('  '*depth+'   '+aname+'='+v)
        depth+=1
    elif t==0x103:
        depth-=1
    o+=sz
