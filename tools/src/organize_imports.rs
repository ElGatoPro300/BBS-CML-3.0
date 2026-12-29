use std::collections::{BTreeSet, HashMap, HashSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;

use anyhow::Result;
use rayon::prelude::*;
use regex::{Captures, Regex};
use tree_sitter::Parser;
use walkdir::WalkDir;

const IMPORT_GROUPS: &[&str] = &[
    // BBS Mod / Local Project
    "mchorse.bbs_mod",
    "mchorse",
    // Fabric
    "net.fabricmc",
    // Minecraft
    "net.minecraft",
    // Iris & Sodium
    "net.irisshaders",
    "net.caffeinemc",
    "me.jellysquid",
    // Mixin
    "org.spongepowered",
    "com.llamalad7",
    // Math & Mojang & Libraries
    "org.joml",
    "com.mojang",
    "com.google",
    "org.lwjgl",
    "io.netty",
    "org.slf4j",
    "org.apache",
    "org.jetbrains",
    "org.objectweb",
    "it.unimi",
    "com.ibm",
    "joptsimple",
    // Standard Java / JVM
    "java",
    "javax",
    "sun",
    // Dev / Third-party
    "dev",
];

const WHITELIST: &[&str] = &["java.lang.Math"];

const JAVA_LANG_CLASSES: &[&str] = &[
    "Appendable",
    "AutoCloseable",
    "CharSequence",
    "Cloneable",
    "Comparable",
    "Iterable",
    "Readable",
    "Runnable",
    "Boolean",
    "Byte",
    "Character",
    "Class",
    "ClassLoader",
    "ClassValue",
    "Compiler",
    "Double",
    "Enum",
    "Float",
    "InheritableThreadLocal",
    "Integer",
    "Long",
    "Math",
    "Number",
    "Object",
    "Package",
    "Process",
    "ProcessBuilder",
    "Record",
    "Runtime",
    "RuntimePermission",
    "SecurityManager",
    "Short",
    "StackTraceElement",
    "StrictMath",
    "String",
    "StringBuffer",
    "StringBuilder",
    "System",
    "Thread",
    "ThreadGroup",
    "ThreadLocal",
    "Throwable",
    "Void",
    "Exception",
    "RuntimeException",
    "Error",
    "IllegalArgumentException",
    "IllegalStateException",
    "NullPointerException",
    "IndexOutOfBoundsException",
    "UnsupportedOperationException",
];

fn fqn_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r#"('(?:\\.|[^'\\])*'|"(?:\\.|[^"\\])*"|/\*[\s\S]*?\*/|//[^\r\n]*)|\b((?:mchorse|net|com|org|java|javax|sun|dev|io|me|joptsimple|it)\.(?:[a-z0-9_]+\.)+[A-Z][a-zA-Z0-9_]*)\b"#,
        )
        .expect("valid FQN_REGEX")
    })
}

fn strip_literals_comments_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r#"('(?:\\.|[^'\\])*'|"(?:\\.|[^"\\])*"|/\*[\s\S]*?\*/|//[^\r\n]*)"#)
            .expect("valid STRIP_LITERALS_COMMENTS")
    })
}

fn java_lang_set() -> &'static HashSet<&'static str> {
    static SET: OnceLock<HashSet<&'static str>> = OnceLock::new();
    SET.get_or_init(|| JAVA_LANG_CLASSES.iter().copied().collect())
}

fn get_target_files(root: &Path, targets: &[PathBuf]) -> Vec<PathBuf> {
    if targets.is_empty() {
        let search_dir = root.join("src");
        if !search_dir.exists() {
            println!("Warning: Default source directory not found: {}", search_dir.display());
            return Vec::new();
        }
        let mut files: Vec<PathBuf> = WalkDir::new(&search_dir)
            .into_iter()
            .filter_map(|e| e.ok())
            .filter(|e| e.file_type().is_file())
            .map(|e| e.into_path())
            .filter(|p| p.extension().and_then(|s| s.to_str()) == Some("java"))
            .collect();
        files.sort();
        return files;
    }

    let mut resolved = BTreeSet::new();
    for target in targets {
        let abs = if target.is_absolute() {
            target.clone()
        } else {
            root.join(target)
        };
        if abs.is_dir() {
            for entry in WalkDir::new(&abs).into_iter().filter_map(|e| e.ok()) {
                if entry.file_type().is_file()
                    && entry.path().extension().and_then(|s| s.to_str()) == Some("java")
                {
                    resolved.insert(entry.into_path());
                }
            }
        } else if abs.is_file() && abs.extension().and_then(|s| s.to_str()) == Some("java") {
            resolved.insert(abs);
        }
    }
    resolved.into_iter().collect()
}

