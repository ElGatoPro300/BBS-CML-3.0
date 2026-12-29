use std::collections::{HashMap, HashSet};
use std::fs;
use std::path::{Path, PathBuf};

use anyhow::Result;
use regex::Regex;
use walkdir::WalkDir;

const MAX_ACTIVE_UNIFORMS: usize = 30;
const SHADER_EXTS: &[&str] = &["fsh", "vsh", "gsh", "csh", "glsl"];

const VANILLA_SHADER_INCLUDES: &[&str] = &[
    "fog.glsl",
    "light.glsl",
    "matrix.glsl",
    "projection.glsl",
    "dynamictransforms.glsl",
    "globals.glsl",
];

pub fn run(root: &Path, strict: bool) -> Result<u8> {
    let src_dir = root.join("src");
    let mut shaders: Vec<PathBuf> = WalkDir::new(&src_dir)
        .into_iter()
        .filter_map(|e| e.ok())
        .filter(|e| e.file_type().is_file())
        .map(|e| e.into_path())
        .filter(|p| {
            p.extension()
                .and_then(|s| s.to_str())
                .map(|ext| SHADER_EXTS.contains(&ext))
                .unwrap_or(false)
        })
        .collect();
    shaders.sort();

    if shaders.is_empty() {
        println!("No GLSL shader files found under src/.");
        return Ok(0);
    }

    let mut known_filenames: HashSet<String> = HashSet::new();
    for s in &shaders {
        if let Some(name) = s.file_name().and_then(|n| n.to_str()) {
            known_filenames.insert(name.to_string());
        }
    }

    let import_re = Regex::new(r#"(?m)^\s*#(?:moj_import|include)\s+[<"]([^>"]+)[>"]"#)?;
    let uniform_re = Regex::new(
        r"(?m)^\s*uniform\s+(?:highp|mediump|lowp\s+)?[a-zA-Z0-9_]+\s+([a-zA-Z_][a-zA-Z0-9_]*)",
    )?;
    let comment_re = Regex::new(r"(?s)/\*.*?\*/|//[^\r\n]*")?;

    let mut errors = 0usize;
    let mut warnings = 0usize;
    let mut by_ext: HashMap<String, usize> = HashMap::new();

    for path in &shaders {
        let ext = path
            .extension()
            .and_then(|s| s.to_str())
            .unwrap_or("")
            .to_string();
        *by_ext.entry(ext).or_insert(0) += 1;

        let rel = path
            .strip_prefix(root)
            .unwrap_or(path)
            .to_string_lossy()
            .replace('\\', "/");
        let raw = fs::read_to_string(path)?;
        let stripped = comment_re.replace_all(&raw, "");

        // 1. Validate #moj_import / #include references
        for cap in import_re.captures_iter(&stripped) {
            let target = &cap[1];
            if target.starts_with("minecraft:") {
                continue;
            }
            let without_ns = target.split_once(':').map(|(_, r)| r).unwrap_or(target);
            let base = without_ns.rsplit('/').next().unwrap_or(without_ns);
            if VANILLA_SHADER_INCLUDES.contains(&base) {
                continue;
            }
            let rel_candidate = path.parent().map(|p| p.join(without_ns));
            let exists_rel = rel_candidate.as_ref().map(|p| p.exists()).unwrap_or(false);
            if !exists_rel && !known_filenames.contains(base) {
                println!("[ERROR] [missing-include] {rel}: unresolved include '{target}'");
                errors += 1;
            }
        }

        // 2. Count uniforms & detect unused uniforms in entry shaders (not .glsl libraries)
        let is_library = path.extension().and_then(|s| s.to_str()) == Some("glsl");
        let uniforms: Vec<String> = uniform_re
            .captures_iter(&stripped)
            .map(|c| c[1].to_string())
            .collect();

        if !is_library {
            if uniforms.len() > MAX_ACTIVE_UNIFORMS {
                println!(
                    "[WARN ] [uniform-limit] {rel}: {} uniforms declared (target <= {MAX_ACTIVE_UNIFORMS})",
                    uniforms.len()
                );
                warnings += 1;
            }
            for u in &uniforms {
                let re = Regex::new(&format!(r"\b{}\b", regex::escape(u)))?;
                if re.find_iter(&stripped).count() <= 1 {
                    println!("[WARN ] [unused-uniform] {rel}: uniform '{u}' appears unused");
                    warnings += 1;
                }
            }
        }
    }

    println!(
        "\nChecked {} shader files: {} errors, {} warnings.",
        shaders.len(),
        errors,
        warnings
    );

    if errors > 0 || (strict && warnings > 0) {
        Ok(1)
    } else {
        Ok(0)
    }
}
