"""Check the single capability walk and the frame cache of the modifiers after gradlew compileClientJava."""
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
    classpath = [root / "build/classes/java/main", *entries]
    with tempfile.TemporaryDirectory(prefix="bbs-modifier-capability-") as directory:
        args = Path(directory) / "java.args"
        args.write_text('-Dbbs.debug.modifierProfile=true\n-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                        + '"\n"tools/checks/ModifierCapabilityCheck.java"\n', encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