fn sort_imports(imports: &[String]) -> Vec<String> {
    if imports.is_empty() {
        return Vec::new();
    }

    let mut cleaned = BTreeSet::new();
    for imp in imports {
        let s = imp.trim().trim_end_matches(';').trim();
        if !s.is_empty() {
            cleaned.insert(s.to_string());
        }
    }

    let mut static_imports = Vec::new();
    let mut grouped: Vec<Vec<String>> = vec![Vec::new(); IMPORT_GROUPS.len()];
    let mut others = Vec::new();

    for imp in cleaned {
        if imp.starts_with("import static ") {
            static_imports.push(imp);
            continue;
        }
        let pkg_part = imp.strip_prefix("import ").unwrap_or(&imp).trim();
        let mut matched = false;
        for (idx, group) in IMPORT_GROUPS.iter().enumerate() {
            if pkg_part == *group
                || (pkg_part.starts_with(group)
                    && pkg_part.as_bytes().get(group.len()) == Some(&b'.'))
            {
                grouped[idx].push(imp.clone());
                matched = true;
                break;
            }
        }
        if !matched {
            others.push(imp);
        }
    }

    let mut result = Vec::new();

    if !static_imports.is_empty() {
        result.extend(static_imports);
    }

    for mut group in grouped {
        if !group.is_empty() {
            if !result.is_empty() {
                result.push(String::new());
            }
            group.sort();
            result.extend(group);
        }
    }

    if !others.is_empty() {
        if !result.is_empty() {
            result.push(String::new());
        }
        others.sort();
        result.extend(others);
    }

    result
}

fn collect_ast_identifiers<'a>(parser: &mut Parser, code: &'a str) -> HashSet<&'a str> {
    let Some(tree) = parser.parse(code, None) else {
        return HashSet::new();
    };
    let mut words = HashSet::new();
    let mut cursor = tree.walk();
    let mut reached_root = false;
    while !reached_root {
        let node = cursor.node();
        let kind = node.kind();
        if matches!(kind, "identifier" | "type_identifier") {
            if let Ok(text) = node.utf8_text(code.as_bytes()) {
                words.insert(text);
            }
        }
        // Skip descending into comments/strings for speed
        if !matches!(
            kind,
            "line_comment" | "block_comment" | "string_literal" | "character_literal"
        ) && cursor.goto_first_child()
        {
            continue;
        }
        if cursor.goto_next_sibling() {
            continue;
        }
        loop {
            if !cursor.goto_parent() {
                reached_root = true;
                break;
            }
            if cursor.goto_next_sibling() {
                break;
            }
        }
    }
    words
}

fn collect_word_tokens(code: &str) -> HashSet<&str> {
    let mut words = HashSet::new();
    let mut start: Option<usize> = None;
    for (idx, ch) in code.char_indices() {
        let is_word = ch.is_alphanumeric() || ch == '_';
        match (start, is_word) {
            (None, true) => start = Some(idx),
            (Some(s), false) => {
                words.insert(&code[s..idx]);
                start = None;
            }
            _ => {}
        }
    }
    if let Some(s) = start {
        words.insert(&code[s..]);
    }
    words
}

enum FileOutcome {
    Modified(String),
    Ok(String),
    Error(String),
}

