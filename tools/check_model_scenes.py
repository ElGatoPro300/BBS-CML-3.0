"""Verify pure scene readers after gradlew compileJava; optionally pass real scene paths."""
import os
import argparse
from pathlib import Path
import shutil
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bind-pose", action="store_true")
    parser.add_argument("--mineimator", action="store_true")
    parser.add_argument("scenes", nargs="*")
    options = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")) if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    mapped = [p for p in (root / ".gradle/loom-cache/minecraftMaven/net/minecraft").rglob("*.jar")
              if "1.21.11-net.fabricmc" in str(p) and "sources" not in p.name]
    classpath = [root / "build/classes/java/main", root / "build/classes/java/client", *mapped, *entries]
    with tempfile.TemporaryDirectory(prefix="bbs-scenes-") as directory:
        args = Path(directory) / "java.args"
        check = "MineimatorCheck" if options.mineimator else "FbxBindPoseCheck" if options.bind_pose else "SceneFormatsCheck"
        text = '-Xmx3G\n-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/") + '"\n"tools/checks/' + check + '.java"\n'
        text += "\n".join('"' + str(Path(p).resolve()).replace("\\", "/") + '"' for p in options.scenes)
        args.write_text(text, encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)
        if options.mineimator:
            args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                            + '"\n"tools/checks/MineimatorRenderOrderCheck.java"\n', encoding="utf-8")
            subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
