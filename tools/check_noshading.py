"""Check the no shading rules and data after gradlew compileJava."""
import os
from pathlib import Path
import shutil
import subprocess


def main():
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")) if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    support = [Path(entry) for entry in entries if any(name in Path(entry).name for name in ("joml-", "fastutil", "gson", "slf4j", "guava", "datafixerupper", "brigadier", "logging-", "netty-", "commons-"))]
    minecraft = [Path(path) for path in (root / ".gradle/loom-cache/minecraftMaven").rglob("minecraft-common-*1.21.1*.jar") if "sources" not in path.name]
    classpath = [root / "build/classes/java/main", *support, *minecraft]
    subprocess.run([java, "-cp", os.pathsep.join(map(str, classpath)), "tools/checks/NoshadingCheck.java"], cwd=root, check=True)


if __name__ == "__main__":
    main()
