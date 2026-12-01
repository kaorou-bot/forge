"""Audit the curated Rogue Commander Chinese resources against the checked-out game data.
Run with: python forge-gui/tools/verify-rogue-zh.py   (standard library only).
"""
from collections import Counter
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
LANG = ROOT / "forge-gui/res/languages"
MODE = ROOT / "forge-gui/src/main/java/forge/gamemodes/rogue"
RES = ROOT / "forge-gui/res/rogue"


def check(ok, message):
    if not ok:
        raise ValueError(message)


def read(path):
    return path.read_text(encoding="utf-8-sig")


def run():
    keys = {}
    for line in read(LANG / "zh-CN.properties").splitlines():
        key, sep, val = line.partition("=")
        if sep and key.startswith("rogue."):
            check(key not in keys, f"duplicate translation: {key}")
            keys[key] = val

    def translated(key):
        check(re.search(r"[\u3400-\u9fff]", keys.get(key, "")), f"missing Chinese: {key}")

    effect_count = 0
    for family in ("ChestEffect", "NPCEffect", "WrathfulEffect", "CursedEffect", "WoundEffect",
                   "AetherEffect", "CustomRunModification", "DescensionLevel"):
        for member in re.findall(r"^    ([A-Z][A-Z_0-9]*)\(", read(MODE / "effect" / (family + ".java")), re.M):
            effect_count += 1
            for field in ("name", "description"):
                translated(f"rogue.mod.{family}.{member}.{field}")

    # Tutorial arguments are compile-time strings, sometimes joined across source lines.
    # Mask their contents before counting argument commas; commas inside prose aren't separators.
    chunks = re.findall(r"^  ([A-Z][A-Z0-9_]*)\((.*?)^  \)[,;]", read(MODE / "RogueTutorial.java"), re.M | re.S)
    check(chunks, "could not find RogueTutorial enum entries")
    for member, arguments in chunks:
        masked = re.sub(r'"(?:\\.|[^"\\])*"', '""', arguments)
        for i in range(masked.count(",") + 1):
            translated(f"rogue.tutorial.{member}." + ("title" if i == 0 else str(i)))

    scripts = {}
    for path in (RES / "cards").glob("*.txt"):
        fields = dict(line.split(":", 1) for line in read(path).splitlines() if ":" in line)
        name = fields["Name"]
        check(name not in scripts, f"duplicate card: {name}")
        scripts[name] = fields["Oracle"]
    seen = set()
    for line in read(LANG / "rogue-cards-zh-CN.txt").splitlines():
        name, zh, typ, oracle = line.split("|", 3)
        check(name not in seen and name in scripts, f"unexpected or duplicate card: {name}")
        check(all(re.search(r"[\u3400-\u9fff]", v) for v in (zh, typ, oracle)), f"incomplete card: {name}")
        source = scripts[name]
        for marker in (r"\{[^}]+\}", r"\\n", r"[+-]\d+/[+-]\d+"):
            check(Counter(re.findall(marker, source)) == Counter(re.findall(marker, oracle)),
                  f"changed rule symbols or paragraphs: {name} ({marker})")
        seen.add(name)
    check(seen == set(scripts), "missing special cards: " + ", ".join(sorted(set(scripts) - seen)))
    print(f"PASS: {len(seen)} card scripts, {effect_count} effects, {len(chunks)} tutorials")


if __name__ == "__main__":
    try:
        run()
    except (OSError, KeyError, ValueError) as error:
        sys.exit(str(error))
