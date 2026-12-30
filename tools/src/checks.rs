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
    find_java_bin, normalize_slashes, remap_classpath_entries, workspace_classpath, PATH_SEP,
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

        let mut classpath = vec![normalize_slashes(&root.join("build/classes/java/main"))];
        if client {
            classpath.push(normalize_slashes(&root.join("build/classes/java/client")));
        }
        classpath.extend(remap_classpath_entries(root)?.iter().map(|e| normalize_slashes(e)));

        let mut args = String::new();
        for option in jvm {
            args.push_str(option);
            args.push('\n');
        }
        args.push_str(&format!("-cp\n\"{}\"\n\"{java_rel}\"\n", classpath.join(PATH_SEP)));
        Ok(Some(args))
    }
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
    let java = find_java_bin("java");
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
                    .args(["-cp", "build/classes/java/main", check])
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
            let entries = remap_classpath_entries(root)?;
            let gson = entries
                .iter()
                .find(|p| {
                    p.file_name()
                        .and_then(|n| n.to_str())
                        .map(|n| n.starts_with("gson-"))
                        .unwrap_or(false)
                })
                .context("gson jar not found in remapClasspath.txt")?;
            let output = root.join("build/shared-library-check");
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
            let javac = find_java_bin("javac");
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
    let java = find_java_bin("java");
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
        let java = find_java_bin("java");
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

    let mod_manifest: serde_json::Value = serde_json::from_str(&fs::read_to_string(
        root.join("src/main/resources/fabric.mod.json"),
    )?)?;
    let java_release = mod_manifest["depends"]["java"]
        .as_str()
        .context("fabric.mod.json does not say its Java version")?
        .trim_start_matches(">=")
        .to_string();

    let output = root.join("build").join(name);
    let classes = output.join("classes");
    fs::create_dir_all(&classes)?;

    let checks_dir = root.join("tools/checks");
    let mut sources: Vec<PathBuf> = fs::read_dir(&checks_dir)?
        .filter_map(|e| e.ok())
        .map(|e| e.path())
        .filter(|p| {
            let fname = p.file_name().and_then(|n| n.to_str()).unwrap_or("");
            fname.ends_with(".java")
                && (fname.starts_with(name) || fname.starts_with("PovClientCheck"))
        })
        .collect();
    sources.sort();

    let mut cmd_lines = vec![
        "--release".to_string(),
        java_release,
        "-encoding".to_string(),
        "UTF-8".to_string(),
        "-cp".to_string(),
        classpath,
        "-d".to_string(),
        classes.to_string_lossy().to_string(),
    ];
    for s in &sources {
        cmd_lines.push(s.to_string_lossy().to_string());
    }

    let compile_args = output.join("compile.args");
    let formatted_args: Vec<String> = cmd_lines
        .iter()
        .map(|item| format!("\"{}\"", item.replace('\\', "/")))
        .collect();
    fs::write(&compile_args, formatted_args.join("\n"))?;

    let javac = find_java_bin("javac");
    let status = Command::new(&javac)
        .arg(format!("@{}", compile_args.display()))
        .current_dir(root)
        .status()?;
    if !status.success() {
        return Ok(1);
    }

    let mut hasher = Sha256::new();
    for s in &sources {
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
        "depends": { "bbs": "*", "minecraft": mod_manifest["depends"]["minecraft"] }
    });

    let jar_file = fs::File::create(&jar_path)?;
    let mut zip = ZipWriter::new(jar_file);
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

    let mut class_files = BTreeSet::new();
    for entry in WalkDir::new(&classes).into_iter().filter_map(|e| e.ok()) {
        if entry.file_type().is_file() {
            let fname = entry.file_name().to_str().unwrap_or("");
            if fname.ends_with(".class")
                && (fname.starts_with(name) || fname.starts_with("PovClientCheck"))
            {
                class_files.insert(entry.into_path());
            }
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
        .current_dir(root)
        .env("JAVA_TOOL_OPTIONS", new_opts);
    if let Some(gd) = game_dir {
        let resolved = gd.canonicalize().unwrap_or_else(|_| gd.to_path_buf());
        fs::create_dir_all(&resolved)?;
        cmd.arg(format!("--args=--gameDir '{}'", normalize_slashes(&resolved)));
    }
    let status = cmd.status()?;
    Ok(if status.success() { 0 } else { 1 })
}

fn run_color_effects(root: &Path, gpu: bool) -> Result<u8> {
    let java = find_java_bin("java");
    if !root.join("build/classes/java/main").is_dir() {
        bail!("Install JDK 21+ and run gradlew compileJava first.");
    }
    for check in [
        "tools/checks/ColorEffectsCheck.java",
        "tools/checks/ColorMaskCheck.java",
    ] {
        let status = Command::new(&java)
            .args(["-cp", "build/classes/java/main", check])
            .current_dir(root)
            .status()?;
        if !status.success() {
            return Ok(1);
        }
    }
    if !gpu {
        return Ok(0);
    }

    let entries = remap_classpath_entries(root)?;
    let libraries = ["lwjgl", "lwjgl-glfw", "lwjgl-opengl"];
    let system = if cfg!(windows) {
        "windows"
    } else if cfg!(target_os = "macos") {
        "macos"
    } else {
        "linux"
    };
    let arch = if cfg!(target_arch = "aarch64") {
        "-arm64"
    } else {
        ""
    };
    let classifier = format!("natives-{system}{arch}");

    let mut jars: Vec<PathBuf> = Vec::new();
    for jar in &entries {
        let fname = jar.file_name().and_then(|n| n.to_str()).unwrap_or("");
        if libraries
            .iter()
            .any(|lib| fname.starts_with(&format!("{lib}-3.")))
        {
            jars.push(jar.clone());
            if let Some(grandparent) = jar.parent().and_then(|p| p.parent()) {
                for entry in WalkDir::new(grandparent).into_iter().filter_map(|e| e.ok()) {
                    let n = entry.file_name().to_str().unwrap_or("");
                    if n.ends_with(&format!("-{classifier}.jar")) {
                        jars.push(entry.into_path());
                    }
                }
            }
        }
    }
    if jars.len() != 6 {
        bail!("Expected three LWJGL libraries and their matching cached natives; run gradlew runClient first.");
    }

    let jars_cp = jars
        .iter()
        .map(|p| p.to_string_lossy().to_string())
        .collect::<Vec<_>>()
        .join(PATH_SEP);

    for check in [
        "tools/checks/ColorEffectsShaderCheck.java",
        "tools/checks/GlowShaderCheck.java",
    ] {
        let status = Command::new(&java)
            .args(["--enable-native-access=ALL-UNNAMED", "-cp", &jars_cp, check])
            .current_dir(root)
            .status()?;
        if !status.success() {
            return Ok(1);
        }
    }

    let mut mask_cp = vec![
        root.join("build/classes/java/main"),
        root.join("build/classes/java/client"),
        root.join("src/main/resources"),
    ];
    mask_cp.extend(jars);
    for entry in &entries {
        let fname = entry.file_name().and_then(|n| n.to_str()).unwrap_or("");
        if ["glsl-transformer-", "antlr4-runtime-", "joml-"]
            .iter()
            .any(|k| fname.contains(k))
        {
            mask_cp.push(entry.clone());
        }
    }
    let mask_cp_str = mask_cp
        .iter()
        .map(|p| p.to_string_lossy().to_string())
        .collect::<Vec<_>>()
        .join(PATH_SEP);

    for check in [
        "tools/checks/ColorMaskShaderCheck.java",
        "tools/checks/ColorLayersShaderCheck.java",
    ] {
        let status = Command::new(&java)
            .args([
                "--enable-native-access=ALL-UNNAMED",
                "-cp",
                &mask_cp_str,
                check,
            ])
            .current_dir(root)
            .status()?;
        if !status.success() {
            return Ok(1);
        }
    }
    Ok(0)
}

fn run_shared_library(root: &Path) -> Result<u8> {
    let entries = remap_classpath_entries(root)?;
    let gson = entries
        .iter()
        .find(|p| {
            p.file_name()
                .and_then(|n| n.to_str())
                .map(|n| n.starts_with("gson-"))
                .unwrap_or(false)
        })
        .context("gson jar not found in remapClasspath.txt")?;

    let output = root.join("build/shared-library-check");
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

    let javac = find_java_bin("javac");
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

    let java = find_java_bin("java");
    let run_cp = format!("{}{PATH_SEP}{}", output.display(), gson.display());
    let status = Command::new(&java)
        .args(["-cp", &run_cp, "SharedLibraryCheck"])
        .status()?;
    Ok(if status.success() { 0 } else { 1 })
}
