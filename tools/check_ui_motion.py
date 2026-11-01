"""Check interface animation timing; --client also checks rendering and close lifecycles."""
import sys
import json
import re
from pathlib import Path

from check_java_fixture import run_fixture


def check_strings():
    root = Path(__file__).resolve().parents[1]
    folder = root / "src/client/resources/assets/bbs/assets/strings"
    english = json.loads((folder / "en_us.json").read_text(encoding="utf-8"))
    keys = ("bbs.config.appearance.ui_animations", "bbs.config.appearance.ui_animations-comment")
    placeholder = r"%(?:\d+\$)?[sdif]|\{\d+\}"
    files = list(folder.glob("*.json"))
    for path in files:
        pairs = json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=list)
        data = dict(pairs)
        assert len(data) == len(pairs), f"Duplicate translation key: {path.name}"
        for key in keys:
            value = data.get(key)
            assert isinstance(value, str) and value.strip(), f"Missing translation: {path.name}: {key}"
            assert re.findall(placeholder, value) == re.findall(placeholder, english[key]), path.name
            assert path.stem == "en_us" or value != english[key], f"English fallback: {path.name}: {key}"
    print(f"PASS: both motion setting keys in {len(files)} locales, valid JSON and matching placeholders", flush=True)


if __name__ == "__main__":
    check_strings()
    run_fixture("UIMotionCheck", "--client" in sys.argv,
                Path(__file__).resolve().parents[1] / "build/ui-motion-client")
