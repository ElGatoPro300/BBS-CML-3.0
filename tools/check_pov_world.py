"""Exercise native POV hands, camera and HUD in an actual vanilla/Iris world."""
import os
from pathlib import Path

from check_java_fixture import run_fixture

if __name__ == "__main__":
    result = Path(__file__).resolve().parents[1] / "build/PovWorldClientCheck/result.txt"
    result.parent.mkdir(parents=True, exist_ok=True)
    result.unlink(missing_ok=True)
    os.environ["BBS_POV_CHECK_RESULT"] = str(result)
    os.environ.setdefault("BBS_POV_SHADER_PACK", "ComplementaryReimagined_r5.9.3_IRLights")
    run_fixture("PovWorldClientCheck", True)
    if not result.is_file() or result.read_text(encoding="utf-8") != "PASS":
        raise SystemExit("POV world fixture failed or did not finish; inspect the client log")
