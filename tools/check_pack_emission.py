"""Check the emission boost adapter of the shader packs after gradlew compileClientJava."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile


def main():
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    executable = "java.exe" if os.name == "nt" else "java"
    java = str(Path(java_home) / "bin" / executable) if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    classpath = [root / "build/classes/java/main", root / "build/classes/java/client", root / "build/resources/main", *entries]
    with tempfile.TemporaryDirectory(prefix="bbs-pack-emission-") as directory:
        args = Path(directory) / "java.args"
        args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                        + '"\n"tools/checks/PackEmissionCheck.java"\n', encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
