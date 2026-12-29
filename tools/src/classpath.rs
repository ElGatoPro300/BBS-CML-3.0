//! What the checks need of the branch that is checked out: its Java, and the libraries it compiles with.

use std::collections::hash_map::DefaultHasher;
use std::env;
use std::fs;
use std::hash::Hasher;
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::{Mutex, OnceLock};

use anyhow::{bail, Context, Result};
use regex::Regex;

pub const PATH_SEP: &str = if cfg!(windows) { ";" } else { ":" };

/// The checks run side by side: one of them asks Gradle and the rest wait for its answer.
static ASKING: Mutex<()> = Mutex::new(());
static JAVA_HOME: OnceLock<Option<PathBuf>> = OnceLock::new();

fn executable(tool: &str) -> String {
    if cfg!(windows) {
        format!("{tool}.exe")
    } else {
        tool.to_string()
    }
}

/// The Java the mod asks for, which is not the same one in every branch.
pub fn java_release(root: &Path) -> Result<u32> {
    let text = fs::read_to_string(root.join("src/main/resources/fabric.mod.json"))?;
    let manifest: serde_json::Value = serde_json::from_str(&text)?;
    manifest["depends"]["java"]
        .as_str()
        .map(|v| v.chars().filter(|c| c.is_ascii_digit()).collect::<String>())
        .and_then(|v| v.parse().ok())
        .context("fabric.mod.json does not say its Java version")
}

/// The version of a JDK, or nothing when the folder is not one.
fn jdk_version(home: &Path) -> Option<u32> {
    if !home.join("bin").join(executable("javac")).exists() {
        return None;
    }
    let text = fs::read_to_string(home.join("release")).ok()?;
    let version = Regex::new(r#"JAVA_VERSION="(\d+)"#).ok()?;
    version.captures(&text)?[1].parse().ok()
}

/// JAVA_HOME when it is new enough, or else the oldest installed JDK that is.
fn find_java_home(root: &Path) -> Option<PathBuf> {
    let release = java_release(root).ok()?;
    let current = env::var_os("JAVA_HOME").map(PathBuf::from);
    if let Some(home) = &current {
        if jdk_version(home).is_some_and(|v| v >= release) {
            return current;
        }
    }

    let mut homes: Vec<PathBuf> = current.into_iter().collect();
    if let Some(path) = env::var_os("PATH") {
        homes.extend(
            env::split_paths(&path)
                .filter(|dir| dir.join(executable("java")).exists())
                .filter_map(|dir| dir.parent().map(Path::to_path_buf)),
        );
    }
    let mut folders: Vec<PathBuf> = homes
        .iter()
        .filter_map(|home| home.parent().map(Path::to_path_buf))
        .collect();
    folders.push(gradle_home().join("jdks"));
    folders.push(PathBuf::from("/usr/lib/jvm"));
    for folder in folders {
        if let Ok(entries) = fs::read_dir(folder) {
            homes.extend(entries.filter_map(|e| e.ok()).map(|e| e.path()));
        }
    }

    homes
        .into_iter()
        .filter_map(|home| jdk_version(&home).map(|version| (version, home)))
        .filter(|(version, _)| *version >= release)
        .min()
        .map(|(_, home)| home)
}

fn gradle_home() -> PathBuf {
    env::var("GRADLE_USER_HOME").map(PathBuf::from).unwrap_or_else(|_| {
        let home = env::var("USERPROFILE")
            .or_else(|_| env::var("HOME"))
            .unwrap_or_default();
        PathBuf::from(home).join(".gradle")
    })
}

/// A program of a JDK that is new enough for the branch, or the one of the system when none is found.
pub fn find_java_bin(root: &Path, tool: &str) -> PathBuf {
    match JAVA_HOME.get_or_init(|| find_java_home(root)) {
        Some(home) => home.join("bin").join(executable(tool)),
        None => PathBuf::from(executable(tool)),
    }
}

pub fn normalize_slashes(p: &Path) -> String {
    let s = p.to_string_lossy();
    let stripped = s.strip_prefix(r"\\?\").unwrap_or(&s);
    stripped.replace('\\', "/")
}

fn read_libraries(file: &Path) -> Option<Vec<PathBuf>> {
    let text = fs::read_to_string(file).ok()?;
    let entries: Vec<PathBuf> = env::split_paths(text.trim()).collect();
    (!entries.is_empty() && entries.iter().all(|e| e.exists())).then_some(entries)
}

/// The JARs of the client of this branch. Loom's own lists are left from the last branch that wrote them.
pub fn libraries(root: &Path) -> Result<Vec<PathBuf>> {
    let _asking = ASKING.lock().unwrap_or_else(|e| e.into_inner());

    let mut key = DefaultHasher::new();
    for name in ["build.gradle", "gradle.properties", "settings.gradle"] {
        key.write(&fs::read(root.join(name))?);
    }
    let cache = root.join("build/workspace-classpath");
    let file = cache.join(format!("{:016x}.txt", key.finish()));
    if let Some(entries) = read_libraries(&file) {
        return Ok(entries);
    }

    eprintln!("Asking Gradle for the libraries of this branch (only once)...");
    fs::create_dir_all(&cache)?;
    let partial = file.with_extension("tmp");
    let gradlew = root.join(if cfg!(windows) { "gradlew.bat" } else { "gradlew" });
    let mut command = Command::new(gradlew);
    command
        .arg("-q")
        .arg("-I")
        .arg(root.join("tools/gradle/print-classpath.gradle"))
        .arg("bbsPrintClasspath")
        .current_dir(root)
        .env("BBS_CLASSPATH_FILE", &partial)
        .stdin(Stdio::null())
        .stdout(Stdio::null());
    if let Some(home) = JAVA_HOME.get_or_init(|| find_java_home(root)) {
        command.env("JAVA_HOME", home);
    }
    if !command.status()?.success() {
        bail!("Gradle could not tell the libraries of this branch.");
    }
    fs::rename(&partial, &file)?;

    read_libraries(&file)
        .context("Gradle gave libraries that are not there. Run ./gradlew build first.")
}

/// The compiled mod and its libraries, as one classpath.
pub fn workspace_classpath(root: &Path) -> Result<String> {
    if !root.join("build/classes/java/main").is_dir() {
        bail!("Run ./gradlew compileClientJava first, or provide --classpath from your development environment.");
    }
    let mut entries = Vec::new();
    for kind in ["classes/java", "resources"] {
        for part in ["main", "client"] {
            entries.push(root.join("build").join(kind).join(part));
        }
    }
    entries.extend(libraries(root)?);

    Ok(entries
        .iter()
        .map(|e| normalize_slashes(e))
        .collect::<Vec<_>>()
        .join(PATH_SEP))
}
