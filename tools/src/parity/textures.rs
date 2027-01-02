//! Looks for the pictures of the game that the mod asks for by their name: some move or go away in a later version, and then what uses
//! them is drawn with the picture of what is missing, with nothing in the log of the build.

use std::collections::BTreeSet;
use std::path::Path;

use anyhow::Result;
use walkdir::WalkDir;

use super::classfile::Op;
use super::workspace::Version;
use super::Finding;

const GAME: &str = "assets/minecraft/";

/// The game makes its atlases when it starts, so they are in no file.
fn is_picture(text: &str) -> bool {
    text.starts_with("textures/") && !text.starts_with("textures/atlas/") && text.ends_with(".png") && !text.contains('\u{1}')
}

/// The pictures of the mod, which have names like the ones of the game.
fn own(root: &Path) -> BTreeSet<String> {
    WalkDir::new(root.join("src"))
        .into_iter()
        .filter_map(|e| e.ok())
        .map(|e| e.path().to_string_lossy().replace('\\', "/"))
        .filter(|p| p.ends_with(".png"))
        .filter_map(|p| p.rfind("/textures/").map(|at| p[at + 1..].to_string()))
        .collect()
}

pub fn check(root: &Path, version: &Version) -> Result<Vec<Finding>> {
    let own = own(root);
    let mut found = Vec::new();
    for class in version.own.values() {
        for op in class.methods.iter().flat_map(|m| &m.ops) {
            let Op::Text(text) = op else { continue };
            let path = text.strip_prefix("minecraft:").unwrap_or(text);
            if is_picture(path) && !own.contains(path) && !version.has_picture(&format!("{GAME}{path}")) {
                found.push(Finding::new(&version.name, "texture-missing", class.name.clone(), format!("The game does not have {path}")));
            }
        }
    }
    Ok(found)
}
