use std::collections::HashSet;
use std::fs;
use std::io::Write;
use std::path::{Path, PathBuf};
use std::process::Command;

use anyhow::Result;
use regex::Regex;
use serde::Serialize;
use serde_json::ser::{PrettyFormatter, Serializer};
use serde_json::Value;
use walkdir::WalkDir;
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipWriter};

use crate::classpath::{find_java_bin, java_release, normalize_slashes, workspace_classpath};

fn collect_java_sources(dir: &Path) -> Vec<PathBuf> {
    if !dir.exists() {
        return Vec::new();
    }
    let mut out: Vec<PathBuf> = WalkDir::new(dir)
        .into_iter()
        .filter_map(|e| e.ok())
        .filter(|e| e.file_type().is_file())
        .map(|e| e.into_path())
        .filter(|p| p.extension().and_then(|s| s.to_str()) == Some("java"))
        .collect();
    out.sort();
    out
}

pub fn run(
    root: &Path,
    classpath_override: Option<&str>,
    verify: bool,
    output_override: Option<&Path>,
) -> Result<u8> {
    let example = root.join("tools/templates/addon");
    let output = root.join("build/addon-example");
    let classes = output.join("classes");
    fs::create_dir_all(&classes)?;

    let mut sources = collect_java_sources(&example.join("src/main/java"));
    sources.extend(collect_java_sources(&example.join("src/client/java")));
    if verify {
        sources.extend(collect_java_sources(&example.join("src/test/java")));
    }

    let classpath = match classpath_override {
        Some(cp) => cp.to_string(),
        None => workspace_classpath(root)?,
    };

    let mut lines = vec![
        "--release".to_string(),
        java_release(root)?.to_string(),
        "-encoding".to_string(),
        "UTF-8".to_string(),
        "-cp".to_string(),
        classpath,
        "-d".to_string(),
        classes.to_string_lossy().to_string(),
    ];
    for s in &sources {
        lines.push(s.to_string_lossy().to_string());
    }

    let compile_args = output.join("compile.args");
    let formatted: Vec<String> = lines
        .iter()
        .map(|item| format!("\"{}\"", item.replace('\\', "/")))
        .collect();
    fs::write(&compile_args, formatted.join("\n"))?;

    let javac = find_java_bin(root, "javac");
    let status = Command::new(&javac)
        .arg(format!("@{}", compile_args.display()))
        .current_dir(root)
        .status()?;
    if !status.success() {
        return Ok(1);
    }

    let mut manifest: Value = serde_json::from_str(&fs::read_to_string(
        example.join("src/main/resources/fabric.mod.json"),
    )?)?;
    if verify {
        if let Some(arr) = manifest["entrypoints"]["bbs-addon"].as_array_mut() {
            arr.push(Value::String("example.bbs.VerificationAddon".to_string()));
        }
        if let Some(arr) = manifest["entrypoints"]["bbs-client-addon"].as_array_mut() {
            arr.push(Value::String(
                "example.bbs.ClientVerificationAddon".to_string(),
            ));
        }
    }

    let target = match output_override {
        Some(p) => p.canonicalize().unwrap_or_else(|_| p.to_path_buf()),
        None => output.join(if verify {
            "bbs-example-verify-dev.jar"
        } else {
            "bbs-example-dev.jar"
        }),
    };
    if let Some(parent) = target.parent() {
        fs::create_dir_all(parent)?;
    }

    let pkg_re = Regex::new(r"(?m)^package ([\w.]+);")?;
    let mut class_names = HashSet::new();
    for source in &sources {
        let text = fs::read_to_string(source)?;
        let prefix = pkg_re
            .captures(&text)
            .map(|c| format!("{}/", c[1].replace('.', "/")))
            .unwrap_or_default();
        let stem = source.file_stem().and_then(|s| s.to_str()).unwrap_or("");
        class_names.insert(format!("{prefix}{stem}"));
    }

    let jar_file = fs::File::create(&target)?;
    let mut zip = ZipWriter::new(jar_file);
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    let mut class_files: Vec<PathBuf> = WalkDir::new(&classes)
        .into_iter()
        .filter_map(|e| e.ok())
        .filter(|e| e.file_type().is_file())
        .map(|e| e.into_path())
        .filter(|p| p.extension().and_then(|s| s.to_str()) == Some("class"))
        .collect();
    class_files.sort();

    for file in class_files {
        let rel = file.strip_prefix(&classes)?;
        let stem = rel
            .file_stem()
            .and_then(|s| s.to_str())
            .unwrap_or("")
            .split('$')
            .next()
            .unwrap_or("");
        let class_name = match rel.parent() {
            Some(p) if !p.as_os_str().is_empty() => format!("{}/{stem}", normalize_slashes(p)),
            _ => stem.to_string(),
        };
        if class_names.contains(&class_name) {
            zip.start_file(normalize_slashes(rel), options)?;
            zip.write_all(&fs::read(&file)?)?;
        }
    }

    let resources = example.join("src/main/resources");
    let mut res_files: Vec<PathBuf> = WalkDir::new(&resources)
        .into_iter()
        .filter_map(|e| e.ok())
        .filter(|e| e.file_type().is_file())
        .map(|e| e.into_path())
        .collect();
    res_files.sort();

    for file in res_files {
        if file.file_name().and_then(|n| n.to_str()) != Some("fabric.mod.json") {
            let rel = normalize_slashes(file.strip_prefix(&resources)?);
            zip.start_file(rel, options)?;
            zip.write_all(&fs::read(&file)?)?;
        }
    }

    let mut buf = Vec::new();
    let mut ser = Serializer::with_formatter(&mut buf, PrettyFormatter::with_indent(b"    "));
    manifest.serialize(&mut ser)?;
    buf.push(b'\n');
    zip.start_file("fabric.mod.json", options)?;
    zip.write_all(&buf)?;
    zip.finish()?;

    println!(
        "Built {} ({} sources). Development named mappings only.",
        target.display(),
        sources.len()
    );
    Ok(0)
}
