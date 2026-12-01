"""Bangun resep.db sesuai subbab 4.2 Laporan Tahap 1.

Prosedur laporan: lima kategori (ayam, telur, tahu, ikan, tempe), bahan dicocokkan ke 18 kelas dengan kamus
sinonim per kata utuh, lalu buang resep tanpa bahan dari 18 kelas, judul ganda, atau langkah kosong.
Pencocokan dan pembuangan resep tanpa bahan/langkah sudah dilakukan tools/prepare_recipes.py (9.272 resep).
Skrip ini menambahkan langkah "judul ganda": untuk judul yang sama (huruf kecil, tanda baca diabaikan)
disimpan satu resep dengan love tertinggi. Tidak ada penyaringan tambahan berbasis kosakata bumbu (filter
713 resep versi sebelumnya tidak ada di laporan). Masukan selalu basis data penuh di photo-revision-backup.
"""
from pathlib import Path
import sqlite3, json, re, csv, shutil, collections
ROOT=Path(__file__).resolve().parents[1]; A=ROOT/'app/src/main/assets'
SOURCE=ROOT/'photo-revision-backup/recipe-before-scan18/resep.db'
FEATURED={272,8396}  # resep pilihan di beranda harus tetap ada

def key(title): return re.sub(r'[^a-z0-9]+',' ',title.lower()).strip()

src=sqlite3.connect(f'file:{SOURCE}?mode=ro',uri=True)
rows=src.execute('select id,title,category,loves,steps from resep').fetchall(); src.close()
groups=collections.defaultdict(list)
for rid,title,cat,loves,steps in rows:
    assert json.loads(steps), f'langkah kosong pada {rid}'
    groups[key(title)].append((rid,title,cat,loves))
keep=set(); audit=[]
for k,items in groups.items():
    items.sort(key=lambda r:(-(r[0] in FEATURED),-r[3],r[0]))
    keep.add(items[0][0])
    for r in items: audit.append({'id':r[0],'title':r[1],'category':r[2],'loves':r[3],'keep':r[0]==items[0][0],
        'reason':'' if r[0]==items[0][0] else f'judul ganda dari {items[0][0]}'})
assert FEATURED<=keep
out=A/'resep.db'; shutil.copy2(SOURCE,out)
c=sqlite3.connect(out); c.execute('pragma foreign_keys=on')
c.execute('create temp table retained(id integer primary key)')
c.executemany('insert into retained values(?)',[(i,) for i in keep])
c.execute('delete from resep where id not in (select id from retained)'); c.commit()
assert c.execute('select count(*) from resep_bahan where resepId not in (select id from resep)').fetchone()[0]==0
c.execute('vacuum')
assert c.execute('pragma integrity_check').fetchone()[0]=='ok'
counts=dict(c.execute('select category,count(*) from resep group by category')); total=c.execute('select count(*) from resep').fetchone()[0]
c.close()
prov_path=A/'recipe_provenance.json'
prov=json.loads((ROOT/'photo-revision-backup/recipe-before-scan18/recipe_provenance.json').read_text(encoding='utf-8'))
prov.pop('scan18_filter',None)
prov['recipe_count']=total
prov['report_cleaning']={'basis':'Laporan Tahap 1 subbab 4.2','input_count':len(rows),'duplicate_titles_removed':len(rows)-total,
    'retained':total,'category_counts':counts,'duplicate_rule':'judul sama (huruf kecil, tanda baca diabaikan); simpan love tertinggi'}
prov_path.write_text(json.dumps(prov,ensure_ascii=False,indent=2),encoding='utf-8')
with (ROOT/'test-evidence/recipe-report-audit.csv').open('w',encoding='utf-8-sig',newline='') as f:
    w=csv.DictWriter(f,fieldnames=list(audit[0])); w.writeheader(); w.writerows(sorted(audit,key=lambda a:a['id']))
print(json.dumps(prov['report_cleaning'],ensure_ascii=False,indent=2)); print('bytes',out.stat().st_size)
