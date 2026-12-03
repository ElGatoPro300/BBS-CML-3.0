"""Check the interpolation of new keys of the choices of a Texture Transition (plain Java), after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("HeldChoiceKeysCheck")
