"""Download CC-licensed raw-ingredient photos from Wikimedia Commons (calibration + float/int8 comparison)."""
import json, urllib.parse, urllib.request, html, re, time, sys, io
from pathlib import Path
from PIL import Image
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
QUERIES={0:'raw chicken meat',1:'shallots bulbs',2:'garlic bulbs',3:'red chili peppers',4:'tomatoes',5:'chicken eggs',
 6:'tofu blocks',7:'tempeh',8:'fresh fish market',9:'corn cobs',10:'carrots',11:'spinach leaves',12:'scallions',
 13:'yardlong beans',14:'water spinach Ipomoea aquatica vegetable',15:'cabbage head',16:'eggplant aubergine',17:'potatoes'}
PER=int(sys.argv[2]) if len(sys.argv)>2 else 4
manifest=[]
for cls,q in QUERIES.items():
    d=get('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode({'action':'query','format':'json','generator':'search',
        'gsrsearch':q+' filetype:bitmap','gsrnamespace':6,'gsrlimit':20,'prop':'imageinfo','iiprop':'url|extmetadata|size|mime','iiurlwidth':800}))
    pages=sorted(d.get('query',{}).get('pages',{}).values(),key=lambda p:p.get('index',0))
    got=0
    for p in pages:
        ii=(p.get('imageinfo') or [{}])[0]; m=ii.get('extmetadata',{})
        lic=strip(m.get('LicenseShortName',{}).get('value',''))
        if ii.get('mime')!='image/jpeg' or not (lic.startswith('CC BY') or lic in ('CC0','Public domain')): continue
        if min(ii.get('width',0),ii.get('height',0))<400: continue
        try: img=Image.open(io.BytesIO(get(ii['thumburl'],raw=True))).convert('RGB')
        except Exception as e: print('skip',e); continue
        name=f'{cls:02d}_{got}.jpg'; img.save(OUT/name,quality=90)
        manifest.append({'file':name,'class':cls,'query':q,'title':p['title'],'license':lic,
            'author':strip(m.get('Artist',{}).get('value',''))[:80],'source':ii.get('descriptionurl')})
        got+=1
        if got>=PER: break
    print(cls,q,got,flush=True)
(OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=1),encoding='utf-8')
