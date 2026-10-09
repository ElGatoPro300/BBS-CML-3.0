"""Check celestial shader contracts after gradlew compileClientJava."""
import os
from pathlib import Path
import shutil
import subprocess


def main():
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")) if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    support = [Path(entry) for entry in entries if any(name in Path(entry).name for name in ("glsl-transformer-", "antlr4-runtime-", "joml-"))]
    classpath = [root / "build/classes/java/client", *support]
    subprocess.run([java, "-cp", os.pathsep.join(map(str, classpath)), "tools/checks/SkyCurveCheck.java"], cwd=root, check=True)


if __name__ == "__main__":
    main()
