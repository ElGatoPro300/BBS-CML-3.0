use std::collections::HashMap;
use std::env;
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

use anyhow::{Context, Result};
use serde_json::Value;
use uuid::Uuid;

const SEPARATOR: &str = ";";

fn allowed(rules: Option<&Value>) -> bool {
    let Some(arr) = rules.and_then(|v| v.as_array()) else {
        return true;
    };
    if arr.is_empty() {
        return true;
    }

    let mut result = false;
    for rule in arr {
        if rule.get("features").is_some() {
            continue;
        }
        let matches = match rule.get("os") {
            None => true,
            Some(os_rule) => {
                let name_ok = matches!(
                    os_rule.get("name").and_then(|v| v.as_str()),
                    None | Some("windows")
                );
                let arch_ok = matches!(
                    os_rule.get("arch").and_then(|v| v.as_str()),
                    None | Some("x64") | Some("amd64")
                );
                name_ok && arch_ok
            }
        };
        if matches {
            result = rule.get("action").and_then(|v| v.as_str()) == Some("allow");
        }
    }
    result
}

fn expand(values: &[Value], variables: &HashMap<&str, String>) -> Vec<String> {
    let mut out = Vec::new();
    for value in values {
        let inner = if let Some(obj) = value.as_object() {
            if !allowed(obj.get("rules")) {
                continue;
            }
            match obj.get("value") {
                Some(v) => v,
                None => continue,
            }
        } else {
            value
        };

        let items: Vec<&str> = if let Some(s) = inner.as_str() {
            vec![s]
        } else if let Some(arr) = inner.as_array() {
            arr.iter().filter_map(|v| v.as_str()).collect()
        } else {
            Vec::new()
        };

        for raw in items {
            let mut item = raw.to_string();
            for (k, replacement) in variables {
                let needle = format!("${{{k}}}");
                if item.contains(&needle) {
                    item = item.replace(&needle, replacement);
                }
            }
            out.push(item);
        }
    }
    out
}

fn find_java(modrinth: &Path) -> String {
    let runtimes = modrinth.join("meta/java_versions");
    if let Ok(entries) = fs::read_dir(&runtimes) {
        let mut folders: Vec<PathBuf> = entries
            .filter_map(|e| e.ok())
            .map(|e| e.path())
            .filter(|p| {
                p.file_name()
                    .and_then(|n| n.to_str())
                    .map(|n| n.starts_with("zulu21"))
                    .unwrap_or(false)
            })
            .collect();
        folders.sort();
        for folder in folders {
            let exe = folder.join("bin/java.exe");
            if exe.exists() {
                return exe.to_string_lossy().to_string();
            }
        }
    }
    "java".to_string()
}

