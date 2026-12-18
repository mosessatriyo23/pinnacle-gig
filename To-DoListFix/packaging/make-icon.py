"""Gambar logo Pinnacle Gig: puncak gunung putih di atas kotak bergradasi brand.

Menghasilkan:
  src/main/resources/icons/app_logo.png  (ikon jendela JavaFX, 512 px)
  packaging/PinnacleGig.ico              (ikon exe/installer, 16-256 px)

Jalankan dari folder To-DoListFix:  python packaging/make-icon.py   (butuh Pillow)
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
S = 1024  # digambar besar lalu diperkecil supaya tepinya halus

# Warna brand (sama dengan .hero di styles.css)
STOPS = [(0.0, (0x4F, 0x46, 0xE5)), (0.55, (0x7C, 0x3A, 0xED)), (1.0, (0xDB, 0x27, 0x77))]


def lerp_color(t):
    for (t0, c0), (t1, c1) in zip(STOPS, STOPS[1:]):
        if t <= t1:
            k = (t - t0) / (t1 - t0)
            return tuple(round(a + (b - a) * k) for a, b in zip(c0, c1))
    return STOPS[-1][1]


def draw_logo():
    # Gradasi diagonal kiri-atas -> kanan-bawah
    grad = Image.new("RGB", (S, S))
    px = grad.load()
    for y in range(S):
        for x in range(S):
            px[x, y] = lerp_color((x + y) / (2 * (S - 1)))

    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, S - 1, S - 1), radius=int(S * 0.23), fill=255)
    logo = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    logo.paste(grad, (0, 0), mask)

    # Puncak gunung: path SVG sidebar "M2 20L9.5 6.5l4.5 7.5 2.8-3.8L22 20z" (viewBox 24)
    pts = [(2, 20), (9.5, 6.5), (14, 14), (16.8, 10.2), (22, 20)]
    scale, off_x, off_y = S * 0.62 / 20, S * 0.19 - 2 * (S * 0.62 / 20), S * 0.275 - 6.5 * (S * 0.62 / 20)
    poly = [(off_x + x * scale, off_y + y * scale) for x, y in pts]
    d = ImageDraw.Draw(logo)
    d.polygon(poly, fill=(255, 255, 255, 255))
    # Salju/aksen di puncak utama
    peak = poly[1]
    cap = [(peak[0], peak[1]),
           (peak[0] + 2.0 * scale, peak[1] + 3.6 * scale),
           (peak[0] + 0.7 * scale, peak[1] + 2.9 * scale),
           (peak[0] - 0.6 * scale, peak[1] + 3.8 * scale),
           (peak[0] - 1.9 * scale, peak[1] + 3.4 * scale)]
    d.polygon(cap, fill=(0xC7, 0xD2, 0xFE, 255))
    return logo


def main():
    logo = draw_logo()
    png = ROOT / "src/main/resources/icons/app_logo.png"
    png.parent.mkdir(parents=True, exist_ok=True)
    logo.resize((512, 512), Image.LANCZOS).save(png)

    ico = ROOT / "packaging/PinnacleGig.ico"
    logo.resize((256, 256), Image.LANCZOS).save(
        ico, sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    print("ditulis:", png, ico)


if __name__ == "__main__":
    main()
