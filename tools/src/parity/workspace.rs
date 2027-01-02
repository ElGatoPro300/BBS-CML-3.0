//! The compiled classes of one Minecraft version: the ones of the mod, and the ones of the game and its libraries.

use std::collections::{BTreeMap, HashMap, HashSet};
use std::fs::{self, File};
use std::io::Read;
use std::path::Path;
use std::sync::{Arc, Mutex};

use anyhow::{bail, Context, Result};
use rayon::prelude::*;
use walkdir::WalkDir;
use zip::ZipArchive;

use super::classfile::{self, Class, Member, Method};
use crate::classpath;

type Archive = Mutex<ZipArchive<File>>;

pub struct Version {
    pub name: String,
    pub own: BTreeMap<String, Arc<Class>>,
    archives: Vec<Archive>,
    index: HashMap<String, usize>,
    pictures: HashSet<String>,
    read: Mutex<HashMap<String, Option<Arc<Class>>>>,
}

impl Version {
    pub fn open(root: &Path, name: &str) -> Result<Version> {
        let build = root.join("build/targets").join(name);
        let mut files = Vec::new();
        for part in ["main", "client"] {
            let folder = build.join("classes/java").join(part);
            if !folder.is_dir() {
                bail!("Minecraft {name} is not built: ./gradlew buildAll (a build with -Pmc clears the classes of the one before)");
            }
            files.extend(
                WalkDir::new(folder)
                    .into_iter()
                    .filter_map(|e| e.ok())
                    .map(|e| e.into_path())
                    .filter(|p| p.extension().is_some_and(|e| e == "class")),
            );
        }
        let own = files
            .par_iter()
            .map(|file| {
                let class = classfile::read(&fs::read(file)?).with_context(|| format!("{}", file.display()))?;
                Ok((class.name.clone(), Arc::new(class)))
            })
            .collect::<Result<BTreeMap<_, _>>>()?;

        let mut archives = Vec::new();
        let mut index = HashMap::new();
        let mut pictures = HashSet::new();
        for library in classpath::libraries_of(root, name)? {
            if library.extension().is_none_or(|e| e != "jar") {
                continue;
            }
            let archive = ZipArchive::new(File::open(&library)?)?;
            for entry in archive.file_names() {
                if let Some(class) = entry.strip_suffix(".class") {
                    index.entry(class.to_string()).or_insert(archives.len());
                } else if entry.ends_with(".png") {
                    pictures.insert(entry.to_string());
                }
            }
            archives.push(Mutex::new(archive));
        }

        Ok(Version { name: name.to_string(), own, archives, index, pictures, read: Mutex::new(HashMap::new()) })
    }

    /// Whether the game, or something that it comes with, has this picture.
    pub fn has_picture(&self, path: &str) -> bool {
        self.pictures.contains(path)
    }

    pub fn class(&self, name: &str) -> Option<Arc<Class>> {
        if let Some(class) = self.own.get(name) {
            return Some(class.clone());
        }
        if let Some(known) = self.read.lock().unwrap().get(name) {
            return known.clone();
        }
        let class = self.index.get(name).and_then(|archive| {
            let mut archive = self.archives[*archive].lock().unwrap();
            let mut data = Vec::new();
            archive.by_name(&format!("{name}.class")).ok()?.read_to_end(&mut data).ok()?;
            classfile::read(&data).ok().map(Arc::new)
        });
        self.read.lock().unwrap().insert(name.to_string(), class.clone());
        class
    }

    /// The class, its parents and its interfaces, as far as they are known.
    pub fn lineage(&self, name: &str) -> Vec<Arc<Class>> {
        let mut found: Vec<Arc<Class>> = Vec::new();
        let mut waiting = vec![name.to_string()];
        while let Some(next) = waiting.pop() {
            if found.iter().any(|c| c.name == next) {
                continue;
            }
            if let Some(class) = self.class(&next) {
                waiting.extend(class.interfaces.iter().cloned());
                waiting.extend(class.parent.clone());
                found.push(class);
            }
        }
        found
    }

    /// Where a called method of the mod really is, going up through its parents.
    pub fn own_method(&self, to: &Member) -> Option<(Arc<Class>, usize)> {
        let mut name = to.owner.clone();
        while let Some(class) = self.own.get(&name) {
            if let Some(i) = class.methods.iter().position(|m| m.name == to.name && m.desc == to.desc) {
                return Some((class.clone(), i));
            }
            name = class.parent.clone()?;
        }
        None
    }
}

pub fn method_key(class: &Class, method: &Method) -> String {
    format!("{}.{}{}", class.name, method.name, method.desc)
}

/// The versions of this run: the one of --mc, or all the ones of gradle/minecraft-targets.json.
pub fn versions(root: &Path) -> Result<Vec<String>> {
    if let Some(version) = classpath::chosen() {
        return Ok(vec![version]);
    }
    let text = fs::read_to_string(root.join("gradle/minecraft-targets.json"))?;
    let targets: serde_json::Map<String, serde_json::Value> = serde_json::from_str(&text)?;
    Ok(targets.keys().cloned().collect())
}
