"""Check fill, native pixel snapshots, and mixed resize/paint history after compileClientJava.

Uses cached Loom dependencies. --gpu checks uploads; --client runs the UI fixture in Minecraft.
Shader compatibility still needs a world and an enabled shader pack.
"""
import os
import json
import zipfile
from pathlib import Path
import platform
import shutil
import subprocess
import tempfile
import sys


def check_client(root):
    from build_addon_example import workspace_classpath

    output = root / "build/texture-workspace-check"
    classes = output / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    args = output / "compile.args"
    command = ["--release", "21", "-encoding", "UTF-8", "-cp", workspace_classpath(root),
               "-d", str(classes), str(root / "tools/checks/TextureWorkspaceCheck.java")]
    args.write_text("\n".join('"' + item.replace("\\", "/") + '"' for item in command), encoding="utf-8")
    subprocess.run([shutil.which("javac") or "javac", "@" + str(args)], cwd=root, check=True)
    jar_path = output / "workspace-check-client-dev.jar"
    manifest = {"schemaVersion": 1, "id": "bbs_texture_workspace_check", "version": "1.0.0",
                "environment": "client", "entrypoints": {"bbs-client-addon": ["checks.textures.TextureWorkspaceCheck"]},
                "depends": {"bbs": "*", "minecraft": "~1.21.1"}}
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as jar:
        for file in classes.rglob("TextureWorkspaceCheck*.class"):
            jar.write(file, file.relative_to(classes).as_posix())
        jar.writestr("fabric.mod.json", json.dumps(manifest))
    env = dict(os.environ)
    env["JAVA_TOOL_OPTIONS"] = (env.get("JAVA_TOOL_OPTIONS", "") + " -Dfabric.addMods=" + jar_path.as_posix()).strip()
    print("Development UI checks run at client startup; render capture: build/texture-workspace-check/workspace.png", flush=True)
    gradle = str(root / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    subprocess.run([gradle, "runClient", "--console=plain"], cwd=root, env=env, check=True)


def main():
    root = Path(__file__).resolve().parents[1]
    if "--client" in sys.argv:
        check_client(root)
        return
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
