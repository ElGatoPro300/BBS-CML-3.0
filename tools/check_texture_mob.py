"""Check mobs in the shared dissipation wave in a temporary world, in a game directory of its own; prints PASS or FAIL."""
from pathlib import Path

from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("TextureMobCheck", True, Path(__file__).resolve().parents[1] / "build" / "TextureMobCheck" / "game")
