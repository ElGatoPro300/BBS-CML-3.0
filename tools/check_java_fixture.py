"""Run a development Java fixture directly or as a temporary Fabric client addon."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

import workspace


def run_fixture(name, client=False, game_dir=None, options=()):
    root = Path(__file__).resolve().parents[1]
    source = root / "tools/checks" / (name + ".java")
    if not client:
        classpath = workspace.classpath()
        with tempfile.TemporaryDirectory(prefix="bbs-java-fixture-") as directory:
            args = Path(directory) / "check.args"
            args.write_text("".join(option + "\n" for option in options) + '-cp\n"' + classpath.replace("\\", "/")
                            + '"\n"' + source.as_posix() + '"\n', encoding="utf-8")
            subprocess.run([workspace.java(), "@" + str(args)], cwd=root, check=True)
        return
    output = root / "build" / name
    classes = output / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    args = output / "compile.args"
    mod_manifest = json.loads((root / "src/main/resources/fabric.mod.json").read_text(encoding="utf-8"))
    helpers = list(source.parent.glob("PovClientCheck*.java")) if name.startswith("Pov") else []
    sources = sorted({*source.parent.glob(name + "*.java"), *helpers})
    command = ["--release", str(workspace.java_release()), "-encoding", "UTF-8", "-cp", workspace.classpath(),
               "-d", str(classes), *map(str, sources)]
    args.write_text("\n".join('"' + item.replace("\\", "/") + '"' for item in command), encoding="utf-8")
    subprocess.run([workspace.java("javac"), "@" + str(args)], cwd=root, check=True)
    # Starting Minecraft takes the focus and a long while: a script alone only compiles its fixture
    if "--client" not in sys.argv:
        print(name + " compiled; not run in Minecraft (pass --client to run it).")
        # Exit: the callers would look for the result of a run that did not happen
        sys.exit(0)
    jar_path = output / "fixture-client-dev.jar"
    manifest = {"schemaVersion": 1, "id": "bbs_" + name.lower(), "version": "1.0.0+" + hashlib.sha256(b"".join(file.read_bytes() for file in sources)).hexdigest()[:12],
                "environment": "client", "entrypoints": {"bbs-client-addon": [name]},
                "depends": {"bbs": "*", "minecraft": mod_manifest["depends"]["minecraft"]}}
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as jar:
        for file in sorted({*classes.rglob(name + "*.class"), *classes.rglob("PovClientCheck*.class")}):
            jar.write(file, file.relative_to(classes).as_posix())
        jar.writestr("fabric.mod.json", json.dumps(manifest))
    env = dict(os.environ, JAVA_HOME=str(workspace.java_home()))
    env["JAVA_TOOL_OPTIONS"] = (env.get("JAVA_TOOL_OPTIONS", "") + " -Dfabric.addMods=" + jar_path.as_posix()).strip()
    command = [str(root / ("gradlew.bat" if os.name == "nt" else "gradlew")),
               "runClient", "--console=plain"]
    if game_dir is not None:
        game_dir = Path(game_dir).resolve()
        game_dir.mkdir(parents=True, exist_ok=True)
        command.append("--args=--gameDir '" + game_dir.as_posix() + "'")
    subprocess.run(command, cwd=root, env=env, check=True)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Fixture launcher, nothing to check on its own. Usage: check_java_fixture.py <FixtureName> [--client]")
    else:
        run_fixture(sys.argv[1], "--client" in sys.argv)
