"""Makes the icons of the test version from the normal ones: orange, with a band that says TEST. Needs Pillow.
Usage: python3 tools/test-icons.py"""
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFont

root = Path(__file__).resolve().parent.parent
icons, out = root / "packaging/icons", root / "packaging/icons/test"
green, orange = (31, 90, 65), (180, 84, 10)


def marked(picture):
    picture = picture.convert("RGBA")
    red, _, _, alpha = picture.split()
    ground = red.point([255 - min(255, max(0, v - green[0]) * 255 // (169 - green[0])) for v in range(256)])
    picture = Image.composite(Image.new("RGBA", picture.size, orange + (255,)), picture, ground)
    left, top, right, bottom = alpha.getbbox()
    high = bottom - top
    band = Image.new("RGBA", picture.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(band)
    draw.rectangle((left, top + high * 0.74, right, top + high * 0.92), fill="white")
    draw.text(((left + right) / 2, top + high * 0.83), "TEST", fill=orange, font=ImageFont.load_default(high * 0.19), anchor="mm", stroke_width=high // 160, stroke_fill=orange)
    picture.alpha_composite(band)
    picture.putalpha(alpha)
    return picture


out.mkdir(exist_ok=True)
marked(Image.open(icons / "linux.png")).save(out / "linux.png", optimize=True)
windows = marked(Image.open(icons / "windows.ico"))
windows.save(out / "windows.ico", sizes=[(n, n) for n in (16, 24, 32, 48, 64, 128, 256)])
marked(Image.open(icons / "mac.icns")).save(out / "mac.icns")
phone = marked(Image.open(icons / "ios-1024.png")).convert("RGB")
place = root / "iosApp/iosApp/Assets.xcassets/AppIconTest.appiconset"
place.mkdir(exist_ok=True)
phone.save(place / "AppIcon.png", optimize=True)
(place / "Contents.json").write_text((place.parent / "AppIcon.appiconset/Contents.json").read_text())
