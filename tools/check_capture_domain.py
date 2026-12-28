"""Check the sessions, death timeline and conversion tracker of the mob capture after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("CaptureDomainCheck")
