# Test theme v6: accent colours for day and night in every ZTE app that stock themes cover
import re,subprocess,os,shutil,io,json,zipfile,sys
from colors import out as COL
from names import S
ACCENT='00bcd4'; VER='6'
COL=dict(COL); COL.pop('mfv_pageindicator_default',None)
FW='/usr/lib/android-sdk/platforms/android-23/android.jar'
from PIL import Image
W=324; im=Image.new('RGB',(W,W)); px=im.load()
for y in range(W):
    for x in range(W): t=(x+y)/(2*W); px[x,y]=(0,int(210-60*t),int(230-60*t))
b=io.BytesIO(); im.save(b,'PNG'); png=b.getvalue()
w='w3'; shutil.rmtree(w,ignore_errors=True)
def xml(c): return '<resources>\n'+''.join(f'<color name="{n}">#{a}{ACCENT}</color>\n' for n,a in sorted(c.items()))+'</resources>\n'
def put(p,d,m='w'): os.makedirs(os.path.dirname(p),exist_ok=True); open(p,m).write(d)
def man(pkg): return f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}overLayZTE"><application android:hasCode="false"/><overlay android:priority="1" android:targetPackage="{pkg}"/></manifest>'
def repack(raw):
    z=zipfile.ZipFile(raw); o=io.BytesIO()
    with zipfile.ZipFile(o,'w') as n:
        for i in z.namelist(): n.writestr(i,z.read(i),zipfile.ZIP_DEFLATED if i=='AndroidManifest.xml' else zipfile.ZIP_STORED)
    return o.getvalue()
for q in ('values','values-night'): put(f'{w}/all/res/{q}/colors.xml',xml(COL))
for q in ('xhdpi','xxhdpi','xxxhdpi'): put(f'{w}/pic/res/drawable-{q}/theme_shortcut_bg_settings.png',png,'wb')
for d in ('all','pic'): subprocess.run(['aapt2','compile','--dir',f'{w}/{d}/res','-o',f'{w}/{d}.zip'],check=True)
files={}
pk=sorted(json.load(open('/tmp/tr/P.json')))
for t in pk:
    put(f'{w}/m/AndroidManifest.xml',man(t))
    subprocess.run(['aapt2','link','--no-resource-deduping','-o',f'{w}/raw.apk','--manifest',f'{w}/m/AndroidManifest.xml','-I',FW,'--min-sdk-version','21','--target-sdk-version','30',f'{w}/all.zip']+([f'{w}/pic.zip'] if t in('com.android.systemui','com.android.settings') else []),check=True)
    files[f'overlays/{t}/resources.apk']=repack(f'{w}/raw.apk')
# androidzte (shared ZTE widgets + icon shape), required; aapt 1 because aapt2 refuses a package name without a dot
fw={k[6:] for k in S['framework-zte-res']}; z=f'{w}/z'
shape=re.search(r'>([^<]+)</string>',open('w2/androidzte/res/values/strings.xml').read()).group(1)
put(f'{z}/res/values/strings.xml',f'<resources><string name="config_icon_zte" translatable="false">{shape}</string></resources>')
zc={k:v for k,v in COL.items() if k in fw}; print('androidzte colours',len(zc))
for q in ('values','values-night'): put(f'{z}/res/{q}/colors.xml',xml(zc))
put(f'{z}/AndroidManifest.xml',man('androidzte'))
subprocess.run(['aapt','package','-f','-M',f'{z}/AndroidManifest.xml','-S',f'{z}/res','-I',FW,'--min-sdk-version','21','--target-sdk-version','30','-F',f'{w}/z.apk'],check=True)
files['overlays/androidzte/resources.apk']=repack(f'{w}/z.apk')
items={'id':'GS_Turquoise_'+VER,'LockScreenWallpaperType':'1','label-en':'GS Turquoise '+VER,'label-zh-rCN':'GS Turquoise '+VER,'intro-en':'Turquoise accent','intro-zh-rCN':'Turquoise accent','author':'Game Space','Theme Version':'13.0.1','recompiled':'true'}
desc='<?xml version="1.0" encoding="UTF-8"?>\n<root>\n'+''.join(f'  <item key="{k}" value="{v}"/>\n' for k,v in items.items())+'</root>\n'
with zipfile.ZipFile('test_theme.zmtp','w',zipfile.ZIP_DEFLATED) as o:
    o.writestr('description.xml',desc)
    for k,v in files.items(): o.writestr(k,v)
    for n in (1,2,3): o.write(f'w/zip/preview/preview0{n}.jpg',f'preview/preview0{n}.jpg')
open(f'{w}/check.apk','wb').write(files['overlays/com.android.settings/resources.apk']); print(len(files),os.path.getsize('test_theme.zmtp'))
