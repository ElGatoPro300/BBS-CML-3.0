"""Check the mixing of texture layers in the client with real images; it prints PASS or FAIL and closes the game."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("TextureLayersCheck", True)