fn process_file(
    parser: &mut Parser,
    root: &Path,
    filepath: &Path,
    dry_run: bool,
    verbose: bool,
) -> FileOutcome {
    let content = match fs::read_to_string(filepath) {
        Ok(c) => c,
        Err(e) => return FileOutcome::Error(format!("[ERROR] processing {}: {e}", filepath.display())),
    };

    let crlf = content.contains("\r\n");
    let eol = if crlf { "\r\n" } else { "\n" };

    let mut header_lines: Vec<&str> = Vec::new();
    let mut package_line = String::new();
    let mut current_package = String::new();
    let mut imports: Vec<String> = Vec::new();
    let mut body_lines: Vec<&str> = Vec::new();

    let mut in_header = true;
    let mut in_imports = false;
    let mut finished_imports = false;

    for line in content.lines() {
        let trimmed = line.trim();

        if in_header
            && package_line.is_empty()
            && !trimmed.starts_with("import ")
            && !trimmed.starts_with("package ")
        {
            if !trimmed.is_empty() || !header_lines.is_empty() {
                header_lines.push(line);
            }
            continue;
        }

        if trimmed.starts_with("package ") {
            in_header = false;
            package_line = trimmed.trim_end_matches(';').to_string();
            current_package = trimmed["package ".len()..]
                .trim_end_matches(';')
                .trim()
                .to_string();
        } else if trimmed.starts_with("import ") {
            in_header = false;
            in_imports = true;
            imports.push(trimmed.trim_end_matches(';').to_string());
        } else if in_imports && trimmed.is_empty() && !finished_imports {
            continue;
        } else if in_imports && !trimmed.starts_with("import ") && !trimmed.is_empty() {
            finished_imports = true;
            body_lines.push(line);
        } else if finished_imports
            || (!in_imports && !trimmed.is_empty() && !trimmed.starts_with("package "))
        {
            in_header = false;
            finished_imports = true;
            body_lines.push(line);
        }
    }

    let body = body_lines.join(eol);
    let file_class_name = filepath
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("")
        .to_string();

    let mut simple_to_fqn: HashMap<String, String> = HashMap::new();
    for imp in &imports {
        if imp.starts_with("import static ") {
            continue;
        }
        let fqn = imp.strip_prefix("import ").unwrap_or(imp).trim();
        if let Some(simple) = fqn.rsplit('.').next() {
            simple_to_fqn.insert(simple.to_string(), fqn.to_string());
        }
    }

    let java_lang = java_lang_set();
    let new_body = fqn_regex()
        .replace_all(&body, |caps: &Captures| {
            if let Some(lit) = caps.get(1) {
                return lit.as_str().to_string();
            }
            let fqn = caps.get(2).map(|m| m.as_str()).unwrap_or("");
            if WHITELIST.contains(&fqn) {
                return fqn.to_string();
            }
            let Some((pkg_name, class_name)) = fqn.rsplit_once('.') else {
                return fqn.to_string();
            };

            // An import with the same name means another class: the whole name has to stay
            if let Some(existing) = simple_to_fqn.get(class_name) {
                if existing != fqn {
                    return fqn.to_string();
                }
            }

            if pkg_name == "java.lang" && java_lang.contains(class_name) {
                return class_name.to_string();
            }
            if pkg_name == current_package {
                return class_name.to_string();
            }
            if class_name == file_class_name && pkg_name != current_package {
                return fqn.to_string();
            }

            simple_to_fqn.insert(class_name.to_string(), fqn.to_string());
            imports.push(format!("import {fqn}"));
            class_name.to_string()
        })
        .into_owned();

    let ast_words = collect_ast_identifiers(parser, &new_body);
    let code_only_body = if ast_words.is_empty() {
        Some(strip_literals_comments_regex().replace_all(&new_body, " ").into_owned())
    } else {
        None
    };
    let fallback_words = code_only_body
        .as_deref()
        .map(collect_word_tokens)
        .unwrap_or_default();
    let used_words = if ast_words.is_empty() {
        &fallback_words
    } else {
        &ast_words
    };

    let mut filtered_imports = Vec::with_capacity(imports.len());
    for imp in &imports {
        let s_imp = imp.trim().trim_end_matches(';').trim();
        if s_imp.is_empty() {
            continue;
        }

        if let Some(static_target) = s_imp.strip_prefix("import static ") {
            let static_target = static_target.trim();
            let static_member = static_target.rsplit('.').next().unwrap_or("");
            if static_member == "*" || used_words.contains(static_member) {
                filtered_imports.push(s_imp.to_string());
            }
            continue;
        }

        let fqn = s_imp.strip_prefix("import ").unwrap_or(s_imp).trim();
        let Some((pkg_name, class_name)) = fqn.rsplit_once('.') else {
            continue;
        };

        if WHITELIST.contains(&fqn) || class_name == "*" {
            filtered_imports.push(s_imp.to_string());
            continue;
        }
        if pkg_name == current_package {
            continue;
        }
        if pkg_name == "java.lang" && java_lang.contains(class_name) {
            continue;
        }
        if used_words.contains(class_name) {
            filtered_imports.push(s_imp.to_string());
        }
    }

    let sorted_imps = sort_imports(&filtered_imports);

    let mut final_text = String::with_capacity(content.len() + 64);

    if !header_lines.is_empty() {
        let header_joined = header_lines.join(eol);
        let header_text = header_joined.trim();
        if !header_text.is_empty() {
            final_text.push_str(header_text);
            final_text.push_str(eol);
            final_text.push_str(eol);
        }
    }

    if !package_line.is_empty() {
        final_text.push_str(&package_line);
        final_text.push(';');
        final_text.push_str(eol);
        final_text.push_str(eol);
    }

    for imp in &sorted_imps {
        if imp.is_empty() {
            final_text.push_str(eol);
        } else {
            final_text.push_str(imp);
            final_text.push(';');
            final_text.push_str(eol);
        }
    }

    if !sorted_imps.is_empty() {
        final_text.push_str(eol);
    }

    final_text.push_str(new_body.trim_start());
    let trimmed_end_len = final_text.trim_end().len();
    final_text.truncate(trimmed_end_len);
    final_text.push_str(eol);

    let rel_path = filepath
        .strip_prefix(root)
        .unwrap_or(filepath)
        .display()
        .to_string();

    if final_text != content {
        if !dry_run {
            if let Err(e) = fs::write(filepath, &final_text) {
                return FileOutcome::Error(format!("[ERROR] writing {}: {e}", filepath.display()));
            }
            FileOutcome::Modified(format!("[MODIFIED] {rel_path}"))
        } else {
            FileOutcome::Modified(format!("[NEEDS UPDATE] {rel_path}"))
        }
    } else if verbose {
        FileOutcome::Ok(format!("[OK] {rel_path}"))
    } else {
        FileOutcome::Ok(String::new())
    }
}

