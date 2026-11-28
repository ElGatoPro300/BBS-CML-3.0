"""
Launches an already installed NeoForge profile of the Modrinth App (offline, no login) from the command line.

Used by the runClientNeoForge Gradle task, which first copies the freshly built jar into the profile.
Reads the version json that the Modrinth App wrote, so the libraries, the JVM flags and the game arguments are the ones it would use.

Usage: python tools/neoforge_launch.py [--profile "NeoForge 1.21.1"] [--version 1.21.1-21.1.248] [--java PATH]
"""

import argparse
import json
import os
import subprocess
import sys
import uuid
from pathlib import Path

APPDATA = Path(os.environ.get("APPDATA", ""))
MODRINTH = APPDATA / "ModrinthApp"
SEPARATOR = ";"


def allowed(rules):
    if not rules:
        return True

    result = False

    for rule in rules:
        if "features" in rule:
            continue

        os_rule = rule.get("os")
        matches = os_rule is None or (os_rule.get("name") in (None, "windows") and os_rule.get("arch") in (None, "x64", "amd64"))

        if matches:
            result = rule["action"] == "allow"

    return result


def expand(values, variables):
    out = []

    for value in values:
        if isinstance(value, dict):
            if not allowed(value.get("rules")):
                continue

            value = value["value"]

        for item in [value] if isinstance(value, str) else value:
            for key, replacement in variables.items():
                item = item.replace("${" + key + "}", replacement)

            out.append(item)

    return out


def find_java():
    runtimes = MODRINTH / "meta" / "java_versions"

    for folder in sorted(runtimes.glob("zulu21*")):
        exe = folder / "bin" / "java.exe"

        if exe.exists():
            return str(exe)

    return "java"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--profile", default="NeoForge 1.21.1")
    parser.add_argument("--version", default=None, help="Defaults to the newest installed 1.21.1 NeoForge version")
    parser.add_argument("--java", default=None)
    args = parser.parse_args()

    meta = MODRINTH / "meta"

    if args.version is None:
        found = [d.name for d in (meta / "versions").glob("1.21.1-21.1.*") if (d / (d.name + ".json")).exists()]

        if not found:
            print("No NeoForge 1.21.1 version installed: set the loader of the profile in the Modrinth App", file=sys.stderr)
            return 1

        args.version = max(found, key=lambda v: [int(n) for n in v.split("-")[1].split(".")])

    profile = MODRINTH / "profiles" / args.profile
    version_dir = meta / "versions" / args.version
    data = json.loads((version_dir / (args.version + ".json")).read_text(encoding="utf-8"))
    libraries = meta / "libraries"
    classpath = []

    for lib in data["libraries"]:
        artifact = lib.get("downloads", {}).get("artifact")

        if not artifact or lib.get("include_in_classpath") is False or not allowed(lib.get("rules")):
            continue

        path = libraries / artifact["path"]

        if path.exists():
            classpath.append(str(path))
        else:
            print("Missing library, open the profile once in the Modrinth App: " + str(path), file=sys.stderr)
            return 1

    classpath.append(str(version_dir / (args.version + ".jar")))

    natives = meta / "natives" / args.version
    natives.mkdir(parents=True, exist_ok=True)

    variables = {
        "natives_directory": str(natives),
        "launcher_name": "bbs-dev",
        "launcher_version": "1",
        "classpath": SEPARATOR.join(classpath),
        "classpath_separator": SEPARATOR,
        "library_directory": str(libraries),
        "version_name": args.version,
        "auth_player_name": "BBSDev",
        "game_directory": str(profile),
        "assets_root": str(meta / "assets"),
        "assets_index_name": data["assetIndex"]["id"],
        "auth_uuid": str(uuid.uuid3(uuid.NAMESPACE_DNS, "BBSDev")).replace("-", ""),
        "auth_access_token": "0",
        "clientid": "0",
        "auth_xuid": "0",
        "user_type": "legacy",
        "version_type": data.get("type", "release"),
    }

    jvm = expand(data["arguments"]["jvm"], variables)
    game = expand(data["arguments"]["game"], variables)
    extra = os.environ.get("BBS_NEOFORGE_JVM_ARGS", "").split()
    command = [args.java or find_java(), "-Xmx4G"] + extra + jvm + [data["mainClass"]] + game

    print("Launching " + args.profile + " (" + args.version + ")")

    return subprocess.call(command, cwd=str(profile))


if __name__ == "__main__":
    sys.exit(main())
