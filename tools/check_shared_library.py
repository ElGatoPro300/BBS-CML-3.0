"""Exercise the storage services without a Minecraft runtime."""
import os
from pathlib import Path
import subprocess


def main():
    root = Path(__file__).resolve().parents[1]
    # The Gson the game has: the Gradle cache can hold older ones, of other projects
    entries = (root / ".gradle/loom-cache/remapClasspath.txt").read_text().strip().split(os.pathsep)
    gson = next(entry for entry in entries if Path(entry).name.startswith("gson-"))
    output = root / "build/shared-library-check"
    output.mkdir(parents=True, exist_ok=True)
    source = root / "src/main/java/mchorse/bbs_mod/storage"
    files = [str(source / (name + ".java")) for name in
             ("AtomicFiles", "LibraryDocuments", "LibraryPaths", "PreferenceStore")]
    files.append(str(root / "tools/checks/SharedLibraryCheck.java"))
    subprocess.run(["javac", "-encoding", "UTF-8", "-cp", gson, "-d", str(output), *files], check=True)
    subprocess.run(["java", "-cp", str(output) + os.pathsep + gson, "SharedLibraryCheck"], check=True)


if __name__ == "__main__":
    main()
