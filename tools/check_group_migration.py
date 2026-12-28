"""Check the migration of 2.2 replay groups after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("GroupMigrationCheck")
