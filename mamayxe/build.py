"""Đóng gói app Mã máy xe: dex + AndroidManifest nhị phân, chưa ký."""
import sys,zipfile,copy
sys.path.insert(0,__file__.rsplit('/',1)[0] if '/' in __file__ else '.'); import axml
A='http://schemas.android.com/apk/res/android'; NONE=0xffffffff
def attr(name,resid,type,data,raw=None,ns=A): return axml.Attr(ns,name,resid,raw,type,data)
def s(name,resid,v,ns=A): return attr(name,resid,3,v,v,ns)
def start(name,attrs=()):
    return axml.Node('start',1,ns=None,name=name,attrs=list(attrs),idx=(0,0,0))
def end(name): return axml.Node('end',1,ns=None,name=name)
def el(name,attrs=(),*kids): 
    out=[start(name,attrs)]
    for k in kids: out+=k
    return out+[end(name)]
NAME=lambda v: s('name',0x01010003,v)
manifest=el('manifest',[
        attr('versionCode',0x0101021b,0x10,1), s('versionName',0x0101021c,'1.0'),
        axml.Attr(None,'package',0,'com.car.mamayxe',3,'com.car.mamayxe')],
    el('uses-sdk',[attr('minSdkVersion',0x0101020c,0x10,16),attr('targetSdkVersion',0x01010270,0x10,17)]),
    el('uses-permission',[NAME('android.permission.WRITE_EXTERNAL_STORAGE')]),
    el('application',[s('label',0x01010001,'Mã máy xe')],
        el('activity',[NAME('com.car.mamayxe.MainActivity'),attr('exported',0x01010010,0x12,NONE)],
            el('intent-filter',[],
                el('action',[NAME('android.intent.action.MAIN')]),
                el('category',[NAME('android.intent.category.LAUNCHER')])))))
nodes=[axml.Node('ns+',1,prefix='android',uri=A)]+manifest+[axml.Node('ns-',1,prefix='android',uri=A)]
xml=axml.write_like_aapt2(nodes,False)
axml.parse(xml)
z=zipfile.ZipFile(sys.argv[2],'w',zipfile.ZIP_DEFLATED)
z.writestr('AndroidManifest.xml',xml)
z.write(sys.argv[1],'classes.dex')
z.close()
print('ok',len(xml))
