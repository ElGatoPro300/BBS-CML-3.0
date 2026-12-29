use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;

use anyhow::Result;
use rayon::prelude::*;
use regex::Regex;
use serde::Serialize;
use serde_json::ser::{PrettyFormatter, Serializer};
use serde_json::Value;
use walkdir::WalkDir;

fn default_lang_dirs(root: &Path) -> [PathBuf; 2] {
    [
        root.join("src/client/resources/assets/bbs/assets/strings"),
        root.join("src/main/resources/assets/bbs/lang"),
    ]
}

fn get_target_files(root: &Path, targets: &[PathBuf]) -> Vec<PathBuf> {
    let mut resolved = BTreeSet::new();
    if !targets.is_empty() {
        for t in targets {
            let abs = if t.is_absolute() {
                t.clone()
            } else {
                root.join(t)
            };
            if abs.is_dir() {
                for entry in WalkDir::new(&abs).into_iter().filter_map(|e| e.ok()) {
                    if entry.file_type().is_file()
                        && entry.path().extension().and_then(|s| s.to_str()) == Some("json")
                    {
                        resolved.insert(entry.into_path());
                    }
                }
            } else if abs.is_file() && abs.extension().and_then(|s| s.to_str()) == Some("json") {
                resolved.insert(abs);
            }
        }
    } else {
        for d in default_lang_dirs(root) {
            if d.exists() {
                if let Ok(entries) = fs::read_dir(&d) {
                    for entry in entries.filter_map(|e| e.ok()) {
                        let p = entry.path();
                        if p.is_file() && p.extension().and_then(|s| s.to_str()) == Some("json") {
                            resolved.insert(p);
                        }
                    }
                }
            } else {
                println!("Warning: Directory not found: {}", d.display());
            }
        }
    }
    resolved.into_iter().collect()
}

fn to_pretty_4space_json<T: Serialize>(value: &T) -> Result<String> {
    let mut buf = Vec::new();
    let formatter = PrettyFormatter::with_indent(b"    ");
    let mut ser = Serializer::with_formatter(&mut buf, formatter);
    value.serialize(&mut ser)?;
    Ok(String::from_utf8(buf)?)
}

fn process_file(root: &Path, filepath: &Path, dry_run: bool, verbose: bool) -> bool {
    let raw_content = match fs::read_to_string(filepath) {
        Ok(c) => c,
        Err(e) => {
            eprintln!("[ERROR] processing {}: {e}", filepath.display());
            return false;
        }
    };

    let eol = if raw_content.contains("\r\n") {
        "\r\n"
    } else {
        "\n"
    };

    let parsed: Value = match serde_json::from_str(&raw_content) {
        Ok(v) => v,
        Err(e) => {
            eprintln!("[ERROR] processing {}: {e}", filepath.display());
            return false;
        }
    };

    let rel_path = filepath
        .strip_prefix(root)
        .unwrap_or(filepath)
        .display()
        .to_string();

    let Some(map) = parsed.as_object() else {
        if verbose {
            println!("[SKIP] Non-dictionary JSON: {rel_path}");
        }
        return false;
    };

    let sorted: BTreeMap<&String, &Value> = map.iter().collect();
    let formatted = match to_pretty_4space_json(&sorted) {
        Ok(s) => s,
        Err(e) => {
            eprintln!("[ERROR] formatting {}: {e}", filepath.display());
            return false;
        }
    };

    let final_text = if eol == "\r\n" {
        format!("{}\r\n", formatted.replace('\n', "\r\n"))
    } else {
        format!("{formatted}\n")
    };

    if final_text != raw_content {
        if !dry_run {
            if let Err(e) = fs::write(filepath, &final_text) {
                eprintln!("[ERROR] writing {}: {e}", filepath.display());
                return false;
            }
            println!("[SORTED] {rel_path}");
        } else {
            println!("[NEEDS SORTING] {rel_path}");
        }
        return true;
    } else if verbose {
        println!("[OK] {rel_path}");
    }
    false
}