pub fn run(profile_name: &str, version_arg: Option<&str>, java_arg: Option<&str>) -> Result<u8> {
    let appdata = PathBuf::from(env::var("APPDATA").unwrap_or_default());
    let modrinth = appdata.join("ModrinthApp");
    let meta = modrinth.join("meta");

    let version = match version_arg {
        Some(v) => v.to_string(),
        None => {
            let versions_dir = meta.join("versions");
            let mut found: Vec<String> = fs::read_dir(&versions_dir)
                .with_context(|| format!("Failed to read {}", versions_dir.display()))?
                .filter_map(|e| e.ok())
                .map(|e| e.path())
                .filter_map(|p| {
                    let name = p.file_name()?.to_str()?.to_string();
                    if name.starts_with("1.21.1-21.1.")
                        && p.join(format!("{name}.json")).exists()
                    {
                        Some(name)
                    } else {
                        None
                    }
                })
                .collect();

            if found.is_empty() {
                eprintln!(
                    "No NeoForge 1.21.1 version installed: set the loader of the profile in the Modrinth App"
                );
                return Ok(1);
            }
            found.sort_by_key(|v| {
                v.split('-')
                    .nth(1)
                    .unwrap_or("")
                    .split('.')
                    .map(|n| n.parse::<u32>().unwrap_or(0))
                    .collect::<Vec<_>>()
            });
            found.pop().unwrap()
        }
    };

    let profile = modrinth.join("profiles").join(profile_name);
    let version_dir = meta.join("versions").join(&version);
    let data: Value = serde_json::from_str(&fs::read_to_string(
        version_dir.join(format!("{version}.json")),
    )?)?;
    let libraries = meta.join("libraries");
    let mut classpath = Vec::new();

    if let Some(libs) = data["libraries"].as_array() {
        for lib in libs {
            let artifact = lib.get("downloads").and_then(|d| d.get("artifact"));
            if artifact.is_none()
                || lib.get("include_in_classpath").and_then(|v| v.as_bool()) == Some(false)
                || !allowed(lib.get("rules"))
            {
                continue;
            }
            let rel_path = artifact.unwrap()["path"].as_str().unwrap_or("");
            let path = libraries.join(rel_path);
            if path.exists() {
                classpath.push(path.to_string_lossy().to_string());
            } else {
                eprintln!(
                    "Missing library, open the profile once in the Modrinth App: {}",
                    path.display()
                );
                return Ok(1);
            }
        }
    }

    classpath.push(
        version_dir
            .join(format!("{version}.jar"))
            .to_string_lossy()
            .to_string(),
    );

    let natives = meta.join("natives").join(&version);
    fs::create_dir_all(&natives)?;

    let auth_uuid = Uuid::new_v3(&Uuid::NAMESPACE_DNS, b"BBSDev")
        .simple()
        .to_string();

    let mut variables: HashMap<&str, String> = HashMap::new();
    variables.insert("natives_directory", natives.to_string_lossy().to_string());
    variables.insert("launcher_name", "bbs-dev".to_string());
    variables.insert("launcher_version", "1".to_string());
    variables.insert("classpath", classpath.join(SEPARATOR));
    variables.insert("classpath_separator", SEPARATOR.to_string());
    variables.insert("library_directory", libraries.to_string_lossy().to_string());
    variables.insert("version_name", version.clone());
    variables.insert("auth_player_name", "BBSDev".to_string());
    variables.insert("game_directory", profile.to_string_lossy().to_string());
    variables.insert(
        "assets_root",
        meta.join("assets").to_string_lossy().to_string(),
    );
    variables.insert(
        "assets_index_name",
        data["assetIndex"]["id"].as_str().unwrap_or("").to_string(),
    );
    variables.insert("auth_uuid", auth_uuid);
    variables.insert("auth_access_token", "0".to_string());
    variables.insert("clientid", "0".to_string());
    variables.insert("auth_xuid", "0".to_string());
    variables.insert("user_type", "legacy".to_string());
    variables.insert(
        "version_type",
        data.get("type")
            .and_then(|v| v.as_str())
            .unwrap_or("release")
            .to_string(),
    );

    let jvm = expand(
        data["arguments"]["jvm"]
            .as_array()
            .map(|v| v.as_slice())
            .unwrap_or(&[]),
        &variables,
    );
    let game = expand(
        data["arguments"]["game"]
            .as_array()
            .map(|v| v.as_slice())
            .unwrap_or(&[]),
        &variables,
    );

    let extra: Vec<String> = env::var("BBS_NEOFORGE_JVM_ARGS")
        .unwrap_or_default()
        .split_whitespace()
        .map(|s| s.to_string())
        .collect();

    let java_bin = java_arg
        .map(|s| s.to_string())
        .unwrap_or_else(|| find_java(&modrinth));
    let main_class = data["mainClass"].as_str().unwrap_or("");

    println!("Launching {profile_name} ({version})");

    let status = Command::new(java_bin)
        .arg("-Xmx4G")
        .args(&extra)
        .args(&jvm)
        .arg(main_class)
        .args(&game)
        .current_dir(&profile)
        .status()?;

    Ok(status.code().unwrap_or(1) as u8)
}
