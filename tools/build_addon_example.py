"""Build the named development addon against an existing Loom workspace (no Gradle changes)."""

import argparse
import json
from pathlib import Path
import re
import subprocess
import zipfile

import workspace


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", help="Named BBS/Minecraft/Fabric compilation classpath")
    parser.add_argument("--verify", action="store_true", help="Include in-game regression entrypoints")
    parser.add_argument("--output", type=Path, help="Alternative JAR path; useful while another fixture is loaded")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    example = root / "tools/templates/addon"
    output = root / "build/addon-example"
    classes = output / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    sources = sorted((example / "src/main/java").rglob("*.java"))
    sources += sorted((example / "src/client/java").rglob("*.java"))
    if args.verify:
        sources += sorted((example / "src/test/java").rglob("*.java"))
    classpath = args.classpath or workspace.classpath()
    compile_args = output / "compile.args"
    lines = ["--release", str(workspace.java_release()), "-encoding", "UTF-8", "-cp", classpath, "-d", str(classes)]
    lines += [str(source) for source in sources]
    compile_args.write_text("\n".join('"' + item.replace("\\", "/") + '"' for item in lines), encoding="utf-8")
    subprocess.run([workspace.java("javac"), "@" + str(compile_args)], check=True, cwd=root)
    manifest = json.loads((example / "src/main/resources/fabric.mod.json").read_text(encoding="utf-8"))
    if args.verify:
        manifest["entrypoints"]["bbs-addon"].append("example.bbs.VerificationAddon")
        manifest["entrypoints"]["bbs-client-addon"].append("example.bbs.ClientVerificationAddon")
    target = args.output.resolve() if args.output else output / ("bbs-example-verify-dev.jar" if args.verify else "bbs-example-dev.jar")
    target.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as jar:
        # Only package this invocation's compiled sources, so old verification classes cannot leak.
        class_names = set()
        for source in sources:
            package = re.search(r"^package ([\w.]+);", source.read_text(encoding="utf-8"), re.MULTILINE)
            prefix = package.group(1).replace(".", "/") + "/" if package else ""
            class_names.add(prefix + source.stem)
        for file in sorted(classes.rglob("*.class")):
            relative = file.relative_to(classes)
            class_name = (relative.parent / file.stem.split("$")[0]).as_posix()
            if class_name in class_names:
                jar.write(file, file.relative_to(classes).as_posix())
        resources = example / "src/main/resources"
        for file in sorted(resources.rglob("*")):
            if file.is_file() and file.name != "fabric.mod.json":
                jar.write(file, file.relative_to(resources).as_posix())
        jar.writestr("fabric.mod.json", json.dumps(manifest, indent=4) + "\n")
    print(f"Built {target} ({len(sources)} sources). Development named mappings only.")


if __name__ == "__main__":
    main()
