//! What the checks need of the chosen Minecraft version: its Java, and the libraries it compiles with.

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
static CHOSEN: OnceLock<Option<String>> = OnceLock::new();
static JAVA_HOME: OnceLock<Option<PathBuf>> = OnceLock::new();

fn executable(tool: &str) -> String {
    if cfg!(windows) {
        format!("{tool}.exe")
    } else {
        tool.to_string()
    }
}

/// A Minecraft version of gradle/minecraft-targets.json.
pub struct Target {
    pub version: String,
    pub java: u32,
    /// The versions of the game that the mod accepts, as fabric.mod.json says them
    pub minecraft: serde_json::Value,
}

/// Chooses the version of this run, as -Pmc does in Gradle. Without it, it is the one of gradle.properties.
pub fn choose_minecraft(version: Option<String>) {
    let _ = CHOSEN.set(version);
}

/// The version that --mc says, or nothing when the run does not say one.
pub fn chosen() -> Option<String> {
    CHOSEN.get().cloned().flatten()
}

pub fn target(root: &Path) -> Result<Target> {
    let version = match chosen() {
        Some(version) => version,
        None => fs::read_to_string(root.join("gradle.properties"))?
            .lines()
            .find_map(|line| line.strip_prefix("minecraft_version="))
            .map(|version| version.trim().to_string())
            .context("gradle.properties does not say its minecraft_version")?,
    };
    let text = fs::read_to_string(root.join("gradle/minecraft-targets.json"))?;
    let targets: serde_json::Value = serde_json::from_str(&text)?;
    let spec = targets
        .get(&version)
        .with_context(|| format!("Minecraft {version} is not in gradle/minecraft-targets.json"))?;
    let java = spec["java"]
        .as_u64()
        .with_context(|| format!("Minecraft {version} does not say its Java version"))?;

    Ok(Target {
        java: java as u32,
        minecraft: spec["minecraft"].clone(),
        version,
    })
}

/// Where Gradle builds the chosen version.
pub fn build_dir(root: &Path) -> Result<PathBuf> {
    Ok(root.join("build/targets").join(target(root)?.version))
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
    let release = target(root).ok()?.java;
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

/// A program of a JDK that is new enough for the version, or the one of the system when none is found.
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

/// The JARs of the client of the chosen version. Loom's own lists are left from the last version that wrote them.
pub fn libraries(root: &Path) -> Result<Vec<PathBuf>> {
    libraries_of(root, &target(root)?.version)
}

pub fn libraries_of(root: &Path, version: &str) -> Result<Vec<PathBuf>> {
    let _asking = ASKING.lock().unwrap_or_else(|e| e.into_inner());

    let mut key = DefaultHasher::new();
    for name in [
        "build.gradle",
        "gradle.properties",
        "settings.gradle",
        "gradle/minecraft-targets.gradle",
        "gradle/minecraft-targets.json",
    ] {
        key.write(&fs::read(root.join(name))?);
    }
    let cache = root.join("build/workspace-classpath");
    let file = cache.join(format!("{version}-{:016x}.txt", key.finish()));
    if let Some(entries) = read_libraries(&file) {
        return Ok(entries);
    }

    eprintln!("Asking Gradle for the libraries of Minecraft {version} (only once)...");
    fs::create_dir_all(&cache)?;
    let partial = file.with_extension("tmp");
    let gradlew = root.join(if cfg!(windows) { "gradlew.bat" } else { "gradlew" });
    let mut command = Command::new(gradlew);
    command
        .arg("-q")
        .arg("-I")
        .arg(root.join("tools/gradle/print-classpath.gradle"))
        .arg("bbsPrintClasspath")
        .arg(format!("-Pmc={version}"))
        .current_dir(root)
        .env("BBS_CLASSPATH_FILE", &partial)
        .stdin(Stdio::null())
        .stdout(Stdio::null());
    if let Some(home) = JAVA_HOME.get_or_init(|| find_java_home(root)) {
        command.env("JAVA_HOME", home);
    }
    if !command.status()?.success() {
        bail!("Gradle could not tell the libraries of Minecraft {version}.");
    }
    fs::rename(&partial, &file)?;

    read_libraries(&file)
        .context("Gradle gave libraries that are not there. Run ./gradlew build first.")
}

/// The compiled mod and its libraries, as one classpath.
pub fn workspace_classpath(root: &Path) -> Result<String> {
    let build = build_dir(root)?;
    if !build.join("classes/java/main").is_dir() {
        bail!("Run ./gradlew compileClientJava first, or provide --classpath from your development environment.");
    }
    let mut entries = Vec::new();
    for kind in ["classes/java", "resources"] {
        for part in ["main", "client"] {
            entries.push(build.join(kind).join(part));
        }
    }
    entries.extend(libraries(root)?);

    Ok(entries
        .iter()
        .map(|e| normalize_slashes(e))
        .collect::<Vec<_>>()
        .join(PATH_SEP))
}
