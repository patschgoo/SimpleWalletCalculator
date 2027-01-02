"""The pictures as a few small sheets, printed as base64 between SHEET lines."""
import base64, glob, io, sys
from PIL import Image

fs = sorted(glob.glob(sys.argv[1] + "/*.png"))
for i in range(0, len(fs), 12):
    c = Image.new("RGB", (6 * 330, 2 * 733))
    for k, f in enumerate(fs[i:i + 12]):
        c.paste(Image.open(f).convert("RGB").resize((324, 720)), (k % 6 * 330, k // 6 * 733))
    b = io.BytesIO()
    c.save(b, "WEBP", quality=62)
    print("SHEET", i)
    print(base64.encodebytes(b.getvalue()).decode().strip())
    print("END")
print(open(sys.argv[1] + "/screens.txt").read())
