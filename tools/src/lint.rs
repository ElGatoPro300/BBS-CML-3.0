use std::collections::BTreeSet;
use std::fs;
use std::path::{Path, PathBuf};

use anyhow::Result;
use rayon::prelude::*;
use tree_sitter::{Node, Parser};
use walkdir::WalkDir;

const MAX_CLASS_LINES: usize = 800;
const MAX_METHOD_LINES: usize = 150;

const FORBIDDEN_DOMAIN_IMPORTS: &[&str] = &[
    "net.minecraft.",
    "com.mojang.",
    "me.jellysquid.",
    "net.caffeinemc.",
    "net.irisshaders.",
    "org.lwjgl.",
];

#[derive(Clone, Copy, PartialEq, Eq)]
enum Severity {
    Error,
    Warn,
}

struct Finding {
    severity: Severity,
    rule: &'static str,
    file: String,
    line: usize,
    message: String,
}

fn collect_java_files(root: &Path, targets: &[PathBuf]) -> Vec<PathBuf> {
    if targets.is_empty() {
        let src = root.join("src");
        let mut files: Vec<PathBuf> = WalkDir::new(&src)
            .into_iter()
            .filter_map(|e| e.ok())
            .filter(|e| e.file_type().is_file())
            .map(|e| e.into_path())
            .filter(|p| p.extension().and_then(|s| s.to_str()) == Some("java"))
            .collect();
        files.sort();
        return files;
    }

    let mut set = BTreeSet::new();
    for t in targets {
        let abs = if t.is_absolute() {
            t.clone()
        } else {
            root.join(t)
        };
        if abs.is_dir() {
            for e in WalkDir::new(&abs).into_iter().filter_map(|e| e.ok()) {
                if e.file_type().is_file()
                    && e.path().extension().and_then(|s| s.to_str()) == Some("java")
                {
                    set.insert(e.into_path());
                }
            }
        } else if abs.is_file() && abs.extension().and_then(|s| s.to_str()) == Some("java") {
            set.insert(abs);
        }
    }
    set.into_iter().collect()
}

fn is_domain_path(rel_posix: &str) -> bool {
    rel_posix.contains("/domain/") || rel_posix.starts_with("src/domain/")
}

fn lint_file(parser: &mut Parser, root: &Path, path: &Path, errors_only: bool) -> Vec<Finding> {
    let Ok(code) = fs::read_to_string(path) else {
        return Vec::new();
    };
    let rel = path
        .strip_prefix(root)
        .unwrap_or(path)
        .to_string_lossy()
        .replace('\\', "/");
    let in_domain = is_domain_path(&rel);
    let mut findings = Vec::new();

    if !errors_only {
        let line_count = code.lines().count();
        if line_count > MAX_CLASS_LINES {
            findings.push(Finding {
                severity: Severity::Warn,
                rule: "class-size",
                file: rel.clone(),
                line: 1,
                message: format!("Class has {line_count} lines (soft limit: {MAX_CLASS_LINES})"),
            });
        }
    }

    let Some(tree) = parser.parse(&code, None) else {
        return findings;
    };

    let bytes = code.as_bytes();
    let mut cursor = tree.walk();
    let mut done = false;

    while !done {
        let node = cursor.node();
        check_node(node, bytes, &rel, in_domain, errors_only, &mut findings);

        if !matches!(
            node.kind(),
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
                done = true;
                break;
            }
            if cursor.goto_next_sibling() {
                break;
            }
        }
    }

    findings
}

