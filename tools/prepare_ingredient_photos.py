"""Unduh foto bahan mentah (Wikimedia Commons, lisensi CC) untuk ubin "Mulai dari bahan".

Hasil: app/src/main/assets/ingredients/<id>.webp dan app/src/main/assets/ingredient_photos.json
(kredit: penulis, lisensi, sumber). Indeks mengikuti urutan 18 kelas model.
"""
from pathlib import Path
import json, urllib.parse, urllib.request, html, re, time, io, hashlib
from PIL import Image, ImageOps
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'app/src/main/assets/ingredients'; OUT.mkdir(parents=True,exist_ok=True)
CACHE=ROOT/'downloads/ingredient_photos'; CACHE.mkdir(parents=True,exist_ok=True)
SELECT={0:'Raw chicken thighs.jpg',1:'Shallots-Whole.jpg',2:'Liat Portal for Foodie Disorder - Garlic Bulbs and Cloves.jpg',
 3:'Fresh red chilli.jpg',4:'Tomato je.jpg',5:'Egg cartons with chicken eggs 03.jpg',6:'Tahu putih.JPG',7:'Tempeh 003.jpg',
 8:'Ikan ikan segar segar TPI.jpg',9:'Air fried corn-on-the-cob (United States).jpg',10:'Carrots at Ljubljana Central Market.JPG',
 11:'Spinach leaves.jpg',12:'Food Market in Bizerte 03.jpg',13:'Long Bean.JPG',
 14:'Ipomoea aquatica (water spinach), harvested stems and leaves (SaatPilot).jpg',15:'Cabbage on farm.jpg',
 16:'Aubergine-Varianten.JPG',17:'Solanum tuberosum Red Scarlett20170523 7825.jpg'}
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
titles=['File:'+t for t in SELECT.values()]; info={}
for k in range(0,len(titles),10):
    d=get('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode({'action':'query','format':'json',
        'titles':'|'.join(titles[k:k+10]),'prop':'imageinfo','iiprop':'url|extmetadata','iiurlwidth':640}))
    norm={n['to']:n['from'] for n in d['query'].get('normalized',[])}
    for p in d['query']['pages'].values(): info[norm.get(p['title'],p['title'])]=p
manifest={}
for cid,title in SELECT.items():
    p=info.get('File:'+title); assert p and p.get('imageinfo'), title
    ii=p['imageinfo'][0]; m=ii['extmetadata']; lic=strip(m.get('LicenseShortName',{}).get('value',''))
    assert lic.startswith('CC BY') or lic in ('CC0','Public domain'), (title,lic)
    raw=CACHE/f'{cid:02d}.jpg'
    if not raw.exists(): raw.write_bytes(get(ii['thumburl'],raw=True))
    im=ImageOps.exif_transpose(Image.open(raw)).convert('RGB'); im=ImageOps.fit(im,(360,360),Image.Resampling.LANCZOS)
    target=OUT/f'{cid}.webp'; im.save(target,'WEBP',quality=80,method=6)
    manifest[str(cid)]={'asset':f'ingredients/{cid}.webp','title':title,'author':strip(m.get('Artist',{}).get('value',''))[:120],
        'license':lic,'licenseUrl':m.get('LicenseUrl',{}).get('value',''),'sourceUrl':ii['descriptionurl'],
        'changes':'Dipotong persegi, diperkecil, dikonversi ke WebP.','bytes':target.stat().st_size,
        'sha256':hashlib.sha256(target.read_bytes()).hexdigest()}
    print(cid,lic,target.stat().st_size,flush=True)
(ROOT/'app/src/main/assets/ingredient_photos.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
print('total bytes',sum(v['bytes'] for v in manifest.values()))
