"""Run focused checks after gradlew compileJava; --gpu also requires cached LWJGL natives.

No Gradle configuration, Minecraft instance, or external test dependency is needed.
The GPU check uses a hidden window and does not establish Iris/in-game parity.
"""

import argparse
import os
from pathlib import Path
import platform
import subprocess

import workspace


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gpu", action="store_true")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    java = workspace.java()
    if not (root / "build/classes/java/main").is_dir():
        parser.error("Run gradlew compileJava first.")
    subprocess.run([java, "-cp", "build/classes/java/main", "tools/checks/ColorEffectsCheck.java"], cwd=root, check=True)
    subprocess.run([java, "-cp", "build/classes/java/main", "tools/checks/ColorMaskCheck.java"], cwd=root, check=True)
    if not args.gpu:
        return
    entries = workspace.libraries()
    libraries = ("lwjgl", "lwjgl-glfw", "lwjgl-opengl")
    system = {"Windows": "windows", "Darwin": "macos", "Linux": "linux"}[platform.system()]
    arch = "-arm64" if platform.machine().lower() in ("arm64", "aarch64") else ""
    classifier = "natives-" + system + arch
    jars = set()
    for entry in entries:
        jar = Path(entry)
        if any(jar.name.startswith(name + "-3.") for name in libraries) and "natives" not in jar.name:
            jars.add(jar)
            jars.update(jar.parents[1].glob("**/*-" + classifier + ".jar"))
    if len(jars) != 6:
        parser.error("Expected three LWJGL libraries and their matching cached natives; run gradlew runClient first.")
    jars = sorted(jars)
    subprocess.run([java, "--enable-native-access=ALL-UNNAMED", "-cp", os.pathsep.join(map(str, jars)),
                    "tools/checks/ColorEffectsShaderCheck.java"], cwd=root, check=True)
    subprocess.run([java, "--enable-native-access=ALL-UNNAMED", "-cp", os.pathsep.join(map(str, jars)),
                    "tools/checks/GlowShaderCheck.java"], cwd=root, check=True)
    support = [Path(entry) for entry in entries
               if any(name in Path(entry).name for name in ("glsl-transformer-", "antlr4-runtime-", "joml-"))]
    mask_classpath = [root / "build/classes/java/main", root / "build/classes/java/client", root / "src/main/resources", *jars, *support]
    subprocess.run([java, "--enable-native-access=ALL-UNNAMED", "-cp", os.pathsep.join(map(str, mask_classpath)),
                    "tools/checks/ColorMaskShaderCheck.java"], cwd=root, check=True)
    subprocess.run([java, "--enable-native-access=ALL-UNNAMED", "-cp", os.pathsep.join(map(str, mask_classpath)),
                    "tools/checks/ColorLayersShaderCheck.java"], cwd=root, check=True)


if __name__ == "__main__":
    main()
