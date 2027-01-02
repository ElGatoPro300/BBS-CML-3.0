mod actions_stuff;
mod build_addon_example;
mod checks;
mod classpath;
mod hooks;
mod lint;
mod neoforge_launch;
mod organize_imports;
mod organize_lang;
mod parity;
mod shaders;

use std::path::PathBuf;
use std::process::ExitCode;

use clap::{Parser, Subcommand};

#[derive(Parser)]
#[command(name = "bbs-tools", about = "BBS CML 3.0 developer tools (Rust experiment)")]
struct Cli {
    /// Override project root directory (auto-detected by default)
    #[arg(long, global = true)]
    root: Option<PathBuf>,

    /// Minecraft version of the checks, one of gradle/minecraft-targets.json (the one of gradle.properties by default)
    #[arg(long, global = true)]
    mc: Option<String>,

    #[command(subcommand)]
    command: Commands,
}

#[derive(Subcommand)]
enum Commands {
    /// Clean, format, and organize Java imports
    OrganizeImports {
        /// Optional Java files or directories to process (defaults to src/)
        targets: Vec<PathBuf>,
        /// Check files without modifying them
        #[arg(long)]
        dry_run: bool,
        /// Exit with code 1 if any file needs formatting (CI mode)
        #[arg(long)]
        check: bool,
        /// Print detailed status for all scanned files
        #[arg(short, long)]
        verbose: bool,
    },
    /// Sort, format, and verify parity of JSON translation files
    OrganizeLang {
        /// Optional JSON files or directories to process
        targets: Vec<PathBuf>,
        /// Check files without modifying them
        #[arg(long)]
        dry_run: bool,
        /// Exit with code 1 if any file is unformatted or unsorted
        #[arg(long)]
        check: bool,
        /// Check key parity across all language files against en_us.json
        #[arg(long)]
        parity: bool,
        /// Audit placeholders (%s, %d, {0}) and cross-check Java L10n.lang() keys
        #[arg(long)]
        audit: bool,
        /// Print status for all scanned files
        #[arg(short, long)]
        verbose: bool,
    },
    /// Run AST-based architectural & style linter (Domain/Adapter, LOC limits, static state)
    Lint {
        /// Optional Java files or directories to lint (defaults to src/)
        targets: Vec<PathBuf>,
        /// Fail (exit 1) on warnings as well as errors
        #[arg(long)]
        strict: bool,
        /// Only report critical errors (e.g. Domain/Adapter violations)
        #[arg(long)]
        errors_only: bool,
        /// Maximum number of findings to print (0 = unlimited)
        #[arg(long, default_value_t = 50)]
        limit: usize,
    },
    /// Validate GLSL shaders (#moj_import/#include, unused uniforms, <=30 uniform limit)
    CheckShaders {
        /// Fail (exit 1) on warnings as well as errors
        #[arg(long)]
        strict: bool,
    },
    /// Install a fast Git pre-commit hook for staged Java & translation files
    InstallHooks {
        /// Overwrite an existing unmanaged pre-commit hook
        #[arg(long)]
        force: bool,
    },
    /// Run a check script (replaces all tools/check_*.py)
    Check {
        /// Check name (e.g. formula, action_overlay, color_effects, shared_library) or --list
        name: Option<String>,
        /// List all available checks
        #[arg(long)]
        list: bool,
        /// Run all non-client checks in parallel
        #[arg(long)]
        all: bool,
        /// Max concurrent JVM workers for --all
        #[arg(short, long, default_value_t = 4)]
        jobs: usize,
        /// Run fixture checks inside Minecraft client (slow, opens game)
        #[arg(long)]
        client: bool,
        /// Run GPU shader checks (for color_effects)
        #[arg(long)]
        gpu: bool,
        /// Optional custom gameDir for --client
        #[arg(long)]
        game_dir: Option<PathBuf>,
    },
    /// Run a Java fixture directly by class name (replaces check_java_fixture.py)
    CheckFixture {
        /// Fixture class name (without .java)
        name: String,
        /// Launch in Minecraft client
        #[arg(long)]
        client: bool,
        /// Optional custom gameDir for --client
        #[arg(long)]
        game_dir: Option<PathBuf>,
    },
    /// Build the development addon example JAR (replaces build_addon_example.py)
    BuildAddonExample {
        /// Named BBS/Minecraft/Fabric compilation classpath
        #[arg(long)]
        classpath: Option<String>,
        /// Include in-game regression entrypoints
        #[arg(long)]
        verify: bool,
        /// Alternative output JAR path
        #[arg(long)]
        output: Option<PathBuf>,
    },
    /// Launch an installed Modrinth NeoForge profile offline (replaces neoforge_launch.py)
    NeoforgeLaunch {
        #[arg(long, default_value = "NeoForge 1.21.1")]
        profile: String,
        #[arg(long)]
        version: Option<String>,
        #[arg(long)]
        java: Option<String>,
    },
    /// Compare the Minecraft versions with each other (every built one, or the one of --mc)
    Parity {
        #[command(subcommand)]
        action: parity::ParityCmd,
    },
    /// Actions & Stuff pack tools (replaces import_actions_stuff.py & adapt_actions_stuff*.py)
    ActionsStuff {
        #[command(subcommand)]
        action: actions_stuff::ActionsStuffCmd,
    },
}