fn check_node(
    node: Node,
    bytes: &[u8],
    rel: &str,
    in_domain: bool,
    errors_only: bool,
    findings: &mut Vec<Finding>,
) {
    let kind = node.kind();
    let start_line = node.start_position().row + 1;

    if kind == "import_declaration" && in_domain {
        if let Ok(text) = node.utf8_text(bytes) {
            for forbidden in FORBIDDEN_DOMAIN_IMPORTS {
                if text.contains(forbidden) {
                    findings.push(Finding {
                        severity: Severity::Error,
                        rule: "domain-boundary",
                        file: rel.to_string(),
                        line: start_line,
                        message: format!(
                            "Forbidden engine import in domain layer: {}",
                            text.trim()
                        ),
                    });
                    break;
                }
            }
        }
        return;
    }

    if errors_only {
        return;
    }

    match kind {
        "method_declaration" | "constructor_declaration" => {
            let lines = node.end_position().row.saturating_sub(node.start_position().row) + 1;
            if lines > MAX_METHOD_LINES {
                let name = node
                    .child_by_field_name("name")
                    .and_then(|n| n.utf8_text(bytes).ok())
                    .unwrap_or("<anonymous>");
                findings.push(Finding {
                    severity: Severity::Warn,
                    rule: "method-size",
                    file: rel.to_string(),
                    line: start_line,
                    message: format!("Method '{name}' has {lines} lines (limit: {MAX_METHOD_LINES})"),
                });
            }
        }
        "field_declaration" => {
            let mut has_public = false;
            let mut has_static = false;
            let mut has_final = false;
            let mut cursor = node.walk();
            for child in node.children(&mut cursor) {
                if child.kind() == "modifiers" {
                    if let Ok(m) = child.utf8_text(bytes) {
                        for tok in m.split_whitespace() {
                            match tok {
                                "public" => has_public = true,
                                "static" => has_static = true,
                                "final" => has_final = true,
                                _ => {}
                            }
                        }
                    }
                }
            }
            if has_public && has_static && !has_final {
                findings.push(Finding {
                    severity: Severity::Warn,
                    rule: "mutable-static",
                    file: rel.to_string(),
                    line: start_line,
                    message: "Mutable 'public static' field (missing 'final')".to_string(),
                });
            }
        }
        "local_variable_declaration" => {
            if let Some(ty) = node.child_by_field_name("type") {
                if ty.utf8_text(bytes).ok() == Some("var") {
                    findings.push(Finding {
                        severity: Severity::Warn,
                        rule: "var-keyword",
                        file: rel.to_string(),
                        line: start_line,
                        message: "Avoid 'var' keyword (use explicit types)".to_string(),
                    });
                }
            }
        }
        "floating_point_literal" => {
            if let Ok(text) = node.utf8_text(bytes) {
                if text.ends_with('f') || text.ends_with('d') {
                    findings.push(Finding {
                        severity: Severity::Warn,
                        rule: "lowercase-literal",
                        file: rel.to_string(),
                        line: start_line,
                        message: format!(
                            "Use uppercase suffix on numeric literal: '{text}'"
                        ),
                    });
                }
            }
        }
        "decimal_integer_literal" => {
            if let Ok(text) = node.utf8_text(bytes) {
                if text.ends_with('l') {
                    findings.push(Finding {
                        severity: Severity::Warn,
                        rule: "lowercase-literal",
                        file: rel.to_string(),
                        line: start_line,
                        message: format!("Use uppercase 'L' suffix on long literal: '{text}'"),
                    });
                }
            }
        }
        "method_invocation" => {
            if let Ok(text) = node.utf8_text(bytes) {
                if text.starts_with("IKey.raw(\"") {
                    let inner = text
                        .trim_start_matches("IKey.raw(\"")
                        .split('"')
                        .next()
                        .unwrap_or("");
                    if inner.chars().any(|c| c.is_alphabetic()) && inner.len() > 2 {
                        findings.push(Finding {
                            severity: Severity::Warn,
                            rule: "hardcoded-ikey-raw",
                            file: rel.to_string(),
                            line: start_line,
                            message: format!(
                                "Hardcoded literal in IKey.raw(\"{inner}\") — use UIKeys / IKey.lang"
                            ),
                        });
                    }
                }
            }
        }
        _ => {}
    }
}

pub fn run(
    root: &Path,
    targets: &[PathBuf],
    strict: bool,
    errors_only: bool,
    max_print: usize,
) -> Result<u8> {
    let files = collect_java_files(root, targets);
    if files.is_empty() {
        println!("No Java files found to lint.");
        return Ok(0);
    }

    let all_findings: Vec<Finding> = files
        .par_iter()
        .map_init(
            || {
                let mut p = Parser::new();
                let _ = p.set_language(&tree_sitter_java::LANGUAGE.into());
                p
            },
            |parser, f| lint_file(parser, root, f, errors_only),
        )
        .flatten()
        .collect();

    let errors: Vec<&Finding> = all_findings
        .iter()
        .filter(|f| f.severity == Severity::Error)
        .collect();
    let warnings: Vec<&Finding> = all_findings
        .iter()
        .filter(|f| f.severity == Severity::Warn)
        .collect();

    let mut printed = 0usize;
    for f in errors.iter().chain(warnings.iter()) {
        if max_print > 0 && printed >= max_print {
            break;
        }
        let tag = match f.severity {
            Severity::Error => "ERROR",
            Severity::Warn => "WARN ",
        };
        println!("[{tag}] [{}] {}:{} — {}", f.rule, f.file, f.line, f.message);
        printed += 1;
    }
    if max_print > 0 && all_findings.len() > max_print {
        println!(
            "... and {} more findings (pass --limit 0 to show all).",
            all_findings.len() - max_print
        );
    }

    println!(
        "\nLinted {} Java files: {} errors, {} warnings.",
        files.len(),
        errors.len(),
        warnings.len()
    );

    if !errors.is_empty() || (strict && !warnings.is_empty()) {
        Ok(1)
    } else {
        Ok(0)
    }
}
