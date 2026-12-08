"""Menyusun foto latih sintetis berisi banyak bahan dari dataset YOLO yang sudah ada.

Dataset SmartPantry hampir selalu berisi satu bahan per foto, jadi model jarang melihat foto dapur yang ramai.
Script ini memotong setiap kotak berlabel dari dataset, lalu menempelkan 4-12 potongan dari kelas yang berbeda
ke foto latar (meja, talenan, isi kulkas kosong) dengan ukuran kecil sampai sedang. Label YOLO dibuat otomatis.

Batasan yang perlu diingat:
- Potongan berbentuk kotak (dataset tidak punya mask), jadi tepinya dihaluskan dengan mask elips berbulu.
  Hasilnya membantu model belajar "banyak bahan kecil dalam satu foto", tetapi tetap bukan pengganti foto nyata.
- Kotak yang tumpang tindih dengan kotak lain di foto asalnya dilewati, agar potongan tidak membawa bahan
  lain yang tidak berlabel.
- Hasilnya hanya untuk split train. Ukur model dengan foto nyata berisi banyak bahan, bukan dengan foto sintetis.

Contoh (di Colab, dengan dataset berstruktur images/train + labels/train atau train/images + train/labels):
    python synthesize_multi_ingredient.py --dataset /content/dataset --backgrounds /content/latar \
        --out /content/dataset_sintetis --count 2000

Lalu salin out/images/train dan out/labels/train ke split train dataset (atau tambahkan foldernya ke data.yaml),
dan latih ulang dengan imgsz yang sama dengan aplikasi (640).
"""
import argparse
import random
from collections import Counter
from pathlib import Path

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageOps

IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}
NUM_CLASSES = 18


def find_split(dataset: Path, split: str) -> tuple[Path, Path]:
    for images, labels in ((dataset / "images" / split, dataset / "labels" / split),
                           (dataset / split / "images", dataset / split / "labels")):
        if images.is_dir() and labels.is_dir():
            return images, labels
    raise SystemExit(f"Folder {split} tidak ditemukan di {dataset} (images/{split} atau {split}/images)")


def read_boxes(label_file: Path, width: int, height: int) -> list[tuple[int, tuple[float, float, float, float]]]:
    boxes = []
    for line in label_file.read_text().splitlines():
        parts = line.split()
        if len(parts) != 5:
            continue  # baris segmentasi atau rusak
        cls, cx, cy, w, h = int(parts[0]), *map(float, parts[1:])
        boxes.append((cls, ((cx - w / 2) * width, (cy - h / 2) * height, (cx + w / 2) * width, (cy + h / 2) * height)))
    return boxes


def overlap_fraction(a, b) -> float:
    """Bagian kotak b yang tertutup kotak a."""
    iw = max(0.0, min(a[2], b[2]) - max(a[0], b[0]))
    ih = max(0.0, min(a[3], b[3]) - max(a[1], b[1]))
    area_b = max(1e-6, (b[2] - b[0]) * (b[3] - b[1]))
    return iw * ih / area_b


def collect_objects(images: Path, labels: Path, min_side: int) -> dict[int, list[tuple[Path, tuple]]]:
    """Daftar (foto, kotak) per kelas. Potongan baru dibaca saat dipakai agar memori tetap kecil."""
    objects: dict[int, list] = {c: [] for c in range(NUM_CLASSES)}
    for image_file in sorted(p for p in images.iterdir() if p.suffix.lower() in IMAGE_EXTENSIONS):
        label_file = labels / f"{image_file.stem}.txt"
        if not label_file.exists():
            continue
        with Image.open(image_file) as im:
            width, height = im.size
        boxes = read_boxes(label_file, width, height)
        for i, (cls, box) in enumerate(boxes):
            if not 0 <= cls < NUM_CLASSES or min(box[2] - box[0], box[3] - box[1]) < min_side:
                continue
            if any(overlap_fraction(box, other) > 0.1 for j, (_, other) in enumerate(boxes) if j != i):
                continue
            objects[cls].append((image_file, box))
    return objects


def feathered_mask(size: tuple[int, int], feather: float) -> Image.Image:
    w, h = size
    mask = Image.new("L", size, 0)
    inset = feather * min(w, h)
    ImageDraw.Draw(mask).ellipse((-0.15 * w + inset, -0.15 * h + inset, 1.15 * w - inset, 1.15 * h - inset), fill=255)
    return mask.filter(ImageFilter.GaussianBlur(max(1.0, feather * min(w, h))))


def load_patch(image_file: Path, box, rng: random.Random) -> Image.Image:
    with Image.open(image_file) as im:
        im = ImageOps.exif_transpose(im).convert("RGB")
        patch = im.crop(tuple(round(v) for v in box))
    if rng.random() < 0.5:
        patch = ImageOps.mirror(patch)
    if rng.random() < 0.3:
        patch = patch.rotate(rng.choice((90, 180, 270)), expand=True)
    patch = ImageEnhance.Brightness(patch).enhance(rng.uniform(0.8, 1.2))
    return ImageEnhance.Contrast(patch).enhance(rng.uniform(0.85, 1.15))


