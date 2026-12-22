import re,json,collections
from names import S
P=json.load(open('/tmp/tr/P.json'))['com.android.settings']
BLUE={'0f87f7','079efb','0094f3','3892eb','52a0ef','65b7e6'}
def res(D,v,seen=()):
    if v.startswith('#'): return v
    k=v.lstrip('@')
    if k in seen or k not in D: return None
    return res(D,D[k].get('') or next(iter(D[k].values()),''),seen+(k,))
out={}; cfgs=set()
old=set(re.findall(r'name="([^"]+)"',''.join(open(f'w/{t}/res/values/colors.xml').read() for t in ('com.android.systemui','com.android.settings'))))
tr={k[6:] for k,v in P.items() if any('0x0106003d' in x or '0x0106003e' in x for x in v) and not re.search('mainlist_icon_bg|opening_wizard|message_bubble01_sent|contacts_camera',k)}
for n,D in S.items():
    for k,c in D.items():
        name=k[6:]
        for q,v in c.items():
            r=res(D,v)
            if r and (r[3:] in BLUE) and (name.startswith(('mfv','settings_')) or 'mfvc_primary_main' in v): out[name]=r[1:3]
        if name in out or name in old or name in tr: cfgs|=set(c)
for n in old|tr: out.setdefault(n,'ff')
for n in [n for n in out if '..' in n]: del out[n]
if __name__=='__main__':
    print(len(out),cfgs); print(sorted(out.items()))
