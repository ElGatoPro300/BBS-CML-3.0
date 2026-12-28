"""Check the flat NBT, the diff and the key rules of the mob NBT tracks after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("NbtTracksDomainCheck")