fn check_parity(root: &Path, targets: &[PathBuf], verbose: bool) -> Result<bool> {
    let mut parity_ok = true;
    let mut dirs_to_check: Vec<PathBuf> = Vec::new();

    if !targets.is_empty() {
        for t in targets {
            let abs = if t.is_absolute() {
                t.clone()
            } else {
                root.join(t)
            };
            if abs.is_dir() {
                if !dirs_to_check.contains(&abs) {
                    dirs_to_check.push(abs);
                }
            } else if abs.is_file() {
                if let Some(parent) = abs.parent() {
                    let p = parent.to_path_buf();
                    if !dirs_to_check.contains(&p) {
                        dirs_to_check.push(p);
                    }
                }
            }
        }
    } else {
        for d in default_lang_dirs(root) {
            if d.exists() {
                dirs_to_check.push(d);
            }
        }
    }

    println!("\n--- Language Key Parity Check ---");
    for d in dirs_to_check {
        let rel_dir = d
            .strip_prefix(root)
            .unwrap_or(&d)
            .to_string_lossy()
            .replace('\\', "/");
        let en_path = d.join("en_us.json");
        if !en_path.exists() {
            if verbose {
                println!("[SKIP] No en_us.json in {rel_dir}");
            }
            continue;
        }

        let en_val: Value = serde_json::from_str(&fs::read_to_string(&en_path)?)?;
        let en_keys: BTreeSet<String> = en_val
            .as_object()
            .map(|m| m.keys().cloned().collect())
            .unwrap_or_default();

        println!("\nComparing with {rel_dir}/en_us.json ({} keys):", en_keys.len());

        let mut dir_files: Vec<PathBuf> = fs::read_dir(&d)?
            .filter_map(|e| e.ok())
            .map(|e| e.path())
            .filter(|p| p.is_file() && p.extension().and_then(|s| s.to_str()) == Some("json"))
            .collect();
        dir_files.sort();

        for fp in dir_files {
            let fname = fp.file_name().and_then(|n| n.to_str()).unwrap_or("");
            if fname == "en_us.json" {
                continue;
            }
            let val: Value = serde_json::from_str(&fs::read_to_string(&fp)?)?;
            let file_keys: BTreeSet<String> = val
                .as_object()
                .map(|m| m.keys().cloned().collect())
                .unwrap_or_default();

            let missing: Vec<&String> = en_keys.difference(&file_keys).collect();
            let extra: Vec<&String> = file_keys.difference(&en_keys).collect();

            if missing.is_empty() && extra.is_empty() {
                if verbose {
                    println!("  [OK] {fname}: 100% parity ({} keys)", file_keys.len());
                }
            } else {
                parity_ok = false;
                println!("  [PARITY MISMATCH] {fname}:");
                if !missing.is_empty() {
                    let preview: Vec<&str> =
                        missing.iter().take(10).map(|s| s.as_str()).collect();
                    let suffix = if missing.len() > 10 { "..." } else { "" };
                    println!("    Missing ({}): {}{suffix}", missing.len(), preview.join(", "));
                }
                if !extra.is_empty() {
                    let preview: Vec<&str> = extra.iter().take(10).map(|s| s.as_str()).collect();
                    let suffix = if extra.len() > 10 { "..." } else { "" };
                    println!("    Extra ({}): {}{suffix}", extra.len(), preview.join(", "));
                }
            }
        }
    }

    if parity_ok {
        println!("\nAll language files are in 100% parity with en_us.json!");
    } else {
        println!("\nWarning: Some language files have missing or extra keys compared to en_us.json.");
    }

    Ok(parity_ok)
}

fn placeholder_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?:%(?:\d+\$)?[+\-#0,(]*\d*(?:\.\d+)?[sdfxXeEgGaAcbBhHo%]|\{\d+\})").unwrap()
    })
}

