use std::collections::BTreeSet;
use std::env;
use std::fs;
use std::io::Write;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::time::Instant;

use anyhow::{bail, Context, Result};
use rayon::prelude::*;
use serde_json::json;
use sha2::{Digest, Sha256};
use tempfile::Builder as TempBuilder;
use walkdir::WalkDir;
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipWriter};

use crate::classpath::{
    build_dir, find_java_bin, libraries, normalize_slashes, target, workspace_classpath, PATH_SEP,
};

enum CheckKind {
    Remap(&'static str),
    /// Like Remap, with the client classes too
    RemapClient(&'static str),
    /// Like Remap, with options for the JVM
    RemapJvm(&'static str, &'static [&'static str]),
    Fixture(&'static str),
    ColorEffects,
    SharedLibrary,
}

/* Sources that go with every fixture */
const SHARED_SOURCES: &[&str] = &["PovClientCheck"];

const CHECKS: &[(&str, CheckKind)] = &[
    ("action_overlay", CheckKind::Remap("tools/checks/ActionOverlayCheck.java")),
    ("actor_hold", CheckKind::Remap("tools/checks/ActorHoldCheck.java")),
    ("array_modifier", CheckKind::Remap("tools/checks/ArrayModifierCheck.java")),
    ("asset_upload", CheckKind::Fixture("AssetUploadTransferCheck")),
    ("bbs2_conversion", CheckKind::Fixture("Bbs2ConversionCheck")),
    ("capture_domain", CheckKind::Remap("tools/checks/CaptureDomainCheck.java")),
    ("cml2_conversion", CheckKind::Fixture("Cml2ConversionCheck")),
    ("color_effects", CheckKind::ColorEffects),
    ("color_migration", CheckKind::Remap("tools/checks/ColorMigrationCheck.java")),
    ("color_modifiers", CheckKind::Remap("tools/checks/ColorModifiersCheck.java")),
    ("constraints", CheckKind::Fixture("ConstraintCheck")),
    ("deferred_writer", CheckKind::Fixture("DeferredWriterCheck")),
    ("film_project", CheckKind::Fixture("FilmProjectCheck")),
    ("film_sync_path", CheckKind::Remap("tools/checks/FilmSyncPathCheck.java")),
    ("focus_migration", CheckKind::Remap("tools/checks/FocusMigrationCheck.java")),
    ("formula", CheckKind::Remap("tools/checks/FormulaCheck.java")),
    ("fs_conversion", CheckKind::Fixture("FsConversionCheck")),
    ("glint", CheckKind::Remap("tools/checks/GlintCheck.java")),
    ("group_migration", CheckKind::Remap("tools/checks/GroupMigrationCheck.java")),
    ("insert_if_changed", CheckKind::Remap("tools/checks/InsertIfChangedCheck.java")),
    ("keyframe_economy", CheckKind::Remap("tools/checks/KeyframeEconomyCheck.java")),
    ("mcp_protocol", CheckKind::Remap("tools/checks/McpProtocolCheck.java")),
    ("limit_migration", CheckKind::Fixture("LimitMigrationCheck")),
    ("mineimator_import", CheckKind::Fixture("MineimatorImportCheck")),
    (
        "modifier_capability",
        CheckKind::RemapJvm(
            "tools/checks/ModifierCapabilityCheck.java",
            &["-Dbbs.debug.modifierProfile=true"],
        ),
    ),
    ("modifier_folders", CheckKind::Remap("tools/checks/ModifierFoldersCheck.java")),
    ("modifier_preset", CheckKind::Remap("tools/checks/ModifierPresetCheck.java")),
    ("modifier_type_contract", CheckKind::Remap("tools/checks/ModifierTypeContractCheck.java")),
    ("mount_resolver", CheckKind::Remap("tools/checks/MountResolverCheck.java")),
    ("nbt_tracks", CheckKind::Remap("tools/checks/NbtTracksDomainCheck.java")),
    ("outline", CheckKind::Remap("tools/checks/OutlineCheck.java")),
    ("outline_geometry", CheckKind::Remap("tools/checks/OutlineGeometryCheck.java")),
    ("outline_migration", CheckKind::Remap("tools/checks/OutlineMigrationCheck.java")),
    ("overlay_pose", CheckKind::Remap("tools/checks/OverlayPoseCheck.java")),
    ("particle_emission", CheckKind::Remap("tools/checks/ParticleEmissionCheck.java")),
    ("recording_takes", CheckKind::Remap("tools/checks/RecordingTakesCheck.java")),
    ("render_layers", CheckKind::RemapClient("tools/checks/RenderLayersCheck.java")),
    ("ropes", CheckKind::Remap("tools/checks/RopeCheck.java")),
    ("rule_time", CheckKind::Remap("tools/checks/RuleTimeCheck.java")),
    (
        "saved_block_states",
        /* Without the loader of the mods, the older games do not pass the verification of Java */
        CheckKind::RemapJvm(
            "tools/checks/SavedBlockStatesCheck.java",
            &["-XX:+UnlockDiagnosticVMOptions", "-XX:-BytecodeVerificationRemote"],
        ),
    ),
    ("shared_library", CheckKind::SharedLibrary),
    ("texture_composition", CheckKind::Fixture("TextureCompositionCheck")),
    ("variables_resolver", CheckKind::Remap("tools/checks/VariablesResolverCheck.java")),
    ("world_export", CheckKind::Fixture("WorldExportCheck")),
];

impl CheckKind {
    /// The arguments of java for the checks that run on the remapped classpath
    fn remap_args(&self, root: &Path) -> Result<Option<String>> {
        let (java_rel, client, jvm): (&str, bool, &[&str]) = match self {
            CheckKind::Remap(java_rel) => (java_rel, false, &[]),
            CheckKind::RemapClient(java_rel) => (java_rel, true, &[]),
            CheckKind::RemapJvm(java_rel, jvm) => (java_rel, false, jvm),
            _ => return Ok(None),
        };

        let mut classpath = vec![normalize_slashes(&build_dir(root)?.join("classes/java/main"))];
        if client {
            classpath.push(normalize_slashes(&build_dir(root)?.join("classes/java/client")));
        }
        classpath.extend(libraries(root)?.iter().map(|e| normalize_slashes(e)));

        let mut args = String::new();
        for option in jvm {
            args.push_str(option);
            args.push('\n');
        }
        args.push_str(&format!("-cp\n\"{}\"\n\"{java_rel}\"\n", classpath.join(PATH_SEP)));
        Ok(Some(args))
    }
}

/// Where the checks of the chosen version leave their files, so the ones of two versions can run together.
fn checks_dir(root: &Path) -> Result<PathBuf> {
    let folder = build_dir(root)?.join("checks");
    fs::create_dir_all(&folder)?;

    Ok(folder)
}

pub fn run(
    root: &Path,
    name: Option<&str>,
    list: bool,
    all: bool,
    jobs: usize,
    client: bool,
    gpu: bool,
    game_dir: Option<&Path>,
) -> Result<u8> {
    if all {
        return run_all(root, jobs);
    }
    if list || name.is_none() {
        println!("Available checks ({}):", CHECKS.len());
        for (check_name, _) in CHECKS {
            println!("  {check_name}");
        }
        return Ok(0);
    }

    let raw_name = name.unwrap();
    let normalized = raw_name
        .strip_prefix("check_")
        .unwrap_or(raw_name)
        .strip_suffix(".py")
        .unwrap_or(raw_name.strip_prefix("check_").unwrap_or(raw_name));

    let Some((_, kind)) = CHECKS.iter().find(|(k, _)| *k == normalized) else {
        bail!("Unknown check '{raw_name}'. Run `bbs-tools check --list` to see all checks.");
    };

    if let Some(args) = kind.remap_args(root)? {
        return run_remap_check(root, normalized, &args);
    }

    match kind {
        CheckKind::Remap(..) | CheckKind::RemapClient(..) | CheckKind::RemapJvm(..) => {
            unreachable!("run with its remapped classpath above")
        }
        CheckKind::Fixture(fixture) => run_fixture(root, fixture, client, game_dir),
        CheckKind::ColorEffects => run_color_effects(root, gpu),
        CheckKind::SharedLibrary => run_shared_library(root),
    }
}

fn run_all(root: &Path, jobs: usize) -> Result<u8> {
    let max_jobs = jobs.max(1);
    let total_start = Instant::now();
    println!(
        "Running all {} non-client checks in parallel (jobs={max_jobs})...",
        CHECKS.len()
    );

    let pool = rayon::ThreadPoolBuilder::new()
        .num_threads(max_jobs)
        .build()?;

    let results: Vec<(&str, bool, u128, String)> = pool.install(|| {
        CHECKS
            .par_iter()
            .map(|(check_name, kind)| {
                let start = Instant::now();
                let res = run_check_captured(root, check_name, kind);
                let elapsed = start.elapsed().as_millis();
                match res {
                    Ok((true, _)) => (*check_name, true, elapsed, String::new()),
                    Ok((false, out)) => (*check_name, false, elapsed, out),
                    Err(e) => (*check_name, false, elapsed, format!("{e:#}")),
                }
            })
            .collect()
    });

    let mut passed = 0usize;
    let mut failed = Vec::new();
    for (name, ok, ms, detail) in &results {
        if *ok {
            passed += 1;
            println!("  [PASS] {name:<26} ({ms:>5} ms)");
        } else {
            println!("  [FAIL] {name:<26} ({ms:>5} ms)");
            failed.push((*name, detail.clone()));
        }
    }

    println!(
        "\nSummary: {passed}/{} checks passed in {:.2}s.",
        results.len(),
        total_start.elapsed().as_secs_f64()
    );

    if !failed.is_empty() {
        println!("\n--- Failure details ---");
        for (name, detail) in failed {
            println!("\n[{name}]:\n{}", detail.trim());
        }
        return Ok(1);
    }
    Ok(0)
}

fn run_check_captured(root: &Path, name: &str, kind: &CheckKind) -> Result<(bool, String)> {
    let java = find_java_bin(root, "java");
    if let Some(args) = kind.remap_args(root)? {
        let dir = TempBuilder::new().prefix(&format!("bbs-{name}-")).tempdir()?;
        let args_file = dir.path().join("java.args");
        fs::write(&args_file, args)?;
        let out = Command::new(&java)
            .arg(format!("@{}", args_file.display()))
            .current_dir(root)
            .output()?;
        let combined = format!(
            "{}{}",
            String::from_utf8_lossy(&out.stdout),
            String::from_utf8_lossy(&out.stderr)
        );
        return Ok((out.status.success(), combined));
    }

    match kind {
        CheckKind::Remap(..) | CheckKind::RemapClient(..) | CheckKind::RemapJvm(..) => {
            unreachable!("run with its remapped classpath above")
        }
        CheckKind::Fixture(fixture) => {
            let source = root.join("tools/checks").join(format!("{fixture}.java"));
            let classpath = workspace_classpath(root)?;
            let dir = TempBuilder::new().prefix("bbs-java-fixture-").tempdir()?;
            let args_file = dir.path().join("check.args");
            fs::write(
                &args_file,
                format!(
                    "-cp\n\"{}\"\n\"{}\"\n",
                    classpath.replace('\\', "/"),
                    normalize_slashes(&source)
                ),
            )?;
            let out = Command::new(&java)
                .arg(format!("@{}", args_file.display()))
                .current_dir(root)
                .output()?;
            let combined = format!(
                "{}{}",
                String::from_utf8_lossy(&out.stdout),
                String::from_utf8_lossy(&out.stderr)
            );
            Ok((out.status.success(), combined))
        }
        CheckKind::ColorEffects => {
            let mut combined = String::new();
            for check in [
                "tools/checks/ColorEffectsCheck.java",
                "tools/checks/ColorMaskCheck.java",
            ] {
                let out = Command::new(&java)
                    .arg("-cp")
                    .arg(build_dir(root)?.join("classes/java/main"))
                    .arg(check)
                    .current_dir(root)
                    .output()?;
                combined.push_str(&String::from_utf8_lossy(&out.stdout));
                combined.push_str(&String::from_utf8_lossy(&out.stderr));
                if !out.status.success() {
                    return Ok((false, combined));
                }
            }
            Ok((true, combined))
        }
        CheckKind::SharedLibrary => {
            let entries = libraries(root)?;
            let gson = entries
                .iter()
                .find(|p| {
                    p.file_name()
                        .and_then(|n| n.to_str())
                        .map(|n| n.starts_with("gson-"))
                        .unwrap_or(false)
                })
                .context("gson jar not found")?;
            let output = checks_dir(root)?.join("shared-library");
            fs::create_dir_all(&output)?;
            let source = root.join("src/main/java/mchorse/bbs_mod/storage");
            let mut files: Vec<PathBuf> = [
                "AtomicFiles",
                "LibraryDocuments",
                "LibraryPaths",
                "PreferenceStore",
            ]
            .iter()
            .map(|n| source.join(format!("{n}.java")))
            .collect();
            files.push(root.join("tools/checks/SharedLibraryCheck.java"));
            let javac = find_java_bin(root, "javac");
            let mut compile = Command::new(&javac);
            compile
                .args(["-encoding", "UTF-8", "-cp"])
                .arg(gson)
                .arg("-d")
                .arg(&output);
            for f in &files {
                compile.arg(f);
            }
            let c_out = compile.output()?;
            if !c_out.status.success() {
                return Ok((
                    false,
                    format!(
                        "{}{}",
                        String::from_utf8_lossy(&c_out.stdout),
                        String::from_utf8_lossy(&c_out.stderr)
                    ),
                ));
            }
            let run_cp = format!("{}{PATH_SEP}{}", output.display(), gson.display());
            let out = Command::new(&java)
                .args(["-cp", &run_cp, "SharedLibraryCheck"])
                .output()?;
            let combined = format!(
                "{}{}",
                String::from_utf8_lossy(&out.stdout),
                String::from_utf8_lossy(&out.stderr)
            );
            Ok((out.status.success(), combined))
        }
    }
}

fn run_remap_check(root: &Path, name: &str, args: &str) -> Result<u8> {
    let java = find_java_bin(root, "java");
    let dir = TempBuilder::new()
        .prefix(&format!("bbs-{name}-"))
        .tempdir()?;
    let args_file = dir.path().join("java.args");
    fs::write(&args_file, args)?;

    let status = Command::new(&java)
        .arg(format!("@{}", args_file.display()))
        .current_dir(root)
        .status()
        .with_context(|| format!("Failed to invoke {}", java.display()))?;

    Ok(if status.success() { 0 } else { 1 })
}

pub fn run_fixture(
    root: &Path,
    name: &str,
    client: bool,
    game_dir: Option<&Path>,
) -> Result<u8> {
    let source = root.join("tools/checks").join(format!("{name}.java"));
    let classpath = workspace_classpath(root)?;

    if !client {
        let java = find_java_bin(root, "java");
        let dir = TempBuilder::new().prefix("bbs-java-fixture-").tempdir()?;
        let args_file = dir.path().join("check.args");
        let cp_norm = classpath.replace('\\', "/");
        let src_norm = normalize_slashes(&source);
        fs::write(&args_file, format!("-cp\n\"{cp_norm}\"\n\"{src_norm}\"\n"))?;

        let status = Command::new(&java)
            .arg(format!("@{}", args_file.display()))
            .current_dir(root)
            .status()
            .with_context(|| format!("Failed to invoke {}", java.display()))?;
        return Ok(if status.success() { 0 } else { 1 });
    }

    let checks_dir = root.join("tools/checks");
    let mut sources: Vec<PathBuf> = fs::read_dir(&checks_dir)?
        .filter_map(|e| e.ok())
        .map(|e| e.path())
        .filter(|p| {
            let fname = p.file_name().and_then(|n| n.to_str()).unwrap_or("");
            fname.ends_with(".java")
                && (fname.starts_with(name) || SHARED_SOURCES.iter().any(|shared| fname.starts_with(shared)))
        })
        .collect();
    sources.sort();
    let arguments = match game_dir {
        Some(folder) => {
            let resolved = folder.canonicalize().unwrap_or_else(|_| folder.to_path_buf());
            fs::create_dir_all(&resolved)?;
            Some(format!("--gameDir '{}'", normalize_slashes(&resolved)))
        }
        None => None,
    };
    Ok(u8::from(!start_client(root, name, &sources, arguments.as_deref())?))
}

/// Opens the game of the chosen version with an addon made of these sources, and waits until it closes.
pub fn start_client(root: &Path, name: &str, sources: &[PathBuf], arguments: Option<&str>) -> Result<bool> {
    let classpath = workspace_classpath(root)?;
    let target = target(root)?;
    let output = checks_dir(root)?.join(name);
    let classes = output.join("classes");
    if classes.exists() {
        fs::remove_dir_all(&classes)?;
    }
    fs::create_dir_all(&classes)?;

    let mut cmd_lines = vec![
        "--release".to_string(),
        target.java.to_string(),
        "-encoding".to_string(),
        "UTF-8".to_string(),
        "-cp".to_string(),
        classpath,
        "-d".to_string(),
        classes.to_string_lossy().to_string(),
    ];
    for s in sources {
        cmd_lines.push(s.to_string_lossy().to_string());
    }

    let compile_args = output.join("compile.args");
    let formatted_args: Vec<String> = cmd_lines
        .iter()
        .map(|item| format!("\"{}\"", item.replace('\\', "/")))
        .collect();
    fs::write(&compile_args, formatted_args.join("\n"))?;

    let javac = find_java_bin(root, "javac");
    let status = Command::new(&javac)
        .arg(format!("@{}", compile_args.display()))
        .current_dir(root)
        .status()?;
    if !status.success() {
        return Ok(false);
    }

    let mut hasher = Sha256::new();
    for s in sources {
        hasher.update(fs::read(s)?);
    }
    let digest = format!("{:x}", hasher.finalize());
    let short_hash = &digest[..12];

    let jar_path = output.join("fixture-client-dev.jar");
    let manifest = json!({
        "schemaVersion": 1,
        "id": format!("bbs_{}", name.to_lowercase()),
        "version": format!("1.0.0+{short_hash}"),
        "environment": "client",
        "entrypoints": { "bbs-client-addon": [name] },
        "depends": { "bbs": "*", "minecraft": target.minecraft }
    });

    let jar_file = fs::File::create(&jar_path)?;
    let mut zip = ZipWriter::new(jar_file);
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    let mut class_files = BTreeSet::new();
    for entry in WalkDir::new(&classes).into_iter().filter_map(|e| e.ok()) {
        if entry.file_type().is_file() {
            class_files.insert(entry.into_path());
        }
    }

    for file in class_files {
        let rel = normalize_slashes(file.strip_prefix(&classes)?);
        zip.start_file(rel, options)?;
        zip.write_all(&fs::read(&file)?)?;
    }
    zip.start_file("fabric.mod.json", options)?;
    zip.write_all(serde_json::to_string(&manifest)?.as_bytes())?;
    zip.finish()?;

    let existing_opts = env::var("JAVA_TOOL_OPTIONS").unwrap_or_default();
    let new_opts = format!(
        "{} -Dfabric.addMods={}",
        existing_opts,
        normalize_slashes(&jar_path)
    )
    .trim()
    .to_string();

    let gradlew = root.join(if cfg!(windows) {
        "gradlew.bat"
    } else {
        "gradlew"
    });
    let mut cmd = Command::new(&gradlew);
    cmd.args(["runClient", "--console=plain"])
        .arg(format!("-Pmc={}", target.version))
        .current_dir(root)
        .env("JAVA_TOOL_OPTIONS", new_opts);
    /* Each version has its own cache, as in buildAll: with the same one, a build clears the classes of the one before */
    cmd.arg("--project-cache-dir").arg(root.join(".gradle/targets").join(&target.version));
    if let Some(arguments) = arguments {
        cmd.arg(format!("--args={arguments}"));
    }
    Ok(cmd.status()?.success())
}

fn run_color_effects(root: &Path, gpu: bool) -> Result<u8> {
    let java = find_java_bin(root, "java");
    if !build_dir(root)?.join("classes/java/main").is_dir() {
        bail!("Run gradlew compileJava first.");
    }
    for check in [
        "tools/checks/ColorEffectsCheck.java",
        "tools/checks/ColorMaskCheck.java",
    ] {
        let status = Command::new(&java)
            .arg("-cp")
            .arg(build_dir(root)?.join("classes/java/main"))
            .arg(check)
            .current_dir(root)
            .status()?;
        if !status.success() {
            return Ok(1);
        }
    }
    if !gpu {
        return Ok(0);
    }

    let entries = libraries(root)?;
    let mut classpath = vec![
        build_dir(root)?.join("classes/java/main"),
        build_dir(root)?.join("classes/java/client"),
        build_dir(root)?.join("resources/main"),
    ];
    classpath.extend(entries);
    let classpath = classpath
        .iter()
        .map(|p| p.to_string_lossy().replace('\\', "/"))
        .collect::<Vec<_>>()
        .join(PATH_SEP);
    /* Longer than a command line can be on Windows */
    let args = checks_dir(root)?.join("color-effects.args");
    fs::write(&args, format!("-cp\n\"{classpath}\"\n"))?;

    /* The shaders are not the same in all the versions */
    let shaders = build_dir(root)?.join("resources/main/assets/bbs/shaders");

    for check in [
        "tools/checks/ColorEffectsShaderCheck.java",
        "tools/checks/GlowShaderCheck.java",
        "tools/checks/ColorMaskShaderCheck.java",
        "tools/checks/ColorLayersShaderCheck.java",
    ] {
        let status = Command::new(&java)
            .arg(format!("@{}", args.display()))
            .arg(format!("-Dbbs.shaders={}", shaders.display()))
            .args(["--enable-native-access=ALL-UNNAMED", check])
            .current_dir(root)
            .status()?;
        if !status.success() {
            return Ok(1);
        }
    }
    Ok(0)
}

fn run_shared_library(root: &Path) -> Result<u8> {
    let entries = libraries(root)?;
    let gson = entries
        .iter()
        .find(|p| {
            p.file_name()
                .and_then(|n| n.to_str())
                .map(|n| n.starts_with("gson-"))
                .unwrap_or(false)
        })
        .context("gson jar not found")?;

    let output = checks_dir(root)?.join("shared-library");
    fs::create_dir_all(&output)?;
    let source = root.join("src/main/java/mchorse/bbs_mod/storage");
    let mut files: Vec<PathBuf> = [
        "AtomicFiles",
        "LibraryDocuments",
        "LibraryPaths",
        "PreferenceStore",
    ]
    .iter()
    .map(|n| source.join(format!("{n}.java")))
    .collect();
    files.push(root.join("tools/checks/SharedLibraryCheck.java"));

    let javac = find_java_bin(root, "javac");
    let mut compile = Command::new(&javac);
    compile
        .args(["-encoding", "UTF-8", "-cp"])
        .arg(gson)
        .arg("-d")
        .arg(&output);
    for f in &files {
        compile.arg(f);
    }
    if !compile.status()?.success() {
        return Ok(1);
    }

    let java = find_java_bin(root, "java");
    let run_cp = format!("{}{PATH_SEP}{}", output.display(), gson.display());
    let status = Command::new(&java)
        .args(["-cp", &run_cp, "SharedLibraryCheck"])
        .status()?;
    Ok(if status.success() { 0 } else { 1 })
}
