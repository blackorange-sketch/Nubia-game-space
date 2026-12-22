# Builds app/src/main/assets/test_theme.zmtp and androidzte.apk (needs aapt, aapt2, androguard, Pillow; paths point to the ROM apks and exported themes)
import loguru,zipfile,re,subprocess,os,shutil,io; loguru.logger.remove()
from androguard.core.axml import ARSCParser
from PIL import Image
ACCENT='#ff00bcd4'; VER='5'
work='w2'; shutil.rmtree(work,ignore_errors=True); os.makedirs(work)
APKS={'com.android.systemui':'/home/claude/rom2/rom2/SystemUI_MFV_abroad.apk','com.android.settings':'/home/claude/rom2/rom2/Settings_MFV_abroad.apk'}
W,H=324,324
im=Image.new('RGB',(W,H)); px=im.load()
for y in range(H):
    for x in range(W):
        t=(x+y)/(W+H); px[x,y]=(0,int(210-60*t),int(230-60*t))
b=io.BytesIO(); im.save(b,'PNG'); png=b.getvalue()
files={}
for target,apk in APKS.items():
    r=ARSCParser(zipfile.ZipFile(f'/home/claude/thx/Theme--972365397/{target}/resources.apk').read('resources.arsc'))
    p=r.get_packages_names()[0]
    names=[n for n,v in re.findall(r'name="([^"]+)">([^<]+)<',r.get_color_resources(p,'\x00\x00').decode()) if v.lower()=='#fff48600']
    out=subprocess.run(['aapt2','dump','resources',apk],capture_output=True,text=True).stdout
    have=set(re.findall(r'color/(\S+)',out)); dr=set(re.findall(r'drawable/(\S+)',out))
    miss=[n for n in names if n not in have]; names=[n for n in names if n in have]
    print(target,len(names),'missing',miss,'shortcut_bg','theme_shortcut_bg_settings' in dr)
    d=f'{work}/{target}'; os.makedirs(d+'/res/values')
    open(d+'/res/values/colors.xml','w').write('<resources>\n'+''.join(f'<color name="{n}">{ACCENT}</color>\n' for n in names)+'</resources>\n')
    for q in ('xhdpi','xxhdpi','xxxhdpi'):
        os.makedirs(f'{d}/res/drawable-{q}'); open(f'{d}/res/drawable-{q}/theme_shortcut_bg_settings.png','wb').write(png)
    open(d+'/AndroidManifest.xml','w').write(f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{target}overLayZTE"><application android:hasCode="false"/><overlay android:priority="1" android:targetPackage="{target}"/></manifest>')
    subprocess.run(['aapt2','compile','--dir',d+'/res','-o',d+'/c.zip'],check=True)
    subprocess.run(['aapt2','link','-o',d+'/raw.apk','--manifest',d+'/AndroidManifest.xml','-I','/usr/lib/android-sdk/platforms/android-23/android.jar','--min-sdk-version','21','--target-sdk-version','30',d+'/c.zip'],check=True)
    # repack like the stock overlays: plain zip, resources.arsc and images stored
    z=zipfile.ZipFile(d+'/raw.apk'); o=io.BytesIO()
    with zipfile.ZipFile(o,'w') as n:
        for i in z.namelist(): n.writestr(i,z.read(i),zipfile.ZIP_DEFLATED if i=='AndroidManifest.xml' else zipfile.ZIP_STORED)
    open(d+'/resources.apk','wb').write(o.getvalue()); files[f'overlays/{target}/resources.apk']=o.getvalue()
# androidzte is required: only when it is present does ThemeService open the theme folder's permissions to other apps
sp=ARSCParser(zipfile.ZipFile('/home/claude/thx2/t1/default_theme_02-1371647817/androidzte/resources.apk').read('resources.arsc'))
shape=re.sub(r'\s+',' ',re.search(r'name="config_icon_zte">([^<]+)<',sp.get_string_resources(sp.get_packages_names()[0],'\x00\x00').decode()).group(1)).strip()
d=work+'/androidzte'; os.makedirs(d+'/res/values')
open(d+'/res/values/strings.xml','w').write(f'<resources><string name="config_icon_zte" translatable="false">{shape}</string></resources>')
open(d+'/AndroidManifest.xml','w').write('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="androidzteoverLayZTE"><application android:hasCode="false"/><overlay android:priority="1" android:targetPackage="androidzte"/></manifest>')
# (aapt2 refuses a package name without a dot, aapt 1 takes it)
r=subprocess.run(['aapt','package','-f','-M',d+'/AndroidManifest.xml','-S',d+'/res','-I','/usr/lib/android-sdk/platforms/android-23/android.jar','--min-sdk-version','21','--target-sdk-version','30','-F',d+'/raw.apk'],capture_output=True,text=True); print('androidzte',r.returncode,r.stderr)
z=zipfile.ZipFile(d+'/raw.apk'); o=io.BytesIO()
with zipfile.ZipFile(o,'w') as n:
    for i in z.namelist(): n.writestr(i,z.read(i),zipfile.ZIP_DEFLATED if i=='AndroidManifest.xml' else zipfile.ZIP_STORED)
open('androidzte.apk','wb').write(o.getvalue()); files={'overlays/androidzte/resources.apk':o.getvalue(),**files}
items={'id':'GS_Turquoise_'+VER,'LockScreenWallpaperType':'1','label-en':'GS Turquoise '+VER,'label-zh-rCN':'GS Turquoise '+VER,'intro-en':'Turquoise accent','intro-zh-rCN':'Turquoise accent','author':'Game Space','Theme Version':'13.0.1','recompiled':'true'}
files={'description.xml':('<?xml version="1.0" encoding="UTF-8"?>\n<root>\n'+''.join(f'  <item key="{k}" value="{v}"/>\n' for k,v in items.items())+'</root>\n').encode(),**files}
for n in (1,2,3): files[f'preview/preview0{n}.jpg']=open(f'w/zip/preview/preview0{n}.jpg','rb').read()
with zipfile.ZipFile('test_theme.zmtp','w',zipfile.ZIP_DEFLATED) as z:
    for k,v in files.items(): z.writestr(k,v)