fn normalize_placeholder(p: &str) -> String {
    // Normalize positional %1$s / %2$s to %s so legitimate word-order changes in CJK/TR/UR pass
    if let Some(rest) = p.strip_prefix('%') {
        if let Some(dollar) = rest.find('$') {
            if rest[..dollar].chars().all(|c| c.is_ascii_digit()) {
                return format!("%{}", &rest[dollar + 1..]);
            }
        }
    }
    p.to_string()
}

fn extract_placeholders(s: &str) -> Vec<String> {
    let mut out: Vec<String> = placeholder_regex()
        .find_iter(s)
        .map(|m| m.as_str())
        .filter(|p| *p != "%%")
        .map(normalize_placeholder)
        .collect();
    out.sort();
    out
}

/// A percent sign of the prose with a suffix ("100%-os"): Java rejects the flag "-" without a width
fn is_percent_suffix(placeholder: &str) -> bool {
    placeholder.starts_with("%-") && !placeholder.contains(|c: char| c.is_ascii_digit())
}

fn audit_translations(root: &Path, targets: &[PathBuf], verbose: bool) -> Result<bool> {
    let mut audit_ok = true;
    let mut dirs_to_check: Vec<PathBuf> = Vec::new();
    if !targets.is_empty() {
        for t in targets {
            let abs = if t.is_absolute() {
                t.clone()
            } else {
                root.join(t)
            };
            if abs.is_dir() {
                if !dirs_to_check.contains(&abs) {
                    dirs_to_check.push(abs);
                }
            } else if let Some(parent) = abs.parent() {
                let p = parent.to_path_buf();
                if !dirs_to_check.contains(&p) {
                    dirs_to_check.push(p);
                }
            }
        }
    } else {
        for d in default_lang_dirs(root) {
            if d.exists() {
                dirs_to_check.push(d);
            }
        }
    }

    println!("\n--- Translation Audit (Placeholders & Untranslated Hints) ---");
    let mut all_en_keys: BTreeSet<String> = BTreeSet::new();

    for d in &dirs_to_check {
        let rel_dir = d
            .strip_prefix(root)
            .unwrap_or(d)
            .to_string_lossy()
            .replace('\\', "/");
        let en_path = d.join("en_us.json");
        if !en_path.exists() {
            continue;
        }
        let en_val: Value = serde_json::from_str(&fs::read_to_string(&en_path)?)?;
        let Some(en_map) = en_val.as_object() else {
            continue;
        };
        for k in en_map.keys() {
            all_en_keys.insert(k.clone());
        }

        let mut dir_files: Vec<PathBuf> = fs::read_dir(d)?
            .filter_map(|e| e.ok())
            .map(|e| e.path())
            .filter(|p| p.is_file() && p.extension().and_then(|s| s.to_str()) == Some("json"))
            .collect();
        dir_files.sort();

        for fp in dir_files {
            let fname = fp.file_name().and_then(|n| n.to_str()).unwrap_or("");
            if fname == "en_us.json" {
                continue;
            }
            let val: Value = serde_json::from_str(&fs::read_to_string(&fp)?)?;
            let Some(map) = val.as_object() else {
                continue;
            };

            let mut placeholder_errors = Vec::new();
            let mut same_as_en = 0usize;

            for (key, en_v) in en_map {
                let Some(en_str) = en_v.as_str() else {
                    continue;
                };
                let Some(loc_str) = map.get(key).and_then(|v| v.as_str()) else {
                    continue;
                };
                let en_ph = extract_placeholders(en_str);
                let mut loc_ph = extract_placeholders(loc_str);
                // A string without placeholders is never formatted, so its percent signs are safe
                if en_ph.is_empty() {
                    loc_ph.retain(|p| !is_percent_suffix(p));
                }
                if en_ph != loc_ph {
                    placeholder_errors.push(format!(
                        "{key} (en={en_ph:?} vs {fname}={loc_ph:?})"
                    ));
                }
                if en_str.len() >= 12 && en_str.contains(' ') && loc_str == en_str {
                    same_as_en += 1;
                }
            }

            if !placeholder_errors.is_empty() {
                audit_ok = false;
                println!(
                    "  [PLACEHOLDER ERROR] {rel_dir}/{fname} ({} mismatches):",
                    placeholder_errors.len()
                );
                for err in placeholder_errors.iter().take(10) {
                    println!("    - {err}");
                }
                if placeholder_errors.len() > 10 {
                    println!("    ... and {} more", placeholder_errors.len() - 10);
                }
            } else if verbose {
                println!("  [OK] {rel_dir}/{fname}: placeholders match");
            }
            if same_as_en > 0 && verbose {
                println!(
                    "  [INFO] {rel_dir}/{fname}: {same_as_en} multi-word strings identical to en_us"
                );
            }
        }
    }

    // Cross-check literal L10n.lang("...") references in Java against en_us.json
    let src_dir = root.join("src");
    if src_dir.exists() && !all_en_keys.is_empty() {
        let key_re = Regex::new(r#"L10n\.lang\(\s*"([a-z0-9_.:\-]+)"\s*\)"#)?;
        let java_files: Vec<PathBuf> = WalkDir::new(&src_dir)
            .into_iter()
            .filter_map(|e| e.ok())
            .filter(|e| e.file_type().is_file())
            .map(|e| e.into_path())
            .filter(|p| p.extension().and_then(|s| s.to_str()) == Some("java"))
            .collect();

        let used_keys: BTreeSet<String> = java_files
            .par_iter()
            .flat_map_iter(|p| {
                fs::read_to_string(p)
                    .ok()
                    .map(|text| {
                        key_re
                            .captures_iter(&text)
                            .map(|c| c[1].to_string())
                            .collect::<Vec<_>>()
                    })
                    .unwrap_or_default()
            })
            .collect();

        let missing_in_json: Vec<&String> = used_keys.difference(&all_en_keys).collect();
        if !missing_in_json.is_empty() {
            println!(
                "  [WARN] {} L10n.lang(...) keys referenced in Java not found in en_us.json:",
                missing_in_json.len()
            );
            for k in missing_in_json.iter().take(15) {
                println!("    - {k}");
            }
            if missing_in_json.len() > 15 {
                println!("    ... and {} more", missing_in_json.len() - 15);
            }
        } else {
            println!(
                "  [OK] All {} literal L10n.lang(...) keys in Java exist in en_us.json.",
                used_keys.len()
            );
        }
    }

    if audit_ok {
        println!("Translation placeholder audit passed!");
    } else {
        println!("Translation placeholder audit found errors.");
    }
    Ok(audit_ok)
}

pub fn run(
    root: &Path,
    targets: &[PathBuf],
    dry_run: bool,
    check: bool,
    parity: bool,
    audit: bool,
    verbose: bool,
) -> Result<u8> {
    let is_dry = dry_run || check;
    let files = get_target_files(root, targets);
    if files.is_empty() {
        println!("No translation JSON files found to process.");
        return Ok(0);
    }

    let mode_label = if is_dry { " (dry run)" } else { "" };
    println!("Scanning {} translation files{mode_label}...", files.len());

    let modified_count = files
        .par_iter()
        .filter(|f| process_file(root, f, is_dry, verbose))
        .count();

    println!(
        "\nDone. {modified_count}/{} files {}.",
        files.len(),
        if is_dry { "need sorting" } else { "updated" }
    );

    let mut parity_ok = true;
    if parity || check || audit {
        parity_ok = check_parity(root, targets, verbose)?;
    }

    let mut audit_ok = true;
    if audit {
        audit_ok = audit_translations(root, targets, verbose)?;
    }

    if (check && modified_count > 0) || ((parity || audit) && !parity_ok) || (audit && !audit_ok) {
        Ok(1)
    } else {
        Ok(0)
    }
}