pub fn run(
    root: &Path,
    targets: &[PathBuf],
    dry_run: bool,
    check: bool,
    verbose: bool,
) -> Result<u8> {
    let is_dry = dry_run || check;
    let files = get_target_files(root, targets);
    if files.is_empty() {
        println!("No Java files found to process.");
        return Ok(0);
    }

    let mode_label = if is_dry { " (dry run)" } else { "" };
    println!("Scanning {} Java files{mode_label}...", files.len());

    // Process in parallel with rayon, reusing one tree-sitter Parser per worker thread
    let outcomes: Vec<FileOutcome> = files
        .par_iter()
        .map_init(
            || {
                let mut p = Parser::new();
                let _ = p.set_language(&tree_sitter_java::LANGUAGE.into());
                p
            },
            |parser, f| process_file(parser, root, f, is_dry, verbose),
        )
        .collect();

    let mut modified_count = 0usize;
    for outcome in outcomes {
        match outcome {
            FileOutcome::Modified(msg) => {
                println!("{msg}");
                modified_count += 1;
            }
            FileOutcome::Ok(msg) => {
                if !msg.is_empty() {
                    println!("{msg}");
                }
            }
            FileOutcome::Error(msg) => {
                eprintln!("{msg}");
            }
        }
    }

    println!(
        "\nDone. {modified_count}/{} files {}.",
        files.len(),
        if is_dry { "need organizing" } else { "updated" }
    );

    if check && modified_count > 0 {
        Ok(1)
    } else {
        Ok(0)
    }
}
