"""Numerical parity and CPU timings after gradlew compileClientJava (no game FPS claims)."""
import os
import argparse
import platform
from pathlib import Path
import shutil
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gpu", action="store_true")
    options = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    java_home = os.environ.get("JAVA_HOME")
    executable = "java.exe" if os.name == "nt" else "java"
    java = str(Path(java_home) / "bin" / executable) if java_home else shutil.which("java")
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    mapped = list((root / ".gradle/loom-cache/minecraftMaven/net/minecraft").rglob("*.jar"))
    mapped = [p for p in mapped if "1.21.11-net.fabricmc" in str(p) and "sources" not in p.name]
    classpath = [root / "build/classes/java/main", root / "build/classes/java/client", root / "src/main/resources", *mapped, *entries]
    if options.gpu:
        system = {"Windows": "windows", "Darwin": "macos", "Linux": "linux"}[platform.system()]
        classifier = "natives-" + system + ("-arm64" if platform.machine().lower() in ("arm64", "aarch64") else "")
        for entry in entries:
            jar = Path(entry)
            if any(jar.name.startswith(name + "-3.") for name in ("lwjgl", "lwjgl-glfw", "lwjgl-opengl")):
                classpath.extend(jar.parents[1].glob("**/*-" + classifier + ".jar"))
    with tempfile.TemporaryDirectory(prefix="bbs-bobj-") as directory:
        args = Path(directory) / "java.args"
        args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                        + '"\n"tools/checks/BOBJSkinningCheck.java"\n', encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)
        if options.gpu:
            args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                            + '"\n"tools/checks/BOBJGpuSkinningCheck.java"\n', encoding="utf-8")
            subprocess.run([java, "@" + str(args)], cwd=root, check=True)
            args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                            + '"\n"tools/checks/BOBJTangentsCheck.java"\n', encoding="utf-8")
            subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
