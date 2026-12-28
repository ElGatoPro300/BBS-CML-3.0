mod actions_stuff;
mod build_addon_example;
mod checks;
mod classpath;
mod neoforge_launch;
mod organize_imports;
mod organize_lang;

use std::path::PathBuf;
use std::process::ExitCode;

use clap::{Parser, Subcommand};

#[derive(Parser)]
#[command(name = "bbs-tools", about = "BBS CML 3.0 developer tools (Rust experiment)")]
struct Cli {
    /// Override project root directory (auto-detected by default)
    #[arg(long, global = true)]
    root: Option<PathBuf>,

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
        /// Print status for all scanned files
        #[arg(short, long)]
        verbose: bool,
    },
    /// Run a check script (replaces all tools/check_*.py)
    Check {
        /// Check name (e.g. formula, action_overlay, color_effects, shared_library) or --list
        name: Option<String>,
        /// List all available checks
        #[arg(long)]
        list: bool,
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
    /// Actions & Stuff pack tools (replaces import_actions_stuff.py & adapt_actions_stuff*.py)
    ActionsStuff {
        #[command(subcommand)]
        action: actions_stuff::ActionsStuffCmd,
    },
}

fn detect_project_root(override_root: Option<PathBuf>) -> anyhow::Result<PathBuf> {
    if let Some(root) = override_root {
        return Ok(root.canonicalize().unwrap_or(root));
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
            verbose,
        } => organize_lang::run(&root, &targets, dry_run, check, parity, verbose),
        Commands::Check {
            name,
            list,
            client,
            gpu,
            game_dir,
        } => checks::run(&root, name.as_deref(), list, client, gpu, game_dir.as_deref()),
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
