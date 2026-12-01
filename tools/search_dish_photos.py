"""Sequential Commons search for dish photos; saves a contact sheet of thumbnails for visual checking."""
import json, urllib.parse, urllib.request, html, re, time, sys, io
from pathlib import Path
from PIL import Image, ImageDraw
OUT=Path(sys.argv[1]); OUT.mkdir(parents=True,exist_ok=True)
UA={'User-Agent':'SmartPantryPhotoResearch/1.0 (educational project; CC attribution)'}
def get(url,raw=False):
    for i in range(6):
        try:
            time.sleep(1.5)
            r=urllib.request.urlopen(urllib.request.Request(url,headers=UA),timeout=60)
            return r.read() if raw else json.load(r)
        except urllib.error.HTTPError as e:
            if e.code==429: time.sleep(15*(i+1)); continue
            raise
    raise RuntimeError('rate limited')
def strip(s): return html.unescape(re.sub('<[^>]+>','',s)).strip()
queries=json.loads(Path(sys.argv[2]).read_text(encoding='utf-8'))
cands=json.loads((OUT/'candidates.json').read_text(encoding='utf-8')) if (OUT/'candidates.json').exists() else {}
for key,q in queries.items():
    if key in cands: continue
    d=get('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode({'action':'query','format':'json','generator':'search',
        'gsrsearch':q,'gsrnamespace':6,'gsrlimit':12,'prop':'imageinfo','iiprop':'url|extmetadata|size|mime','iiurlwidth':320}))
    pages=sorted(d.get('query',{}).get('pages',{}).values(),key=lambda p:p.get('index',0)); lst=[]
    for p in pages:
        ii=(p.get('imageinfo') or [{}])[0]; m=ii.get('extmetadata',{})
        lic=strip(m.get('LicenseShortName',{}).get('value',''))
        if ii.get('mime')!='image/jpeg' or not (lic.startswith('CC BY') or lic in ('CC0','Public domain')): continue
        if min(ii.get('width',0),ii.get('height',0))<500: continue
        lst.append({'title':p['title'][5:],'license':lic,'thumb':ii['thumburl']})
        if len(lst)>=4: break
    cands[key]=lst; (OUT/'candidates.json').write_text(json.dumps(cands,ensure_ascii=False,indent=1),encoding='utf-8')
    print(key,len(lst),flush=True)
# contact sheet: one row per key, 4 thumbs
keys=list(queries); W=240
for sheet in range(0,len(keys),8):
    ks=keys[sheet:sheet+8]; img=Image.new('RGB',(W*4+200,W*len(ks)),'white'); dr=ImageDraw.Draw(img)
    for r,k in enumerate(ks):
        dr.text((5,r*W+5),k,fill='black')
        for c,cand in enumerate(cands.get(k,[])):
            t=OUT/'thumbs'/f"{k}_{c}.jpg"; t.parent.mkdir(exist_ok=True)
            if not t.exists():
                try: t.write_bytes(get(cand['thumb'],raw=True))
                except Exception: continue
            im=Image.open(t).convert('RGB'); im.thumbnail((W-6,W-6)); img.paste(im,(200+c*W,r*W))
            dr.text((200+c*W+3,r*W+3),str(c),fill='yellow')
    img.save(OUT/f'sheet_{sheet//8}.jpg',quality=80)
print('sheets done')
