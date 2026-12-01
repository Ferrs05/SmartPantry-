"""Compare original NCHW v2, NHWC float32, and int8 exports on the same letterboxed photos."""
import numpy as np, json, time, sys
from ai_edge_litert.interpreter import Interpreter
X=np.load('eval.npy'); files=json.load(open('eval_files.json'))
truth=[int(f.split('_')[0]) for f in files]
def run(path,nchw=False):
    it=Interpreter(model_path=path,num_threads=4); it.allocate_tensors()
    i=it.get_input_details()[0]; o=it.get_output_details()[0]; outs=[]; ts=[]
    for x in X:
        inp=x.transpose(2,0,1)[None] if nchw else x[None]
        it.set_tensor(i['index'],inp.astype(np.float32)); t=time.perf_counter(); it.invoke(); ts.append(time.perf_counter()-t)
        outs.append(it.get_tensor(o['index'])[0].copy())
    return np.stack(outs),float(np.median(ts))*1000,[int(v) for v in i['shape']]
def iou(a,b):
    ix=max(0,min(a[2],b[2])-max(a[0],b[0])); iy=max(0,min(a[3],b[3])-max(a[1],b[1])); inter=ix*iy
    u=(a[2]-a[0])*(a[3]-a[1])+(b[2]-b[0])*(b[3]-b[1])-inter; return inter/u if u>0 else 0
def decode(out,conf=.25,nms=.7):
    sc=out[4:]; cls=sc.argmax(0); s=sc.max(0); keep=np.where(s>=conf)[0]; d=[]
    for k in keep:
        cx,cy,w,h=out[:4,k]*512; d.append((int(cls[k]),float(s[k]),(cx-w/2,cy-h/2,cx+w/2,cy+h/2)))
    d.sort(key=lambda z:-z[1]); kept=[]
    for z in d:
        if all(not(k[0]==z[0] and iou(k[2],z[2])>nms) for k in kept): kept.append(z)
    return kept[:300]
def ap50_vs_reference(ref,pred):
    """mAP50 of `pred`, treating `ref` detections as ground truth (agreement metric, not accuracy)."""
    aps=[]
    for c in range(18):
        gts={i:[d for d in r if d[0]==c] for i,r in enumerate(ref)}; npos=sum(len(v) for v in gts.values())
        if npos==0: continue
        ps=sorted([(d[1],i,d[2]) for i,p in enumerate(pred) for d in p if d[0]==c],key=lambda z:-z[0])
        used={i:[False]*len(v) for i,v in gts.items()}; tp=[]
        for s,i,b in ps:
            best,bj=0,-1
            for j,g in enumerate(gts[i]):
                o=iou(b,g[2])
                if o>best and not used[i][j]: best,bj=o,j
            if best>=.5: used[i][bj]=True; tp.append(1)
            else: tp.append(0)
        tp=np.array(tp); fp=1-tp; ctp=np.cumsum(tp); cfp=np.cumsum(fp)
        rec=ctp/npos if len(tp) else np.array([0.]); prec=ctp/np.maximum(ctp+cfp,1e-9) if len(tp) else np.array([0.])
        mrec=np.concatenate([[0],rec,[1]]); mpre=np.concatenate([[1],prec,[0]])
        for k in range(len(mpre)-2,-1,-1): mpre[k]=max(mpre[k],mpre[k+1])
        x=np.linspace(0,1,101); aps.append(np.trapezoid(np.interp(x,mrec,mpre),x))
    return float(np.mean(aps))
res={}
orig,t0,s0=run(sys.argv[1],nchw=True); res['v2_nchw_float32_asli']={'ms':t0,'shape':s0}
f32,t1,s1=run('out3/best_norm2_float32.tflite'); res['v2_nhwc_float32']={'ms':t1,'shape':s1,'max_abs_diff_vs_asli':float(np.abs(f32-orig).max())}
i8,t2,s2=run('out3/best_norm2_integer_quant.tflite'); res['v2_nhwc_int8']={'ms':t2,'shape':s2,'max_abs_diff_vs_float':float(np.abs(i8-f32).max())}
D={k:[decode(o) for o in v] for k,v in [('orig',orig),('f32',f32),('i8',i8)]}
res['v2_nhwc_float32']['mAP50_agreement_vs_asli']=ap50_vs_reference(D['orig'],D['f32'])
res['v2_nhwc_int8']['mAP50_agreement_vs_float32']=ap50_vs_reference(D['f32'],D['i8'])
for k in D: res.setdefault({'orig':'v2_nchw_float32_asli','f32':'v2_nhwc_float32','i8':'v2_nhwc_int8'}[k],{})['foto_kelas_benar_terdeteksi']=\
    f"{sum(1 for t,d in zip(truth,D[k]) if any(z[0]==t for z in d))}/{len(truth)}"
print(json.dumps(res,indent=1))
json.dump(res,open('comparison.json','w'),indent=1)
