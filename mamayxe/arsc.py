"""Read-only parser for resources.arsc (names, ids, file paths)."""
import struct
def u16(b,o): return struct.unpack_from('<H',b,o)[0]
def u32(b,o): return struct.unpack_from('<I',b,o)[0]
def strings(b,o):
    typ,hs,size=struct.unpack_from('<HHI',b,o); assert typ==1,hex(typ)
    n,ns,flags,ss,sts=struct.unpack_from('<IIIII',b,o+8)
    out=[]
    for i in range(n):
        p=o+ss+u32(b,o+hs+4*i)
        if flags&0x100:
            c=b[p];p+=1
            if c&0x80: p+=1
            l=b[p];p+=1
            if l&0x80: l=((l&0x7f)<<8)|b[p];p+=1
            out.append(b[p:p+l].decode('utf-8','surrogatepass'))
        else:
            l=u16(b,p);p+=2
            if l&0x8000: l=((l&0x7fff)<<16)|u16(b,p);p+=2
            out.append(b[p:p+2*l].decode('utf-16le','surrogatepass'))
    return out,size,flags
def parse(b):
    typ,hs,size=struct.unpack_from('<HHI',b,0); assert typ==2 and size==len(b)
    gl,gs,_=strings(b,hs); o=hs+gs
    res=[]   # (id,type,name,config bytes,valuetype,data,simple)
    while o<size:
        t,h,s=struct.unpack_from('<HHI',b,o)
        if t==0x200:
            pid=u32(b,o+8); ts=u32(b,o+268); ks=u32(b,o+276)
            types,_,_=strings(b,o+ts); keys,_,_=strings(b,o+ks)
            p=o+h
            while p<o+s:
                ct,ch,cs=struct.unpack_from('<HHI',b,p)
                if ct==0x201:
                    tid=b[p+8]; fl=b[p+9]; n=u32(b,p+12); es=u32(b,p+16); csz=u32(b,p+20); cfg=b[p+20:p+20+csz]
                    items=[]
                    if fl&1:
                        for i in range(n):
                            idx,off=struct.unpack_from('<HH',b,p+ch+4*i); items.append((idx,off*4))
                    elif fl&2:
                        for i in range(n):
                            off=u16(b,p+ch+2*i)
                            if off!=0xffff: items.append((i,off*4))
                    else:
                        for i in range(n):
                            off=u32(b,p+ch+4*i)
                            if off!=0xffffffff: items.append((i,off))
                    for idx,off in items:
                        e=p+es+off; esz,ef,key=struct.unpack_from('<HHI',b,e)
                        if ef&8:  # compact
                            res.append((pid<<24|tid<<16|idx,types[tid-1],keys[esz],cfg,ef>>8,key,True)); continue
                        if ef&1: res.append((pid<<24|tid<<16|idx,types[tid-1],keys[key],cfg,None,None,False))
                        else:
                            vs,_,vt,vd=struct.unpack_from('<HBBI',b,e+esz)
                            res.append((pid<<24|tid<<16|idx,types[tid-1],keys[key],cfg,vt,vd,True))
                p+=cs
        o+=s
    return gl,res
def cfgname(c):
    z=c[4:]
    return 'default' if not any(z) else z.hex().rstrip('0')
