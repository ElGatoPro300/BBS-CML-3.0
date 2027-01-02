//! The findings that somebody already looked at, with the reason why they are right. They come back when what was found changes.

use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};

use anyhow::{bail, Context, Result};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};

use super::Finding;

#[derive(Serialize, Deserialize, Clone)]
struct Entry {
    reason: String,
    /// What was found when it was reviewed
    seen: Vec<String>,
}

/// By the rule and the place of the finding.
pub struct Reviewed {
    file: PathBuf,
    entries: BTreeMap<String, Entry>,
}

fn key(finding: &Finding) -> String {
    format!("{} {}", finding.rule, finding.place)
}

fn mark(finding: &Finding) -> String {
    format!("{:x}", Sha256::digest(finding.text.as_bytes()))[..12].to_string()
}

impl Reviewed {
    pub fn read(root: &Path) -> Result<Reviewed> {
        let file = root.join("tools/parity/reviewed.json");
        let entries = match fs::read_to_string(&file) {
            Ok(text) => serde_json::from_str(&text).with_context(|| format!("{}", file.display()))?,
            Err(_) => BTreeMap::new(),
        };
        Ok(Reviewed { file, entries })
    }

    pub fn has(&self, finding: &Finding) -> bool {
        self.entries.get(&key(finding)).is_some_and(|e| e.seen.contains(&mark(finding)))
    }

    /// Writes down the findings of a place, a whole one or the end of it.
    pub fn accept(&mut self, findings: &[Finding], place: &str, reason: &str) -> Result<usize> {
        if reason.trim().is_empty() {
            bail!("A reviewed finding needs its --reason");
        }
        let mut count = 0;
        for finding in findings.iter().filter(|f| f.place == place || f.place.ends_with(&format!("/{place}"))) {
            let entry = self
                .entries
                .entry(key(finding))
                .or_insert_with(|| Entry { reason: String::new(), seen: Vec::new() });
            entry.reason = reason.to_string();
            let mark = mark(finding);
            if !entry.seen.contains(&mark) {
                entry.seen.push(mark);
                entry.seen.sort();
            }
            count += 1;
        }
        if count == 0 {
            bail!("There is no finding in {place}");
        }
        Ok(count)
    }

    pub fn save(&self) -> Result<()> {
        fs::create_dir_all(self.file.parent().context("No folder")?)?;
        fs::write(&self.file, serde_json::to_string_pretty(&self.entries)? + "\n")?;
        Ok(())
    }
}
