"""Check the no shading rules and data after gradlew build and configureClientLaunch."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("NoshadingCheck")