fn detect_project_root(override_root: Option<PathBuf>) -> anyhow::Result<PathBuf> {
    if let Some(root) = override_root {
        /* Not canonicalize: on Windows it gives a path that Java does not take */
        return Ok(std::path::absolute(&root).unwrap_or(root));
    }
    let cwd = std::env::current_dir()?;
    if cwd.join("src").is_dir() && cwd.join("tools").is_dir() {
        return Ok(cwd);
    }
    if let Some(parent) = cwd.parent() {
        if parent.join("src").is_dir() && parent.join("tools").is_dir() {
            return Ok(parent.to_path_buf());
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        for ancestor in exe.ancestors() {
            if ancestor.join("src").is_dir() && ancestor.join("tools").is_dir() {
                return Ok(ancestor.to_path_buf());
            }
        }
    }
    Ok(cwd)
}

fn main() -> ExitCode {
    let cli = Cli::parse();
    let root = match detect_project_root(cli.root) {
        Ok(r) => r,
        Err(e) => {
            eprintln!("[ERROR] Could not resolve project root: {e}");
            return ExitCode::FAILURE;
        }
    };

    classpath::choose_minecraft(cli.mc);

    let result = match cli.command {
        Commands::OrganizeImports {
            targets,
            dry_run,
            check,
            verbose,
        } => organize_imports::run(&root, &targets, dry_run, check, verbose),
        Commands::OrganizeLang {
            targets,
            dry_run,
            check,
            parity,
            audit,
            verbose,
        } => organize_lang::run(&root, &targets, dry_run, check, parity, audit, verbose),
        Commands::Lint {
            targets,
            strict,
            errors_only,
            limit,
        } => lint::run(&root, &targets, strict, errors_only, limit),
        Commands::CheckShaders { strict } => shaders::run(&root, strict),
        Commands::InstallHooks { force } => hooks::install(&root, force),
        Commands::Check {
            name,
            list,
            all,
            jobs,
            client,
            gpu,
            game_dir,
        } => checks::run(
            &root,
            name.as_deref(),
            list,
            all,
            jobs,
            client,
            gpu,
            game_dir.as_deref(),
        ),
        Commands::CheckFixture {
            name,
            client,
            game_dir,
        } => checks::run_fixture(&root, &name, client, game_dir.as_deref()),
        Commands::BuildAddonExample {
            classpath,
            verify,
            output,
        } => build_addon_example::run(&root, classpath.as_deref(), verify, output.as_deref()),
        Commands::NeoforgeLaunch {
            profile,
            version,
            java,
        } => neoforge_launch::run(&profile, version.as_deref(), java.as_deref()),
        Commands::Parity { action } => parity::run(&root, action),
        Commands::ActionsStuff { action } => actions_stuff::run(action),
    };

    match result {
        Ok(code) => ExitCode::from(code),
        Err(e) => {
            eprintln!("[ERROR] {e:#}");
            ExitCode::FAILURE
        }
    }
}
