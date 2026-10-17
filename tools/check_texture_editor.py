"""Check fill, native pixel snapshots, and mixed resize/paint history after compileClientJava.

Uses cached Loom dependencies. Does not establish in-game UI or shader compatibility.
"""
import os
from pathlib import Path
import platform
import shutil
import subprocess
import tempfile
import sys


def main():
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    executable = "java.exe" if os.name == "nt" else "java"
    java = str(Path(java_home) / "bin" / executable) if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    system = {"Windows": "windows", "Darwin": "macos", "Linux": "linux"}[platform.system()]
    classifier = "natives-" + system + ("-arm64" if platform.machine().lower() in ("arm64", "aarch64") else "")
    classpath = [root / "build/classes/java/main", root / "build/classes/java/client", *entries]
    for entry in entries:
        jar = Path(entry)
        if jar.name.startswith("lwjgl") and "natives-" not in jar.name:
            classpath.extend(jar.parents[1].glob("**/*-" + classifier + ".jar"))
    with tempfile.TemporaryDirectory(prefix="bbs-texture-check-") as directory:
        args = Path(directory) / "java.args"
        args.write_text('--enable-native-access=ALL-UNNAMED\n-cp\n"'
                        + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                        + '"\n"tools/checks/' + ("TextureSurfaceCheck.java" if "--gpu" in sys.argv else "TextureEditingCheck.java") + '"\n', encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
