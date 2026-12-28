"""Check the shared particle engine domain and the dynamic track containers of the forms after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("ParticleEmissionCheck")
