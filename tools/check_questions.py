import pathlib
import sys

QUESTIONS = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/questions.txt"
MAX_LEVEL = 92
PER_LEVEL = 20

levels = {}
errors = []

for number, raw in enumerate(QUESTIONS.read_text(encoding="utf-8").splitlines(), 1):
    line = raw.strip()
    if not line or line.startswith("#"):
        continue
    parts = [p.strip() for p in line.split("|")]
    if len(parts) != 5 or not parts[0].isdigit() or not all(parts[1:]):
        errors.append(f"line {number}: expected level|question|correct|wrong1|wrong2")
        continue
    if len(set(parts[2:])) != 3:
        errors.append(f"line {number}: duplicate answer options")
    levels.setdefault(int(parts[0]), []).append(parts[1])

for level, texts in sorted(levels.items()):
    if not 1 <= level <= MAX_LEVEL:
        errors.append(f"level {level}: outside 1..{MAX_LEVEL}")
    if len(texts) != PER_LEVEL:
        errors.append(f"level {level}: has {len(texts)} questions, expected {PER_LEVEL}")
    if len(set(texts)) != len(texts):
        errors.append(f"level {level}: repeated question text")

print(f"{len(levels)} levels, {sum(len(t) for t in levels.values())} questions")
if errors:
    print("\n".join(errors))
    sys.exit(1)
