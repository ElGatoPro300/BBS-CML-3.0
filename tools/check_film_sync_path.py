"""Check the paths and the edit log of the live film sync after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("FilmSyncPathCheck")
