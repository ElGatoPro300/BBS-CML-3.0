"""Check the animation states of Trail copies of mob forms after gradlew compileJava."""
import os
from pathlib import Path
import shutil
import subprocess


def main():
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")) if java_home else shutil.which("java")
    subprocess.run([java, "-cp", str(root / "build/classes/java/main"), "tools/checks/MobTrailStateCheck.java"], cwd=root, check=True)


if __name__ == "__main__":
    main()
