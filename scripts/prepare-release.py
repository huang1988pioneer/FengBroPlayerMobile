"""Advance Android versions once per release relative to the current commit."""
import re
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
file = Path("app/build.gradle.kts")
base = subprocess.check_output(["git", "show", f"HEAD:{file}"], cwd=root, text=True)
path = root / file
source = path.read_text()


def bump(text, pattern):
    previous, = re.findall(pattern, base, re.MULTILINE)
    current, = re.findall(pattern, text, re.MULTILINE)
    prefix, dot, number = previous.rpartition(".")
    target = prefix + dot + str(int(number) + 1)
    if current not in (previous, target):
        raise SystemExit(f"Unexpected version {current}, expected {previous} or {target}")
    match = re.search(pattern, text, re.MULTILINE)
    return text[:match.start(1)] + target + text[match.end(1):]


updated = bump(source, r'^\s*versionName\s*=\s*"(\d+\.\d+\.\d+)"')
updated = bump(updated, r'^\s*versionCode\s*=\s*(\d+)\b')
if updated != source:
    path.write_text(updated)
