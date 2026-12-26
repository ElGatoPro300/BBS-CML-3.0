"""Check the import of Mine-imator projects (format, axes, easings, inheritance, rotations) after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("MineimatorImportCheck")
