import re,json
def load(n):
    D={};cur=None
    for l in open(f'/tmp/{n}.txt',errors='replace'):
        m=re.match(r'\s+resource (\S+) (\S+)',l)
        if m: cur=m.group(2) if m.group(2).startswith('color/') else None; 
        if m and cur: D[cur]={}
        elif cur:
            m=re.match(r'\s+\(([^)]*)\) (.+)',l)
            if m: D[cur][m.group(1)]=m.group(2).strip()
    return D
S={n:load(n) for n in ('Settings_MFV_abroad','SystemUI_MFV_abroad','framework-zte-res')}
if __name__=='__main__':
    for n,D in S.items():
        print('==',n,len(D))
        for k,v in D.items():
            if re.match(r'color/mfvc_(primary|secondary)?_?main_color',k): print(k,v)
        print({k:v for k,v in D.items() if re.search('display_card|sound_card|ps_card1|about_card1',k)})
        import colorsys,collections
        c=collections.Counter()
        for k,v in D.items():
            for q,x in v.items():
                m=re.match('#([0-9a-f]{8})$',x)
                if m:
                    a,r,g,b=[int(x[1+i:3+i],16) for i in (0,2,4,6)]
                    h,s,l=colorsys.rgb_to_hsv(r/255,g/255,b/255)
                    if .54<h<.62 and s>.6 and l>.55: c[x]+=1
        print(c.most_common(25))
