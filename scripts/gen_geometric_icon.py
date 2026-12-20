"""v0.1.70 简洁几何风应用图标：单一亮蓝底 + 白色极简云朵 + 一道青色几何折浪。
输出：mipmap-{mdpi..xxxhdpi}/ic_launcher[_round].png 与 e开发产物/图标设计/app_icon_geometric.png。
用法：python scripts/gen_geometric_icon.py
"""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
S = 1024 * 2  # 2x 超采样

BLUE = (37, 99, 235, 255)    # 单一亮蓝底
WHITE = (255, 255, 255, 255)
CYAN = (125, 226, 255, 255)  # 单道亮青折浪


def sc(v):
    return int(round(v * S / 1024))


def circle(d, cx, cy, r, fill):
    d.ellipse((sc(cx - r), sc(cy - r), sc(cx + r), sc(cy + r)), fill=fill)


def rounded_rect(d, x0, y0, x1, y1, r, fill):
    d.rounded_rectangle((sc(x0), sc(y0), sc(x1), sc(y1)), radius=sc(r), fill=fill)


def draw_icon() -> Image.Image:
    img = Image.new("RGBA", (S, S), BLUE)
    d = ImageDraw.Draw(img)

    # 极简云朵：两圆 + 扁平圆角底座（纯白，无描边）
    circle(d, 408, 448, 122, WHITE)
    circle(d, 540, 392, 158, WHITE)
    circle(d, 656, 456, 112, WHITE)
    rounded_rect(d, 286, 440, 768, 574, 66, WHITE)

    # 云朵底部几何负形：一个干净的向下 V（露出底色，形成极简「山/浪」符号）
    d.polygon([(sc(456), sc(574)), (sc(540), sc(488)), (sc(624), sc(574))], fill=BLUE)

    # 单道几何折浪（亮青，粗线条几何带）
    d.polygon([
        (sc(252), sc(650)), (sc(384), sc(732)), (sc(512), sc(658)),
        (sc(640), sc(732)), (sc(772), sc(650)),
        (sc(772), sc(716)), (sc(640), sc(798)), (sc(512), sc(724)),
        (sc(384), sc(798)), (sc(252), sc(716)),
    ], fill=CYAN)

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

    preview = Image.new("RGB", (1000, 560), (238, 244, 255))
    big = icon.resize((420, 420), Image.LANCZOS)
    preview.paste(big, (40, 70), big)
    rnd = big.convert("RGBA")
    rnd.putalpha(round_mask(420))
    preview.paste(rnd, (540, 70), rnd)
    preview.save(out_dir / "preview_simple_icon.jpg", quality=92)
    print("simple geometric icon generated")


if __name__ == "__main__":
    main()
