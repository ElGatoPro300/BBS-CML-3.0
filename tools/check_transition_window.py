"""Check the window of a texture transition and its held dissipation, after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("TransitionWindowCheck")
