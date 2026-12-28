"""Check the single capability walk and the frame cache of the modifiers after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("ModifierCapabilityCheck", options=["-Dbbs.debug.modifierProfile=true"])
