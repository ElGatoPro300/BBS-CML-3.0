"""Check the shared wave of a dissipation, scene model maps and copy times in the client; it prints PASS or FAIL and closes the game."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("TextureWaveCheck", True)
