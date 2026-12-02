"""Check the maths of the texture layers (over, in place, maps, recipe, order) after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("TextureCompositionCheck")
