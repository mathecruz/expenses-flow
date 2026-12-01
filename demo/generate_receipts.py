"""Generates the two demo receipts (python3 demo/generate_receipts.py).

usecases/happy/receipt.png      -> small itemized lunch, expected APPROVE
usecases/suspicious/receipt.png -> itemized client dinner over the $500 pre-approval
                                   threshold with the budget almost spent, expected REVIEW
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent.parent / "usecases"
FONT = "/System/Library/Fonts/Menlo.ttc"


def receipt(name, header, lines, total_lines, footer):
    font = ImageFont.truetype(FONT, 22)
    bold = ImageFont.truetype(FONT, 28)
    width, height = 620, 260 + 36 * (len(header) + len(lines) + len(total_lines) + len(footer))
    img = Image.new("RGB", (width, height), "white")
    draw = ImageDraw.Draw(img)
    y = 40
    for i, text in enumerate(header):
        f = bold if i == 0 else font
        w = draw.textlength(text, font=f)
        draw.text(((width - w) / 2, y), text, fill="black", font=f)
        y += 40 if i == 0 else 32
    y += 20
    draw.line((40, y, width - 40, y), fill="black", width=2)
    y += 24
    for left, right in lines:
        draw.text((40, y), left, fill="black", font=font)
        draw.text((width - 40 - draw.textlength(right, font=font), y), right, fill="black", font=font)
        y += 36
    y += 8
    draw.line((40, y, width - 40, y), fill="black", width=2)
    y += 20
    for left, right in total_lines:
        f = bold if left == "TOTAL" else font
        draw.text((40, y), left, fill="black", font=f)
        draw.text((width - 40 - draw.textlength(right, font=f), y), right, fill="black", font=f)
        y += 40
    y += 24
    for text in footer:
        w = draw.textlength(text, font=font)
        draw.text(((width - w) / 2, y), text, fill="black", font=font)
        y += 32
    img.save(OUT / name / "receipt.png")


receipt(
    "happy",
    ["HARBOR STREET DELI", "218 Market St, San Francisco, CA", "Tel (415) 555-0142",
     "Date: 2026-11-27   Time: 12:41"],
    [("1 Turkey Club Sandwich", "13.50"), ("1 Iced Tea", "3.25")],
    [("Subtotal", "16.75"), ("Sales Tax 8.5%", "1.42"), ("TOTAL", "USD 18.17"), ("VISA ****4821", "18.17")],
    ["Order #20471", "Thank you!"],
)

receipt(
    "suspicious",
    ["TRATTORIA DEL PORTO", "450 Embarcadero, San Francisco, CA", "Tel (415) 555-0187",
     "Date: 2026-11-26   Time: 20:15", "Table 12 - Guests: 4"],
    [("4 Burrata Appetizer", "72.00"), ("4 Dry-Aged Ribeye", "296.00"),
     ("4 Tiramisu", "56.00"), ("4 Sparkling Water", "28.00")],
    [("Subtotal", "452.00"), ("Sales Tax 8.5%", "38.42"), ("Gratuity 18%", "81.36"),
     ("TOTAL", "USD 571.78"), ("VISA ****4821", "571.78")],
    ["Order #88213", "Thank you!"],
)
