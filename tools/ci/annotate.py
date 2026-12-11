"""Turns a build log into GitHub annotations, so the results can be read without opening the run's logs.

Usage: python3 annotate.py <title> <log file> [level]
Prints compiler errors first, then the end of the log, packed into a few large annotations.
"""
import re
import sys

MAX_ANNOTATIONS = 9
CHUNK = 6000


def escape(text):
    return text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")


def main():
    title, path = sys.argv[1], sys.argv[2]
    level = sys.argv[3] if len(sys.argv) > 3 else "warning"
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            lines = f.read().splitlines()
    except FileNotFoundError:
        print(f"::{level} title={title}::no log at {path}")
        return
    interesting = re.compile(r"error:|warning: \[|FAILED|Exception|Caused by|Mixin|mixin|\[SpriteStream\]|What went wrong|Could not|BUILD |> Task .* FAILED|expected|found:|required:|symbol:|location:|tests completed")
    picked = []
    for i, line in enumerate(lines):
        if interesting.search(line):
            picked.extend(lines[i:i + 10] if "error:" in line else [line])
    body = "\n".join(dict.fromkeys(picked)) if picked else ""
    tail = "\n".join(lines[-80:]) if not picked else "\n".join(l for l in lines[-80:] if not l.lstrip().startswith("at "))
    text = (body + "\n----- end of log -----\n" + tail).strip()
    chunks = [text[i:i + CHUNK] for i in range(0, len(text), CHUNK)]
    if len(chunks) > MAX_ANNOTATIONS:
        chunks = chunks[:MAX_ANNOTATIONS - 1] + [chunks[-1]]
    for n, chunk in enumerate(chunks, 1):
        print(f"::{level} title={title} ({n}/{len(chunks)})::{escape(chunk)}")


if __name__ == "__main__":
    main()
