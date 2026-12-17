"""Check the isolation and the limits of the collaborative asset uploads (plain Java), after gradlew compileClientJava."""
from check_java_fixture import run_fixture


if __name__ == "__main__":
    run_fixture("AssetUploadTransferCheck")
