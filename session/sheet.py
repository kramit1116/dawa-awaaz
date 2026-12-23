"""Put screenshots side by side: python3 sheet.py out.png name..."""
import sys
from pathlib import Path
from PIL import Image

shots = Path(__file__).parent / "app/build/shots"
pictures = [Image.open(shots / f"{n}.png") for n in sys.argv[2:]]
height = max(p.height for p in pictures)
sheet = Image.new("RGB", (sum(p.width + 16 for p in pictures), height), "white")
x = 0
for p in pictures:
    sheet.paste(p, (x, 0))
    x += p.width + 16
sheet.resize((sheet.width // 2, sheet.height // 2)).save(sys.argv[1])
