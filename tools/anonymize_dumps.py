"""Turn real screen dumps into shareable test fixtures.

Every text/description is replaced by a token (t001, t002, ...). The same original string
always gets the same token across all files, so "which texts are equal" is preserved (that's
all the counter uses) but no real usernames, titles or captions are kept.

Usage: python3 -I tools/anonymize_dumps.py OUT_DIR DUMP.json [DUMP.json ...]
"""
import json
import sys
from pathlib import Path

tokens: dict[str, str] = {}


def token(value: str) -> str:
    if value not in tokens:
        tokens[value] = f"t{len(tokens) + 1:03d}"
    return tokens[value]


def scrub(node: dict) -> dict:
    out = {k: v for k, v in node.items() if k not in ("text", "desc", "kids")}
    for key in ("text", "desc"):
        if node.get(key):
            out[key] = token(node[key])
    if node.get("kids"):
        out["kids"] = [scrub(k) for k in node["kids"]]
    return out


def main() -> None:
    out_dir = Path(sys.argv[1])
    out_dir.mkdir(parents=True, exist_ok=True)
    for i, path in enumerate(sorted(sys.argv[2:]), start=1):
        dump = json.loads(Path(path).read_text(encoding="utf-8"))
        dump["root"] = scrub(dump["root"])
        dump["savedAt"] = f"anonymized frame {i}"
        (out_dir / f"{i:02d}.json").write_text(json.dumps(dump, indent=1, ensure_ascii=False), encoding="utf-8")
    print(f"wrote {len(sys.argv) - 2} files, {len(tokens)} distinct texts")


if __name__ == "__main__":
    main()
