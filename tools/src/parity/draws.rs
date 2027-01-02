//! Compares what each class does in a version with what it does in the reference one. Shared code is the same in both, so what is left is
//! the code of `src/versions`: the calls, the texts and the numbers that one version has and another does not.

use std::collections::{BTreeMap, BTreeSet};

use super::classfile::{Class, Op};
use super::workspace::Version;
use super::Finding;

/// Packages whose classes are another thing in each version on purpose.
const ADAPTERS: [&str; 2] = ["mchorse/bbs_mod/platform/", "mchorse/bbs_mod/mixin/"];
/// Compiler calls and plain values that say nothing of what a class does.
const PLAIN: [&str; 9] = ["<init>", "<clinit>", "values", "valueOf", "toString", "equals", "hashCode", "ordinal", "get"];

#[derive(Default)]
struct Shape {
    calls: BTreeSet<String>,
    state: BTreeSet<String>,
    texts: BTreeSet<String>,
    numbers: BTreeSet<String>,
}

fn outer(name: &str) -> &str {
    name.split('$').next().unwrap_or(name)
}

fn short(name: &str) -> &str {
    name.rsplit('/').next().unwrap_or(name)
}

fn add(shape: &mut Shape, class: &Class, other: &Version) {
    for op in class.methods.iter().flat_map(|m| &m.ops) {
        match op {
            Op::Call { to, .. } | Op::Lambda(to) => {
                let named = format!("{}.{}", short(&to.owner), to.name.trim_start_matches('_'));
                if short(&to.owner) == "GlState" || short(&to.owner) == "DrawLook" {
                    shape.state.insert(named);
                } else if to.owner.starts_with("mchorse/")
                    && outer(&to.owner) != outer(&class.name)
                    && !ADAPTERS.iter().any(|a| to.owner.starts_with(a))
                    && !PLAIN.contains(&to.name.as_str())
                    && !to.name.starts_with("lambda$")
                    && other.own.contains_key(&to.owner)
                {
                    shape.calls.insert(named);
                }
            }
            Op::Text(text) if !text.contains('\u{1}') && !text.trim().is_empty() => {
                shape.texts.insert(text.replace('\n', " "));
            }
            Op::Float(n) if n.abs() > 2.0 || n.fract() != 0.0 => {
                shape.numbers.insert(format!("{}", *n as f32));
            }
            _ => {}
        }
    }
}

fn shapes(version: &Version, other: &Version) -> BTreeMap<String, Shape> {
    let mut shapes: BTreeMap<String, Shape> = BTreeMap::new();
    for class in version.own.values().filter(|c| !c.name.starts_with("mchorse/bbs_mod/platform/")) {
        add(shapes.entry(outer(&class.name).to_string()).or_default(), class, other);
    }
    shapes
}

fn difference(what: &str, before: &BTreeSet<String>, after: &BTreeSet<String>, parts: &mut Vec<String>) {
    for (sign, from, to) in [("-", before, after), ("+", after, before)] {
        let only: Vec<&str> = from.difference(to).map(String::as_str).collect();
        if !only.is_empty() {
            parts.push(format!("{sign}{what}: {}", only.join(", ")));
        }
    }
}

/// Every method of the mod that something calls.
fn called(version: &Version) -> BTreeSet<String> {
    version
        .own
        .values()
        .flat_map(|c| c.methods.iter().map(move |m| (c, m)))
        .flat_map(|(c, m)| m.ops.iter().map(move |op| (c, m, op)))
        .filter_map(|(class, from, op)| match op {
            /* One that only calls another of its own name is not used for that */
            Op::Call { to, .. } | Op::Lambda(to) if to.owner.starts_with("mchorse/") && (from.name != to.name || class.name != to.owner) => {
                Some(format!("{}.{}", to.owner, to.name))
            }
            _ => None,
        })
        .collect()
}

/// What the reference one uses, and is here without anybody calling it: the sign of something that was lost on the way.
fn lost(reference: &Version, version: &Version, findings: &mut Vec<Finding>) {
    let before = called(reference);
    let after = called(version);
    for class in version.own.values().filter(|c| !c.name.starts_with("mchorse/bbs_mod/platform/") && !c.name.contains("/mixin/")) {
        let names: BTreeSet<&String> = class.methods.iter().filter(|m| !m.is_synthetic() && !m.name.starts_with('<')).map(|m| &m.name).collect();
        for name in names {
            let key = format!("{}.{name}", class.name);
            /* Who inherits it or calls it through a parent calls it by another owner */
            let elsewhere = || after.iter().any(|k| k.ends_with(&format!(".{name}")) && version.lineage(&class.name).iter().any(|c| k.starts_with(&format!("{}.", c.name))));
            if before.contains(&key) && !after.contains(&key) && !elsewhere() {
                findings.push(Finding::new(&version.name, "draws-lost", key, format!("{} calls it, and here nothing does", reference.name)));
            }
        }
    }
}

pub fn check(reference: &Version, version: &Version) -> Vec<Finding> {
    let before = shapes(reference, version);
    let after = shapes(version, reference);
    let mut findings = Vec::new();
    let mut say = |rule, place: &str, text| findings.push(Finding::new(&version.name, rule, place.to_string(), text));

    for name in before.keys().filter(|n| !after.contains_key(*n)) {
        say("draws-missing", name, format!("It is in {} and not here", reference.name));
    }
    for name in after.keys().filter(|n| !before.contains_key(*n)) {
        say("draws-new", name, format!("It is not in {}", reference.name));
    }
    for (name, old) in &before {
        let Some(new) = after.get(name) else { continue };
        let mut parts = Vec::new();
        difference("calls", &old.calls, &new.calls, &mut parts);
        difference("state", &old.state, &new.state, &mut parts);
        difference("texts", &old.texts, &new.texts, &mut parts);
        difference("numbers", &old.numbers, &new.numbers, &mut parts);
        if !parts.is_empty() {
            say("draws", name, parts.join(" | "));
        }
    }
    lost(reference, version, &mut findings);
    findings
}
