use std::fs;
use std::path::Path;

use anyhow::{bail, Result};

const PRE_COMMIT_SCRIPT: &str = r#"#!/bin/sh
# Managed by bbs-tools install-hooks — fast staged-only checks (< 100 ms)

ROOT="$(git rev-parse --show-toplevel)"
if [ -x "$ROOT/tools/target/release/bbs-tools.exe" ]; then
    TOOLS="$ROOT/tools/target/release/bbs-tools.exe"
elif [ -x "$ROOT/tools/target/release/bbs-tools" ]; then
    TOOLS="$ROOT/tools/target/release/bbs-tools"
else
    echo "[bbs-tools] Binary not built yet. Run: cargo build --release --manifest-path tools/Cargo.toml"
    exit 0
fi

STAGED_JAVA=$(git diff --cached --name-only --diff-filter=ACMR -- 'src/*.java' 'src/**/*.java')
if [ -n "$STAGED_JAVA" ]; then
    # shellcheck disable=SC2086
    "$TOOLS" organize-imports --check $STAGED_JAVA || exit 1
    # shellcheck disable=SC2086
    "$TOOLS" lint --errors-only $STAGED_JAVA || exit 1
fi

STAGED_LANG=$(git diff --cached --name-only --diff-filter=ACMR -- 'src/**/assets/strings/*.json' 'src/**/assets/bbs/lang/*.json')
if [ -n "$STAGED_LANG" ]; then
    "$TOOLS" organize-lang --check --parity --audit || exit 1
fi

exit 0
"#;

pub fn install(root: &Path, force: bool) -> Result<u8> {
    let hooks_dir = root.join(".git/hooks");
    if !hooks_dir.is_dir() {
        bail!(".git/hooks directory not found at {}", hooks_dir.display());
    }
    let hook_path = hooks_dir.join("pre-commit");
    if hook_path.exists() && !force {
        let existing = fs::read_to_string(&hook_path).unwrap_or_default();
        if !existing.contains("Managed by bbs-tools install-hooks") {
            bail!(
                "Existing pre-commit hook found at {}. Re-run with --force to overwrite.",
                hook_path.display()
            );
        }
    }

    fs::write(&hook_path, PRE_COMMIT_SCRIPT)?;

    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        let mut perms = fs::metadata(&hook_path)?.permissions();
        perms.set_mode(0o755);
        fs::set_permissions(&hook_path, perms)?;
    }

    println!("Installed pre-commit hook at {}", hook_path.display());
    Ok(0)
}
