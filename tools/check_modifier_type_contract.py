"""Check the contract of every built-in modifier type after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("ModifierTypeContractCheck")
