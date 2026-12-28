"""Check who may start a take and which replay a finished take belongs to after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("RecordingTakesCheck")
