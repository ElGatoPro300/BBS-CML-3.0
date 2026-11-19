"""Render native POV controls in English, Spanish and Chinese and exercise their bindings."""
import os
from pathlib import Path

from check_java_fixture import run_fixture

if __name__ == "__main__":
    result = Path(__file__).resolve().parents[1] / "build/PovUiClientCheck/result.txt"
    result.parent.mkdir(parents=True, exist_ok=True)
    result.unlink(missing_ok=True)
    os.environ["BBS_POV_CHECK_RESULT"] = str(result)
    run_fixture("PovUiClientCheck", True)
    if not result.is_file() or result.read_text(encoding="utf-8") != "PASS":
        raise SystemExit("POV UI fixture failed or did not finish; inspect the client log")
    if any(not result.with_name(locale + ".png").is_file() for locale in ("en_us", "es_es", "zh_cn")):
        raise SystemExit("POV UI fixture did not produce every requested screenshot")
