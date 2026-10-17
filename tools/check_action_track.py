"""Check paused action bindings; --client also checks saved tracks and UI in Minecraft."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile


def main():
    import sys
    root = Path(__file__).resolve().parents[1]
    source = root / "tools/checks/ActionTrackCheck.java"
    if "--client" not in sys.argv:
        entries = [str(root / "build/classes/java/main"), str(root / "build/classes/java/client"),
                   (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip()]
        java_home = os.environ.get("JAVA_HOME")
        java = str(Path(java_home) / "bin/java") if java_home else shutil.which("java")
        with tempfile.TemporaryDirectory(prefix="bbs-action-track-") as directory:
            args = Path(directory) / "check.args"
            args.write_text('-cp\n"' + os.pathsep.join(entries).replace("\\", "/")
                            + '"\n"' + source.as_posix() + '"\n', encoding="utf-8")
            subprocess.run([java, "@" + str(args)], cwd=root, check=True)
        return
    from build_addon_example import workspace_classpath
    output = root / "build/action-track-check"
    classes = output / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    args = output / "compile.args"
    command = ["--release", "21", "-encoding", "UTF-8", "-cp", workspace_classpath(root),
               "-d", str(classes), str(source)]
    args.write_text("\n".join('"' + item.replace("\\", "/") + '"' for item in command), encoding="utf-8")
    subprocess.run([shutil.which("javac") or "javac", "@" + str(args)], cwd=root, check=True)
    jar_path = output / "action-track-check-client-dev.jar"
    manifest = {"schemaVersion": 1, "id": "bbs_action_track_check", "version": "1.0.0",
                "environment": "client", "entrypoints": {"bbs-client-addon": ["ActionTrackCheck"]},
                "depends": {"bbs": "*", "minecraft": "~1.21.1"}}
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as jar:
        for file in classes.rglob("ActionTrackCheck*.class"):
            jar.write(file, file.relative_to(classes).as_posix())
        jar.writestr("fabric.mod.json", json.dumps(manifest))
    env = dict(os.environ)
    env["JAVA_TOOL_OPTIONS"] = (env.get("JAVA_TOOL_OPTIONS", "") + " -Dfabric.addMods=" + jar_path.as_posix()).strip()
    subprocess.run([str(root / ("gradlew.bat" if os.name == "nt" else "gradlew")),
                    "runClient", "--console=plain"], cwd=root, env=env, check=True)


if __name__ == "__main__":
    main()
