"""Numerical parity and CPU timings after gradlew compileClientJava (no game FPS claims)."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile


def main():
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin/java.exe") if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    mapped = list((root / ".gradle/loom-cache/minecraftMaven/net/minecraft").rglob("*.jar"))
    mapped = [p for p in mapped if "1.21.1-net.fabricmc" in str(p) and "sources" not in p.name]
    classpath = [root / "build/classes/java/main", *mapped, *entries]
    with tempfile.TemporaryDirectory(prefix="bbs-bobj-") as directory:
        args = Path(directory) / "java.args"
        args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                        + '"\n"tools/checks/BOBJSkinningCheck.java"\n', encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
