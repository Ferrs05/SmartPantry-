"""Ekspor ulang model v2 ke LiteRT NHWC (Tabel 4.3) dan int8, lalu bandingkan.

Langkah (dijalankan di venv Python 3.11 dengan tensorflow 2.19, onnx 1.17, onnx2tf, ai-edge-litert):
  1. Tambah Mul 1/512 pada cabang kotak SEBELUM Concat akhir, supaya keluaran cx,cy,w,h ternormalisasi 0..1
     (Tabel 4.3) dan rentang kotak tidak merusak skala kuantisasi skor saat int8.
  2. onnx2tf -i best_norm2.onnx -o out3 -oiqt -cind images calib.npy "[[[[0,0,0]]]]" "[[[[1,1,1]]]]"
     calib.npy = foto bahan Commons (2 per kelas), letterbox 512 padding 114, nilai 0..1 (sama dengan aplikasi).
  3. python compare_models.py <best.tflite asli NCHW>  -> comparison.json

Pemakaian: python export_nhwc_int8.py best.onnx best_norm2.onnx
"""
import sys
import numpy as np
import onnx
from onnx import helper, numpy_helper, shape_inference

src, dst = sys.argv[1], sys.argv[2]
m = onnx.load(src); g = m.graph; out = g.output[0].name
cat = [n for n in g.node if out in n.output][0]
assert cat.op_type == 'Concat'
shapes = {v.name: [d.dim_value for d in v.type.tensor_type.shape.dim]
          for v in shape_inference.infer_shapes(m).graph.value_info}
box = [i for i in cat.input if shapes.get(i, [0, 0])[1] == 4][0]
g.initializer.append(numpy_helper.from_array(np.array(1 / 512, np.float32), 'inv512'))
g.node.insert(list(g.node).index(cat), helper.make_node('Mul', [box, 'inv512'], [box + '_norm'], name='normalize_xywh'))
cat.input[list(cat.input).index(box)] = box + '_norm'
onnx.checker.check_model(m); onnx.save(m, dst)
print('saved', dst)
