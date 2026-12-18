#!/usr/bin/env python3
"""Fetches the French public drug database (BDPM) and writes the extract embedded in the app.

Source: Base de données publique des médicaments (ANSM / HAS / Assurance Maladie), Licence Ouverte Etalab.

The extract is generated, never committed. The Gradle build runs this script when the extract is missing, more
than a week old, when this file has changed, or with -Prappels.bdpm.update=true.

By hand, from the repository root (standard library only):
  python3 -I scripts/build_bdpm.py                  download the current files and write the extract
  python3 -I scripts/build_bdpm.py --raw data/raw   use files already downloaded there
"""
import argparse
import datetime
import http.client
import json
import re
import sys
import tempfile
import urllib.request
from pathlib import Path

BASE_URL = "https://base-donnees-publique.medicaments.gouv.fr/download/file/{}.txt"
FILES = ("CIS_bdpm", "CIS_CIP_bdpm")
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "android/app/build/generated/bdpm/assets/bdpm"

# Countable units: the number read is a number of intakes
DISCRETE = {
    "comprimé", "gélule", "capsule", "pastille", "suppositoire", "ovule", "gomme", "dose", "lyophilisat", "sachet",
    "patch", "dispositif", "ampoule", "stylo", "seringue", "implant", "film", "tablette", "bâton", "bandelette",
    "carpule", "cartouche", "inhalation", "pilule",
}
MEASURES = {"ml", "l", "g", "mg", "kg"}

LEADING = re.compile(r"^(\d+)\s+(?!x\b)")
CONTAINER = re.compile(
    r"^(\d+)\s+(sachet|récipient|stylo|seringue|ampoule|flacon|tube|pot|poche|cartouche|"
    r"applicateur|pilulier|boîte|boite|étui|dispositif)",
    re.IGNORECASE,
)
OF = re.compile(r"\bde\s+(\d+(?:[.,]\d+)?)\s*([a-zA-Zéèêâîôûç]+)", re.IGNORECASE)


def singular(word):
    w = word.lower()
    return w[:-1] if w.endswith("s") and w[:-1] in DISCRETE else w


def parse_units(label):
    """(amount, unit, reliable) read in a box label, or (None, None, False).

    The amount per box only exists in this text: "[N containers] ... de M unit(s)". Not reliable for volumes,
    weights and likely ambiguities. The user can always correct it in the app.
    """
    matches = list(OF.finditer(label))
    container = CONTAINER.match(label)
    kind = container.group(2).lower().replace("boite", "boîte") if container else None
    if not matches:
        # "90 sachet(s) ...": the containers are what is counted
        return (int(container.group(1)), kind, True) if container else (None, None, False)
    # The last "de N unit" is usually the content of one container
    for m in reversed(matches):
        amount, unit = float(m.group(1).replace(",", ".")), singular(m.group(2))
        if unit not in DISCRETE and unit not in MEASURES:
            continue
        leading = LEADING.match(label)
        times = int(leading.group(1)) if leading else 1
        discrete = unit in DISCRETE
        if not discrete and container and (times > 1 or (kind in SINGLE_USE and "multidose" not in label.lower())):
            # "20 récipients de 0,3 ml", "1 ampoule de 5 ml": count the containers, each one is a dose
            return times, kind, True
        total = amount * times
        return (int(total) if total == int(total) else total), unit, discrete and len(matches) == 1
    # "de N" of an unknown unit (cm2...): count the containers, unless a generic box whose content stays unknown
    if container and kind not in ("boîte", "étui"):
        return int(container.group(1)), kind, True
    return None, None, False


# Used whole, one per intake: counted as they are (5 ampoules, 20 single-dose containers), not by their volume
SINGLE_USE = {"ampoule", "seringue", "stylo", "cartouche", "poche", "récipient", "sachet", "applicateur"}

# What cannot be counted in units: a cream is not taken by the gram, drops not by the ml, a syrup not by the
# spoonful, and the "200 doses" of an inhaler or a nasal spray are only approximate. These containers are counted
# themselves (a tube, a bottle…), the app's "by container" mode
COUNTED_BY_CONTAINER = {"flacon", "tube", "pot"}
# The doses of these containers are approximate too (inhalers, sprays), unlike a blister of tablets
DOSED_CONTAINERS = COUNTED_BY_CONTAINER | {"cartouche"}
SINGLE_USE_WORDS = re.compile(r"\b(ampoule|seringue|stylo|cartouche|poche|sachet)", re.IGNORECASE)
# Where a label does not start with the number of containers, the first of these words names it
CONTAINER_WORDS = re.compile(r"\b(flacon|tube|pot|bouteille|récipient|boîte|boite)", re.IGNORECASE)
# A measure in mg is often a strength read by mistake (tablets): only trust it for a container known by its name
VOLUMES_AND_WEIGHTS = {"ml", "l", "g", "kg"}