def background(files: list[Path], size: tuple[int, int], rng: random.Random) -> Image.Image:
    if not files:
        base = Image.new("RGB", size, tuple(rng.randint(40, 220) for _ in range(3)))
        return base.filter(ImageFilter.GaussianBlur(2))
    with Image.open(rng.choice(files)) as im:
        im = ImageOps.exif_transpose(im).convert("RGB")
        return ImageOps.fit(im, size, Image.BILINEAR, centering=(rng.random(), rng.random()))


def synthesize(objects, backgrounds, out_images: Path, out_labels: Path, index: int, args, rng: random.Random,
               counts: Counter) -> None:
    width, height = rng.choice(((1280, 960), (960, 1280), (1280, 720), (1024, 1024)))
    canvas = background(backgrounds, (width, height), rng)
    available = [c for c, items in objects.items() if items]
    # Kelas yang jarang dipakai diberi peluang lebih besar agar kelas kecil (mis. Jagung) ikut terwakili.
    weights = [1 / (1 + counts[c]) for c in available]
    n = rng.randint(args.min_objects, args.max_objects)
    chosen: list[int] = []
    while len(chosen) < min(n, len(available)):
        c = rng.choices(available, weights)[0]
        if c not in chosen or rng.random() < args.repeat:
            chosen.append(c)
    placed: list[tuple[int, tuple[float, float, float, float]]] = []
    for cls in chosen:
        patch = load_patch(*rng.choice(objects[cls]), rng)
        target = rng.uniform(args.min_scale, args.max_scale) * min(width, height)
        scale = target / max(patch.size)
        patch = patch.resize((max(8, round(patch.width * scale)), max(8, round(patch.height * scale))), Image.BILINEAR)
        for _ in range(30):
            x = rng.randint(0, width - patch.width)
            y = rng.randint(0, height - patch.height)
            box = (x, y, x + patch.width, y + patch.height)
            # Bahan boleh sedikit menutupi bahan lain, tetapi label lama tidak boleh tertutup lebih dari 30%.
            if all(overlap_fraction(box, other) < 0.3 and overlap_fraction(other, box) < 0.3 for _, other in placed):
                canvas.paste(patch, (x, y), feathered_mask(patch.size, args.feather))
                placed.append((cls, box))
                counts[cls] += 1
                break
    name = f"synthetic_{index:05d}"
    canvas.save(out_images / f"{name}.jpg", quality=rng.randint(80, 95))
    (out_labels / f"{name}.txt").write_text("".join(
        f"{cls} {(b[0] + b[2]) / 2 / width:.6f} {(b[1] + b[3]) / 2 / height:.6f} "
        f"{(b[2] - b[0]) / width:.6f} {(b[3] - b[1]) / height:.6f}\n" for cls, b in placed))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--dataset", type=Path, required=True, help="dataset YOLO sumber")
    parser.add_argument("--split", default="train", help="split sumber potongan (bawaan: train)")
    parser.add_argument("--backgrounds", type=Path, help="folder foto latar tanpa bahan; tanpa ini dipakai warna polos")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--count", type=int, default=1000, help="jumlah foto sintetis")
    parser.add_argument("--min-objects", type=int, default=4)
    parser.add_argument("--max-objects", type=int, default=12)
    parser.add_argument("--min-scale", type=float, default=0.08, help="sisi panjang bahan minimum, relatif sisi pendek foto")
    parser.add_argument("--max-scale", type=float, default=0.35)
    parser.add_argument("--repeat", type=float, default=0.15, help="peluang kelas yang sama muncul lebih dari sekali")
    parser.add_argument("--feather", type=float, default=0.06, help="lebar tepi halus mask, relatif sisi potongan")
    parser.add_argument("--min-side", type=int, default=32, help="abaikan kotak sumber yang lebih kecil dari ini (px)")
    parser.add_argument("--seed", type=int, default=0)
    args = parser.parse_args()

    rng = random.Random(args.seed)
    images, labels = find_split(args.dataset, args.split)
    objects = collect_objects(images, labels, args.min_side)
    if not any(objects.values()):
        raise SystemExit("Tidak ada kotak yang bisa dipotong dari dataset")
    backgrounds = []
    if args.backgrounds:
        backgrounds = [p for p in args.backgrounds.iterdir() if p.suffix.lower() in IMAGE_EXTENSIONS]
    if not backgrounds:
        print("Peringatan: tanpa foto latar, latar diisi warna polos. Foto meja/dapur kosong memberi hasil lebih baik.")

    out_images, out_labels = args.out / "images" / "train", args.out / "labels" / "train"
    out_images.mkdir(parents=True, exist_ok=True)
    out_labels.mkdir(parents=True, exist_ok=True)
    counts: Counter = Counter()
    for i in range(args.count):
        synthesize(objects, backgrounds, out_images, out_labels, i, args, rng, counts)
        if (i + 1) % 100 == 0:
            print(f"{i + 1}/{args.count} foto")

    print("\nPotongan sumber per kelas -> jumlah tempelan di foto sintetis")
    for c in range(NUM_CLASSES):
        print(f"  kelas {c:2d}: {len(objects[c]):5d} potongan -> {counts[c]:6d} tempelan")
    print(f"\nSelesai: {args.count} foto di {out_images}")


if __name__ == "__main__":
    main()
