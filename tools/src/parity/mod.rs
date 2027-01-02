//! Compares the Minecraft versions that one branch builds, to find what only fails in some of them.

mod classfile;
mod draws;
mod images;
mod mixins;
mod reviewed;
mod state;
mod textures;
mod workspace;

use std::collections::BTreeMap;
use std::path::Path;

use anyhow::{bail, Result};
use clap::{Args, Subcommand};
use rayon::prelude::*;

use reviewed::Reviewed;
use workspace::Version;

/// The version that the others are compared with.
const REFERENCE: &str = "1.21.1";
/// The rules that only show what is different, and not what is wrong.
const QUIET: [&str; 2] = ["draws", "draws-new"];

#[derive(Subcommand)]
pub enum ParityCmd {
    /// Look for the place of every mixin in the compiled game of each version
    Mixins(Shown),
    /// Look for OpenGL from other threads, or behind the back of what the game remembers
    State(Shown),
    /// Compare what each class does in every version with what it does in 1.21.1
    Draws(Shown),
    /// Look for the pictures of the game that the mod asks for and a version does not have
    Textures(Shown),
    /// Open the same film in every version and compare its pictures (it opens the game)
    Images(images::Pictures),
}

#[derive(Args)]
pub struct Shown {
    /// Only the places that have this text
    #[arg(long)]
    only: Option<String>,
    /// Show the optional, the reviewed and the plain differences too
    #[arg(long)]
    all: bool,
    /// Write down that the findings of these places are right (with --reason), with commas between them
    #[arg(long, requires = "reason", value_delimiter = ',')]
    accept: Vec<String>,
    /// Why they are right
    #[arg(long)]
    reason: Option<String>,
}

/// Something that a tool found in one version.
#[derive(Clone, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub struct Finding {
    pub rule: &'static str,
    pub place: String,
    pub text: String,
    pub version: String,
}

impl Finding {
    pub fn new(version: &str, rule: &'static str, place: String, text: String) -> Finding {
        Finding { rule, place, text, version: version.to_string() }
    }
}

fn find(root: &Path, action: &ParityCmd, names: &[String]) -> Result<Vec<Finding>> {
    let reference = match action {
        ParityCmd::Draws(_) => Some(Version::open(root, REFERENCE)?),
        _ => None,
    };
    let found = names
        .par_iter()
        .filter(|name| reference.is_none() || *name != REFERENCE)
        .map(|name| {
            let version = Version::open(root, name)?;
            Ok(match action {
                ParityCmd::Mixins(_) => mixins::check(root, &version)?,
                ParityCmd::State(_) => state::check(&version),
                ParityCmd::Draws(_) => reference.as_ref().map(|r| draws::check(r, &version)).unwrap_or_default(),
                ParityCmd::Textures(_) => textures::check(root, &version)?,
                ParityCmd::Images(_) => Vec::new(),
            })
        })
        .collect::<Result<Vec<_>>>()?;
    let mut findings: Vec<Finding> = found.into_iter().flatten().collect();
    findings.sort();
    findings.dedup();
    Ok(findings)
}

pub fn run(root: &Path, action: ParityCmd) -> Result<u8> {
    let names = workspace::versions(root)?;
    if names.is_empty() {
        bail!("There is no version to look at");
    }
    if let ParityCmd::Images(job) = &action {
        return images::run(root, job, &names);
    }
    let (ParityCmd::Mixins(shown) | ParityCmd::State(shown) | ParityCmd::Draws(shown) | ParityCmd::Textures(shown)) = &action
    else {
        return Ok(0);
    };
    let findings = find(root, &action, &names)?;
    let mut reviewed = Reviewed::read(root)?;
    if !shown.accept.is_empty() {
        for place in &shown.accept {
            let count = reviewed.accept(&findings, place, shown.reason.as_deref().unwrap_or(""))?;
            println!("{count} findings of {place} are written down as reviewed.");
        }
        return reviewed.save().map(|()| 0);
    }

    /* The same finding in several versions is one line */
    let mut lines: BTreeMap<(&str, &str, &str), Vec<&str>> = BTreeMap::new();
    let mut hidden = 0;
    for f in &findings {
        if shown.only.as_ref().is_some_and(|only| !f.place.contains(only.as_str())) {
            continue;
        }
        /* How a class does its work is different in every version: it is for reading about one class, not for a list */
        let plain = shown.only.is_none() && QUIET.contains(&f.rule);
        if !shown.all && (f.rule == "mixin-optional" || plain || reviewed.has(f)) {
            hidden += 1;
            continue;
        }
        lines.entry((f.rule, &f.place, &f.text)).or_default().push(&f.version);
    }
    for ((rule, place, text), versions) in &lines {
        println!("[{rule}] {place} ({})\n    {text}", versions.join(", "));
    }
    println!("\n{} findings in {}. {hidden} optional, reviewed or plain differences are hidden (--all, or --only <class>).", lines.len(), names.join(", "));
    Ok(u8::from(!lines.is_empty()))
}