def container_kind(label, unit):
    """Name of the container ("tube", "flacon", "bouteille"…) when the box holds one that is not counted exactly,
    otherwise "": a measure (30 g, 10 ml, even when the label does not name its container: then "contenant"), or
    the approximate doses of an inhaler or a spray. What is used whole (ampoules, syringes) is counted in units."""
    container = CONTAINER.match(label)
    kind = container.group(2).lower().replace("boite", "boîte") if container else ""
    if unit in MEASURES:
        if kind in COUNTED_BY_CONTAINER:
            return kind
        if unit not in VOLUMES_AND_WEIGHTS:
            return ""
        if kind:
            return kind
        named = CONTAINER_WORDS.search(label)
        if named:
            return named.group(1).lower().replace("boite", "boîte")
        # "6 (3 x 2) stylos de 0,4 ml": used whole, but the count is not at the start of the label
        return "" if SINGLE_USE_WORDS.search(label) else "contenant"
    return kind if unit == "dose" and kind in DOSED_CONTAINERS else ""


def rows(path):
    raw = path.read_bytes()
    try:
        text = raw.decode("utf-8")  # the encoding differs from one file to the other
    except UnicodeDecodeError:
        text = raw.decode("iso-8859-1")
    for line in text.split("\n"):
        if line.strip():
            yield [c.strip() for c in line.split("\t")]


def clean(s):
    return " ".join(s.split())


def extract(raw):
    """One line per marketed box: CIP13, name, form, amount, unit, 1 if the amount is reliable, container.

    The last field is "tube", "flacon", "pot" or "cartouche" when what the box holds is a measure of one container (30 g
    of cream, 10 ml of eye drops) or the approximate doses of an inhaler: the app then counts containers, not grams or doses. Empty otherwise."""
    drugs = {r[0]: (clean(r[1]), clean(r[2])) for r in rows(raw / "CIS_bdpm.txt")
             if len(r) >= 7 and r[6] == "Commercialisée"}
    lines = {}
    for r in rows(raw / "CIS_CIP_bdpm.txt"):
        if len(r) < 7 or r[0] not in drugs:
            continue
        if r[3] != "Présentation active" or r[4] != "Déclaration de commercialisation":
            continue
        cip13 = r[6]
        if not re.fullmatch(r"\d{13}", cip13) or cip13 in lines:
            continue
        amount, unit, reliable = parse_units(r[2])
        name, form = drugs[r[0]]
        lines[cip13] = "\t".join(
            (cip13, name, form, "" if amount is None else str(amount), unit or "", "1" if reliable else "0",
             container_kind(r[2], unit)))
    return [lines[k] for k in sorted(lines)]


def download(raw):
    for name in FILES:
        url = BASE_URL.format(name)
        print(f"Downloading {url}", file=sys.stderr)
        with urllib.request.urlopen(url, timeout=30) as r:
            (raw / f"{name}.txt").write_bytes(r.read())


def build(raw):
    """Downloads into a temporary folder unless [raw] is given, then writes the extract and its date."""
    with tempfile.TemporaryDirectory() as tmp:
        if raw is None:
            raw = Path(tmp)
            download(raw)
        lines = extract(raw)
        date = datetime.date.fromtimestamp((raw / "CIS_CIP_bdpm.txt").stat().st_mtime).isoformat()
    # A truncated or reformatted download must not silently replace a good database
    if len(lines) < 10000:
        raise ValueError(f"only {len(lines)} boxes found: has the source changed?")
    OUT.mkdir(parents=True, exist_ok=True)
    data = OUT / "presentations.tsv"
    data.write_text("".join(line + "\n" for line in lines), encoding="utf-8")
    (OUT / "version.json").write_text(json.dumps({"date": date, "presentations": len(lines)}, indent=2) + "\n")
    print(f"{len(lines)} boxes of {date}, {data.stat().st_size / 1e6:.1f} MB, in {OUT.relative_to(ROOT)}")


def main():
    parser = argparse.ArgumentParser(description="Writes the drug database extract embedded in the app.")
    parser.add_argument("--raw", type=Path, help="use files already downloaded in this folder")
    parser.add_argument("--keep-on-failure", action="store_true",
                        help="if the new database cannot be had, keep the existing one and succeed")
    args = parser.parse_args()
    try:
        build(args.raw)
    except (OSError, ValueError, http.client.HTTPException) as e:  # the latter: a download cut short
        if args.keep_on_failure and (OUT / "presentations.tsv").exists() and (OUT / "version.json").exists():
            date = json.loads((OUT / "version.json").read_text())["date"]
            print(f"WARNING: drug database not updated, keeping the one of {date}: {e}", file=sys.stderr)
        else:
            sys.exit(f"Drug database not written: {e}")


if __name__ == "__main__":
    main()
