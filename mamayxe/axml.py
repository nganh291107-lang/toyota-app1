"""Reader / writer for Android binary XML as produced by aapt2."""
import struct
import arsc
NONE=0xffffffff
class Attr:
    __slots__=('ns','name','resid','raw','type','data')
    def __init__(s,ns,name,resid,raw,type,data): s.ns,s.name,s.resid,s.raw,s.type,s.data=ns,name,resid,raw,type,data
    def key(s): return (s.ns,s.name,s.resid,s.raw,s.type,s.data)
    def __repr__(s): return '%s(%s)=%s/%s'%(s.name,hex(s.resid) if s.resid else '-',s.type,hex(s.data) if isinstance(s.data,int) else repr(s.data))
class Node:
    """kind: ns+, ns-, start, end, text"""
    def __init__(s,kind,line,**k): s.kind,s.line=kind,line; s.__dict__.update(k)
def parse(b):
    t,h,size=struct.unpack_from('<HHI',b,0); assert (t,h)==(3,8) and size==len(b),(t,h,size,len(b))
    pool,ps,flags=arsc.strings(b,8); o=8+ps
    t,h,s=struct.unpack_from('<HHI',b,o); rmap=[]
    if t==0x180: rmap=list(struct.unpack_from('<%dI'%((s-h)//4),b,o+h)); o+=s
    S=lambda i: None if i==NONE else pool[i]
    out=[]
    while o<size:
        t,h,s=struct.unpack_from('<HHI',b,o); line,comment=struct.unpack_from('<II',b,o+8); assert h==16 and comment==NONE
        e=o+h
        if t in(0x100,0x101):
            p,u=struct.unpack_from('<II',b,e); out.append(Node('ns+' if t==0x100 else 'ns-',line,prefix=S(p),uri=S(u)))
        elif t==0x102:
            ns,name,ast,asz,n,idi,ci,si=struct.unpack_from('<IIHHHHHH',b,e); assert (ast,asz)==(20,20)
            at=[]
            for i in range(n):
                a_ns,a_n,a_r,vs,z,vt,vd=struct.unpack_from('<IIIHBBI',b,e+20+20*i); assert (vs,z)==(8,0)
                at.append(Attr(S(a_ns),S(a_n),rmap[a_n] if a_n<len(rmap) else 0,S(a_r),vt,S(vd) if vt==3 else vd))
            out.append(Node('start',line,ns=S(ns),name=S(name),attrs=at,idx=(idi,ci,si)))
        elif t==0x103:
            ns,name=struct.unpack_from('<II',b,e); out.append(Node('end',line,ns=S(ns),name=S(name)))
        elif t==0x104:
            d,vs,z,vt,vd=struct.unpack_from('<IHBBI',b,e); out.append(Node('text',line,data=S(d),type=vt,val=S(vd) if vt==3 else vd))
        else: raise Exception(hex(t))
        o+=s
    return out,flags,pool,rmap
def _pool(strs,utf8):
    body=b'';offs=[]
    for x in strs:
        offs.append(len(body))
        if utf8:
            def ln(n): return bytes([n]) if n<0x80 else bytes([0x80|(n>>8),n&0xff])
            e=x.encode('utf-8'); n16=len(x.encode('utf-16le'))//2
            body+=ln(n16)+ln(len(e))+e+b'\0'
        else:
            e=x.encode('utf-16le'); n=len(e)//2; assert n<0x8000
            body+=struct.pack('<H',n)+e+b'\0\0'
    body+=b'\0'*(-len(body)%4)
    ss=28+4*len(strs)
    return struct.pack('<HHIIIIII',1,28,ss+len(body),len(strs),0,0x100 if utf8 else 0,ss,0)+struct.pack('<%dI'%len(offs),*offs)+body
def write(nodes,utf8,pool0=(),rmap0=()):
    """pool0/rmap0: order to keep from an existing file; new strings are added after them."""
    mapped=list(zip(pool0[:len(rmap0)],rmap0)); seen=set(mapped); rest=[]; rs=set()
    def m(name,rid):
        if (name,rid) not in seen: seen.add((name,rid)); mapped.append((name,rid))
    def r(x):
        if x is not None and x not in rs: rs.add(x); rest.append(x)
    for x in pool0[len(rmap0):]: r(x)
    for n in nodes:
        if n.kind=='start':
            for a in n.attrs:
                if a.resid: m(a.name,a.resid)
    for n in nodes:
        if n.kind in('ns+','ns-'): r(n.prefix); r(n.uri)
        elif n.kind=='start':
            r(n.ns); r(n.name)
            for a in n.attrs:
                r(a.ns); r(a.raw)
                if not a.resid: r(a.name)
                if a.type==3: r(a.data)
        elif n.kind=='end': r(n.ns); r(n.name)
        elif n.kind=='text':
            r(n.data)
            if n.type==3: r(n.val)
    im={k:i for i,k in enumerate(mapped)}; ir={k:i+len(mapped) for i,k in enumerate(rest)}
    I=lambda x: NONE if x is None else ir[x]
    out=b''
    for n in nodes:
        if n.kind in('ns+','ns-'): t,body=(0x100 if n.kind=='ns+' else 0x101),struct.pack('<II',I(n.prefix),I(n.uri))
        elif n.kind=='start':
            t=0x102; body=struct.pack('<IIHHHHHH',I(n.ns),I(n.name),20,20,len(n.attrs),*n.idx)
            for a in n.attrs:
                body+=struct.pack('<IIIHBBI',I(a.ns),im[(a.name,a.resid)] if a.resid else ir[a.name],I(a.raw),8,0,a.type,ir[a.data] if a.type==3 else a.data)
        elif n.kind=='end': t,body=0x103,struct.pack('<II',I(n.ns),I(n.name))
        else: t,body=0x104,struct.pack('<IHBBI',I(n.data),8,0,n.type,ir[n.val] if n.type==3 else n.val)
        out+=struct.pack('<HHIII',t,16,16+len(body),n.line,NONE)+body
    p=_pool([k[0] for k in mapped]+rest,utf8)
    rm=struct.pack('<HHI',0x180,8,8+4*len(mapped))+struct.pack('<%dI'%len(mapped),*[k[1] for k in mapped])
    return struct.pack('<HHI',3,8,8+len(p)+len(rm)+len(out))+p+rm+out
def dump(nodes):
    """comparable form"""
    o=[]
    for n in nodes:
        if n.kind in('ns+','ns-'): o.append((n.kind,n.prefix,n.uri))
        elif n.kind=='start': o.append(('start',n.ns,n.name,n.idx,tuple(a.key() for a in n.attrs)))
        elif n.kind=='end': o.append(('end',n.ns,n.name))
        else: o.append(('text',n.data,n.type,n.val))
    return o
def write_like_aapt2(nodes,utf8=True):
    """String order used by aapt2: attribute names by resource id, then the other strings sorted by value."""
    ids=sorted({(a.name,a.resid) for x in nodes if x.kind=='start' for a in x.attrs if a.resid},key=lambda k:k[1])
    s=set()
    for x in nodes:
        if x.kind in('ns+','ns-'): s|={x.prefix,x.uri}
        elif x.kind=='start':
            s|={x.ns,x.name}
            for a in x.attrs:
                s|={a.ns,a.raw}
                if not a.resid: s.add(a.name)
                if a.type==3: s.add(a.data)
        elif x.kind=='end': s|={x.ns,x.name}
        else:
            s.add(x.data)
            if x.type==3: s.add(x.val)
    s.discard(None)
    rest=sorted(s,key=lambda v:v.encode('utf-8'))
    return write(nodes,utf8,[k[0] for k in ids]+rest,[k[1] for k in ids])
