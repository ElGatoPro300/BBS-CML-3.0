use std::collections::HashSet;
use std::env;
use std::fs;
use std::path::{Path, PathBuf};

use anyhow::{bail, Context, Result};
use regex::Regex;
use walkdir::WalkDir;

pub const PATH_SEP: &str = if cfg!(windows) { ";" } else { ":" };

pub fn find_java_bin(tool: &str) -> PathBuf {
    let exe_name = if cfg!(windows) {
        format!("{tool}.exe")
    } else {
        tool.to_string()
    };

    if let Ok(java_home) = env::var("JAVA_HOME") {
        let candidate = PathBuf::from(java_home).join("bin").join(&exe_name);
        if candidate.exists() {
            return candidate;
        }
    }

    if let Ok(path_var) = env::var("PATH") {
        for dir in env::split_paths(&path_var) {
            let candidate = dir.join(&exe_name);
            if candidate.exists() {
                return candidate;
            }
        }
    }

    PathBuf::from(exe_name)
}

pub fn normalize_slashes(p: &Path) -> String {
    let s = p.to_string_lossy();
    let stripped = s.strip_prefix(r"\\?\").unwrap_or(&s);
    stripped.replace('\\', "/")
}

pub fn normalize_native(p: &Path) -> String {
    let s = p.to_string_lossy();
    s.strip_prefix(r"\\?\").unwrap_or(&s).to_string()
}

pub fn remap_classpath_entries(root: &Path) -> Result<Vec<PathBuf>> {
    let file = root.join(".gradle/loom-cache/remapClasspath.txt");
    let raw = fs::read_to_string(&file)
        .with_context(|| format!("Failed to read {}", file.display()))?;
    let sep = if cfg!(windows) { ';' } else { ':' };
    Ok(raw
        .trim()
        .split(sep)
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
        .collect())
}

pub fn workspace_classpath(root: &Path) -> Result<String> {
    let launch = root.join(".gradle/loom-cache/launch.cfg");
    if !launch.exists() {
        bail!("Run ./gradlew build first, or provide --classpath from your development environment.");
    }
    let text = fs::read_to_string(&launch)?;
    let jar_re = Regex::new(r"fabric\.gameJarPath(?:\.[^=]+)?=([^\r\n]+)")?;
    let group_re = Regex::new(r"fabric\.classPathGroups=([^\r\n]+)")?;
    let mapping_re = Regex::new(r"fabric-[a-z0-9-]+-([a-f0-9]{8})-(?:common|client)")?;

    let mut entries: Vec<PathBuf> = vec![
        root.join("build/classes/java/main"),
        root.join("build/classes/java/client"),
    ];

    let sep = if cfg!(windows) { ';' } else { ':' };
    for cap in group_re.captures_iter(&text) {
        for item in cap[1].trim().split(sep) {
            if item.ends_with(".jar") {
                entries.push(PathBuf::from(item));
            }
        }
    }

    let mapping_ids: HashSet<String> = mapping_re
        .captures_iter(&text)
        .map(|c| c[1].to_string())
        .collect();

    let remapped_dir = root.join(".gradle/loom-cache/remapped_mods");
    if remapped_dir.exists() {
        let mut found: Vec<PathBuf> = WalkDir::new(&remapped_dir)
            .into_iter()
            .filter_map(|e| e.ok())
            .map(|e| e.into_path())
            .filter(|p| {
                let name = p.file_name().and_then(|n| n.to_str()).unwrap_or("");
                let posix = normalize_slashes(p);
                name.ends_with(".jar")
                    && !name.ends_with("-sources.jar")
                    && !name.ends_with("-javadoc.jar")
                    && mapping_ids.iter().any(|id| posix.contains(id))
            })
            .collect();
        found.sort();
        entries.extend(found);
    }

    for cap in jar_re.captures_iter(&text) {
        entries.push(PathBuf::from(cap[1].trim()));
    }

    let gradle_cache = env::var("GRADLE_USER_HOME")
        .map(PathBuf::from)
        .unwrap_or_else(|_| {
            let home = env::var("USERPROFILE")
                .or_else(|_| env::var("HOME"))
                .unwrap_or_default();
            PathBuf::from(home).join(".gradle")
        });

    let modules_dir = gradle_cache.join("caches/modules-2/files-2.1");
    if modules_dir.exists() {
        let mut found: Vec<PathBuf> = WalkDir::new(&modules_dir)
            .into_iter()
            .filter_map(|e| e.ok())
            .map(|e| e.into_path())
            .filter(|p| {
                let name = p.file_name().and_then(|n| n.to_str()).unwrap_or("");
                if !name.ends_with(".jar")
                    || name.ends_with("-sources.jar")
                    || name.ends_with("-javadoc.jar")
                {
                    return false;
                }
                if !mapping_ids.is_empty()
                    && p.components()
                        .any(|c| c.as_os_str() == "net.fabricmc.fabric-api")
                {
                    return false;
                }
                true
            })
            .collect();
        found.sort();
        entries.extend(found);
    }

    let mut seen = HashSet::new();
    let mut resolved = Vec::new();
    for entry in entries {
        if entry.exists() {
            let canon = entry.canonicalize().unwrap_or(entry);
            let s = normalize_native(&canon);
            if seen.insert(s.clone()) {
                resolved.push(s);
            }
        }
    }

    Ok(resolved.join(PATH_SEP))
}
