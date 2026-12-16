"""Check actual model fog shaders and supported image decoders after compileClientJava.

The Java check writes its own test images; no game world is opened.
"""
import os
import platform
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
    mapped = [p for p in (root / ".gradle/loom-cache/minecraftMaven/net/minecraft").rglob("*.jar")
              if "1.21.1-net.fabricmc" in str(p) and "sources" not in p.name]
    classpath = [root / "build/classes/java/main", root / "build/classes/java/client",
                 root / "src/main/resources", *mapped, *entries]
    system = {"Windows": "windows", "Darwin": "macos", "Linux": "linux"}[platform.system()]
    classifier = "natives-" + system + ("-arm64" if platform.machine().lower() in ("arm64", "aarch64") else "")
    for entry in entries:
        jar = Path(entry)
        if any(jar.name.startswith(name + "-3.") for name in ("lwjgl", "lwjgl-glfw", "lwjgl-opengl", "lwjgl-stb")):
            classpath.extend(jar.parents[1].glob("**/*-" + classifier + ".jar"))
    with tempfile.TemporaryDirectory(prefix="bbs-fog-images-") as directory:
        folder = Path(directory) / "images"
        folder.mkdir()
        args = Path(directory) / "java.args"
        args.write_text('-cp\n"' + os.pathsep.join(map(str, classpath)).replace("\\", "/")
                        + '"\n"tools/checks/ModelFogTextureCheck.java"\n"'
                        + str(folder).replace("\\", "/") + '"\n', encoding="utf-8")
        subprocess.run([java, "@" + str(args)], cwd=root, check=True)


if __name__ == "__main__":
    main()
