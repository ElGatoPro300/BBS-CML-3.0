"""Check the keyframe economy of the runs that change at the same step after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("KeyframeEconomyCheck")
