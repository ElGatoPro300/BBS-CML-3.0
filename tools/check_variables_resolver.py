"""Check the evaluation of the variables timeline in the domain (VT2) after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("VariablesResolverCheck")
