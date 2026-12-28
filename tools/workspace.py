"""What the check scripts need of the branch that is checked out: its Java, and the libraries it compiles with."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time


ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "build/workspace-classpath"
WAIT = 600


def java_release():
    """The Java the mod asks for, which is not the same one in every branch."""
    manifest = json.loads((ROOT / "src/main/resources/fabric.mod.json").read_text(encoding="utf-8"))
    return int(re.search(r"\d+", manifest["depends"]["java"]).group())


def _version(home):
    try:
        text = (home / "release").read_text(encoding="utf-8")
    except OSError:
        return 0
    match = re.search(r'JAVA_VERSION="(\d+)', text)
    return int(match.group(1)) if match and (home / "bin" / _executable("javac")).exists() else 0


def _executable(name):
    return name + ".exe" if os.name == "nt" else name


def java_home():
    """JAVA_HOME when it is new enough, or else the oldest installed JDK that is."""
    release = java_release()
    current = os.environ.get("JAVA_HOME")
    if current and _version(Path(current)) >= release:
        return Path(current)
    found = shutil.which("java")
    homes = [Path(current)] if current else []
    homes += [Path(found).resolve().parents[1]] if found else []
    folders = {home.parent for home in homes}
    folders |= {Path.home() / ".gradle/jdks", Path("/usr/lib/jvm")}
    homes += [home for folder in folders if folder.is_dir() for home in sorted(folder.iterdir())]
    versions = [(version, str(home)) for home in homes if (version := _version(home)) >= release]
    if not versions:
        raise SystemExit(f"This branch needs a JDK {release} or newer. Install it, or point JAVA_HOME at it.")
    return Path(min(versions)[1])


def java(name="java"):
    """The path of a program of the JDK."""
    return str(java_home() / "bin" / _executable(name))


def _ask_gradle(target):
    env = dict(os.environ, JAVA_HOME=str(java_home()), BBS_CLASSPATH_FILE=str(target))
    gradle = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    print("Asking Gradle for the libraries of this branch (only once)...", file=sys.stderr, flush=True)
    subprocess.run([gradle, "-q", "-I", str(ROOT / "tools/gradle/print-classpath.gradle"), "bbsPrintClasspath"],
                   cwd=ROOT, env=env, check=True, stdout=sys.stderr)


def _read(file):
    if not file.exists():
        return None
    entries = file.read_text(encoding="utf-8").split(os.pathsep)
    return entries if all(Path(entry).exists() for entry in entries) else None


def libraries():
    """The JARs of the client of this branch. Loom's own lists are left from the last branch that wrote them."""
    key = hashlib.sha256()
    for name in ("build.gradle", "gradle.properties", "settings.gradle"):
        key.update((ROOT / name).read_bytes())
    file = CACHE / (key.hexdigest()[:16] + ".txt")
    entries = _read(file)
    if entries:
        return entries
    CACHE.mkdir(parents=True, exist_ok=True)
    lock = file.with_suffix(".lock")
    start = time.monotonic()
    # Checks run side by side: one of them asks and the rest wait for its answer
    while True:
        try:
            lock.mkdir()
            break
        except FileExistsError:
            if time.monotonic() - start > WAIT:
                raise SystemExit(f"Another check is still asking Gradle for the libraries. If none is running, delete {lock}")
            time.sleep(0.5)
    try:
        entries = _read(file)
        if not entries:
            partial = file.with_suffix(".tmp")
            _ask_gradle(partial)
            partial.replace(file)
            entries = _read(file)
    finally:
        lock.rmdir()
    if not entries:
        raise SystemExit("Gradle gave libraries that are not there. Run ./gradlew build first.")
    return entries


def classpath():
    """The compiled mod and its libraries, as one classpath."""
    own = [ROOT / "build" / kind / part for kind in ("classes/java", "resources") for part in ("main", "client")]
    if not own[0].is_dir():
        raise SystemExit("Run ./gradlew compileClientJava first.")
    return os.pathsep.join([str(path) for path in own] + libraries())
