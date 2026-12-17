#!/usr/bin/env python3
# /// script
# requires-python = ">=3.12"
# dependencies = ["treepoem==3.29.0", "pylibdmtx==0.1.10", "pillow==13.0.0", "setuptools<81"]
# ///
"""Writes GS1 Datamatrix test images for a few drug boxes, to scan from a screen with the phones.

The boxes are listed in exemples/datamatrix/exemples.json: name (the PNG's name), code (CIP13), label (free text).
The images are written next to that file (exemples/datamatrix/<name>.png): outside the build, not committed.

Each code carries what French boxes print: (01) GTIN-14 = 0 + CIP13, (17) expiry, (10) batch, (21) serial. The CIP13
numbers are public, the batch and serial are made up: for testing the scanner only. The symbol is a real GS1
Datamatrix (FNC1 start, written by Barcode Writer in Pure PostScript through treepoem), and each image is read back
with libdmtx to check its text (libdmtx leaves out the FNC1 separators, so those are not checked).

Needs uv, Ghostscript (`gs`) and libdmtx (Debian: `apt install ghostscript libdmtx0b`):
  uv run scripts/make_test_datamatrix.py [exemples.json]
"""
import json
import sys
from pathlib import Path

import treepoem
from PIL import Image
from pylibdmtx.pylibdmtx import decode

GS = "\x1d"  # separates a variable-length field from the next one (FNC1 once printed)
DEFAULT = Path("exemples/datamatrix/exemples.json")


def gs1_text(cip13: str, n: int) -> tuple[str, str]:
    """The (human readable form for BWIPP, text the scanner returns) of box number n."""
    serial = f"{100000000000 + 7919 * n:012d}"
    batch = f"TEST{n}"
    human = f"(01)0{cip13}(17)301231(10){batch}(21){serial}"
    raw = f"010{cip13}17301231" + f"10{batch}{GS}21{serial}"
    return human, raw


def main() -> None:
    source = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT
    boxes = json.loads(source.read_text(encoding="utf-8"))
    for n, box in enumerate(boxes, 1):
        name, code = box["name"], box["code"]
        if not name or len(code) != 13 or not code.isdigit():
            sys.exit(f"name and a 13-digit code are required: {box}")
        human, raw = gs1_text(code, n)
        image = treepoem.generate_barcode(
            "gs1datamatrix", human, options={"format": "square"}, scale=8
        ).convert("L")
        # A quiet zone of white around the symbol, as wide as the standard asks for (a few modules)
        margin = 48
        framed = Image.new("L", (image.width + 2 * margin, image.height + 2 * margin), 255)
        framed.paste(image, (margin, margin))
        target = source.parent / f"{name}.png"
        framed.save(target)
        read = decode(framed, max_count=1)
        got = read[0].data.decode("ascii") if read else None
        # libdmtx drops the FNC1 characters instead of returning them as GS: compare without
        if got is None or got != raw.replace(GS, ""):
            sys.exit(f"{name}: read back {got!r}, expected {raw!r}")
        print(f"{target.name}  {code}  {box.get('label', '')}  {raw.replace(GS, '|')}")


if __name__ == "__main__":
    main()
