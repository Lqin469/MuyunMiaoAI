"""v0.1.69 几何风应用图标生成器：纯几何图形（对角切面背景 + 圆形拼合云朵 + 菱形浪花 + 星芒）
输出：mipmap-{mdpi..xxxhdpi}/ic_launcher[_round].png 与 e开发产物/图标设计/app_icon_geometric.png。
用法：python scripts/gen_geometric_icon.py
"""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
S = 1024 * 2  # 2x 超采样

COBALT = (27, 70, 204, 255)       # 深钴蓝
ROYAL = (42, 108, 255, 255)       # 亮宝蓝
WHITE = (255, 255, 255, 255)
CYAN = (86, 216, 255, 255)        # 亮青
AQUA = (160, 238, 255, 255)       # 浅青
NAVY = (18, 44, 132, 255)


def sc(v):
    return int(round(v * S / 1024))


def poly(d, pts, fill):
    d.polygon([(sc(x), sc(y)) for x, y in pts], fill=fill)


def circle(d, cx, cy, r, fill):
    d.ellipse((sc(cx - r), sc(cy - r), sc(cx + r), sc(cy + r)), fill=fill)


def rounded_rect(d, x0, y0, x1, y1, r, fill):
    d.rounded_rectangle((sc(x0), sc(y0), sc(x1), sc(y1)), radius=sc(r), fill=fill)


def diamond(d, cx, cy, rx, ry, fill):
    poly(d, [(cx, cy - ry), (cx + rx, cy), (cx, cy + ry), (cx - rx, cy)], fill)


def draw_icon() -> Image.Image:
    img = Image.new("RGBA", (S, S), COBALT)
    d = ImageDraw.Draw(img)

    # 1) 对角几何切面背景：右上亮宝蓝 / 左下深钴蓝
    poly(d, [(0, 0), (1024, 0), (1024, 1024)], ROYAL)
    poly(d, [(0, 0), (1024, 1024), (0, 1024)], COBALT)
    # 右下角深色几何三角，稳住重心
    poly(d, [(1024, 560), (1024, 1024), (560, 1024)], NAVY)

    # 2) 大圆几何光晕（右上，低对比亮蓝）
    circle(d, 760, 250, 250, (58, 128, 255, 255))
    # 右上角再叠一道半圆弧切面
    circle(d, 760, 250, 190, (64, 138, 255, 255))

    # 3) 云朵主体：三个圆 + 扁平底（几何拼合）
    cloud = WHITE
    circle(d, 406, 448, 118, cloud)
    circle(d, 524, 388, 154, cloud)
    circle(d, 648, 452, 112, cloud)
    rounded_rect(d, 288, 432, 760, 570, 64, cloud)

    # 云朵内的几何负形：鲸尾/波浪 V（钴蓝）
    poly(d, [(438, 566), (524, 470), (610, 566), (552, 566), (524, 530), (496, 566)], COBALT)

    # 4) 浪花：云下两道折线几何浪（亮青 + 浅青）
    poly(d, [
        (250, 632), (360, 706), (512, 632), (664, 706), (774, 632),
        (774, 698), (664, 772), (512, 698), (360, 772), (250, 698),
    ], CYAN)
    poly(d, [
        (330, 764), (512, 846), (694, 764),
        (694, 818), (512, 900), (330, 818),
    ], AQUA)

    # 5) 几何星芒（右上角菱形）与几何小圆点
    diamond(d, 842, 232, 66, 96, WHITE)
    diamond(d, 842, 232, 24, 38, CYAN)
    circle(d, 250, 250, 26, CYAN)
    circle(d, 196, 320, 12, AQUA)

    return img.resize((1024, 1024), Image.LANCZOS)


def round_mask(size: int) -> Image.Image:
    big = size * 4
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, big - 1, big - 1), fill=255)
    return mask.resize((size, size), Image.LANCZOS)


def main():
    icon = draw_icon()
    out_dir = ROOT / "e开发产物" / "图标设计"
    out_dir.mkdir(parents=True, exist_ok=True)
    icon.save(out_dir / "app_icon_geometric.png")

    sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    res = ROOT / "app" / "src" / "main" / "res"
    for density, size in sizes.items():
        folder = res / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        sq = icon.resize((size, size), Image.LANCZOS)
        sq.save(folder / "ic_launcher.png")
        rnd = sq.convert("RGBA")
        rnd.putalpha(round_mask(size))
        rnd.save(folder / "ic_launcher_round.png")

    # 预览图（浅色底 + 圆角裁切示意）
    preview = Image.new("RGB", (1000, 560), (238, 244, 255))
    big = icon.resize((420, 420), Image.LANCZOS)
    preview.paste(big, (40, 70), big)
    mask = round_mask(420)
    rnd = big.convert("RGBA")
    rnd.putalpha(mask)
    preview.paste(rnd, (540, 70), rnd)
    preview.save(out_dir / "preview_geometric_icon.jpg", quality=92)
    print("geometric icon generated")


if __name__ == "__main__":
    main()
