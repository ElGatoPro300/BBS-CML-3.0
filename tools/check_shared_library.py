"""Exercise the storage services without a Minecraft runtime."""
import os
from pathlib import Path
import subprocess


def main():
    root = Path(__file__).resolve().parents[1]
    cache = Path(os.environ.get("GRADLE_USER_HOME", str(Path.home() / ".gradle")))
    gson = next(path for path in (cache / "caches/modules-2/files-2.1/com.google.code.gson/gson").rglob("gson-*.jar")
                if not path.name.endswith(("-sources.jar", "-javadoc.jar")))
    output = root / "build/shared-library-check"
    output.mkdir(parents=True, exist_ok=True)
    source = root / "src/main/java/mchorse/bbs_mod/storage"
    files = [str(source / (name + ".java")) for name in
             ("AtomicFiles", "LibraryDocuments", "LibraryPaths", "PreferenceStore")]
    files.append(str(root / "tools/checks/SharedLibraryCheck.java"))
    subprocess.run(["javac", "-encoding", "UTF-8", "-cp", str(gson), "-d", str(output), *files], check=True)
    subprocess.run(["java", "-cp", str(output) + os.pathsep + str(gson), "SharedLibraryCheck"], check=True)


if __name__ == "__main__":
    main()
