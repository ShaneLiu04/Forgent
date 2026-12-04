from PIL import Image, ImageDraw, ImageFont
import os

# 生成 256x256 图标：深蓝背景 + 青色爪印/鹰爪
size = 256
img = Image.new('RGBA', (size, size), (15, 23, 42, 255))
draw = ImageDraw.Draw(img)

# 外圈
draw.ellipse([12, 12, size - 12, size - 12], outline=(56, 189, 248, 255), width=8)

# 爪印主体（三个尖爪）
color = (56, 189, 248, 255)
centers = [(95, 110), (128, 95), (161, 110)]
for cx, cy in centers:
    draw.ellipse([cx - 18, cy - 40, cx + 18, cy + 30], fill=color)
    draw.polygon(
        [(cx - 18, cy - 10), (cx + 18, cy - 10), (cx, cy + 55)],
        fill=color,
    )

# 掌心
draw.ellipse([100, 130, 156, 185], fill=color)

# 文字 AC
try:
    font = ImageFont.truetype("arial.ttf", 48)
except Exception:
    font = ImageFont.load_default()
draw.text((size // 2, size - 40), "AC", fill=(15, 23, 42, 255), font=font, anchor="mm")

base = os.path.dirname(os.path.abspath(__file__))

# ICO 多尺寸
ico_sizes = [16, 24, 32, 48, 64, 128, 256]
img.save(os.path.join(base, "icon.ico"), sizes=[(s, s) for s in ico_sizes])

# PNG
img.save(os.path.join(base, "icon.png"))

# macOS icns 通过 1024 再缩放生成
img1024 = img.resize((1024, 1024), Image.Resampling.LANCZOS)
img1024.save(os.path.join(base, "icon-1024.png"))
print("Icons generated.")
