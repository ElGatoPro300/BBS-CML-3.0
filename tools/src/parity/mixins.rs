//! Looks for the place of every mixin in the compiled game. What is not there closes the game when its class loads, or does nothing.

use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::path::Path;
use std::sync::Arc;

use anyhow::Result;
use rayon::prelude::*;

use super::classfile::{split_descriptor, Annotation, Class, Method, Op, Value, ABSTRACT, SYNTHETIC};
use super::workspace::Version;
use super::Finding;

const PRIVATE: u16 = 0x0002;
const INTERFACE_MIXINS: [&str; 2] = ["Accessor", "Invoker"];

const INJECTORS: [&str; 11] = [
    "Inject",
    "Redirect",
    "ModifyArg",
    "ModifyArgs",
    "ModifyVariable",
    "ModifyConstant",
    "ModifyExpressionValue",
    "ModifyReturnValue",
    "WrapOperation",
    "WrapMethod",
    "WrapWithCondition",
];

/// What a text like `Lnet/minecraft/Thing;name(I)V` asks for. What it does not say is taken as it comes.
struct Wanted {
    owner: Option<String>,
    name: String,
    desc: Option<String>,
}

impl Wanted {
    fn read(text: &str) -> Wanted {
        let text = text.replace(' ', "");
        let head = text.find(['(', ':']).unwrap_or(text.len());
        let (path, rest) = text.split_at(head);
        let desc = (!rest.is_empty()).then(|| rest.trim_start_matches(':').to_string());
        let (owner, name) = match path.rfind([';', '.']) {
            Some(i) => {
                let owner = &path[..i];
                let owner = if path[i..].starts_with(';') { owner.strip_prefix('L').unwrap_or(owner) } else { owner };
                (Some(owner.replace('.', "/")), &path[i + 1..])
            }
            None => (None, path),
        };
        Wanted { owner, name: name.to_string(), desc }
    }

    fn takes(&self, name: &str, desc: &str) -> bool {
        let named = match self.name.trim_end_matches('+').strip_suffix('*') {
            Some(start) => name.starts_with(start),
            None => self.name.is_empty() || self.name.trim_end_matches('+') == name,
        };
        named && self.desc.as_deref().is_none_or(|d| d == desc)
    }

    fn takes_member(&self, owner: &str, name: &str, desc: &str) -> bool {
        self.owner.as_deref().is_none_or(|o| o == owner) && self.takes(name, desc)
    }
}

struct Mixin<'a> {
    version: &'a Version,
    class: &'a Class,
    findings: Vec<Finding>,
}

impl Mixin<'_> {
    fn say(&mut self, rule: &'static str, place: &str, text: String) {
        let class = self.class.name.rsplit('/').next().unwrap_or("").to_string();
        let place = if place.is_empty() { class } else { format!("{class}.{place}") };
        self.findings.push(Finding::new(&self.version.name, rule, place, text));
    }

    fn targets(&mut self, note: &Annotation) -> Vec<Arc<Class>> {
        let mut names: Vec<String> = match note.get("value") {
            Some(Value::List(list)) => list
                .iter()
                .filter_map(|v| if let Value::Class(c) = v { Some(c.clone()) } else { None })
                .map(|c| c.trim_start_matches('L').trim_end_matches(';').to_string())
                .collect(),
            _ => Vec::new(),
        };
        names.extend(note.texts("targets").iter().map(|t| t.replace('.', "/")));

        let optional = self.class.notes.iter().any(|n| n.short() == "Pseudo");
        let mut found = Vec::new();
        for name in names {
            match self.version.class(&name) {
                Some(class) => found.push(class),
                None if optional => {}
                None => self.say("mixin-class", "", format!("{name} is not in this version")),
            }
        }
        found
    }

    fn accessor(&mut self, target: &Class, method: &Method, note: &Annotation) {
        let named = note.text("value").filter(|v| !v.is_empty());
        let (parameters, back) = split_descriptor(&method.desc);

        if note.short() == "Accessor" {
            let name = named.unwrap_or_else(|| property(&method.name));
            let kind = parameters.first().unwrap_or(&back);
            match target.fields.iter().find(|f| f.name == name) {
                None => self.say("mixin-accessor", &method.name, format!("{} has no field {name}", target.name)),
                Some(field) if field.desc != *kind => {
                    self.say("mixin-accessor", &method.name, format!("{name} is {} and not {kind}", field.desc))
                }
                Some(field) if (field.access & 0x0008 != 0) != method.is_static() => {
                    self.say("mixin-accessor", &method.name, format!("{name} and its accessor are not both static"))
                }
                _ => {}
            }
            return;
        }

        let name = named.unwrap_or_else(|| property(&method.name));
        let desc = if name == "<init>" { format!("({})V", parameters.concat()) } else { method.desc.clone() };
        match target.methods.iter().find(|m| m.name == name && m.desc == desc) {
            None => self.say("mixin-accessor", &method.name, format!("{} has no method {name}{desc}", target.name)),
            Some(found) if name != "<init>" && found.is_static() != method.is_static() => {
                self.say("mixin-accessor", &method.name, format!("{name} and its invoker are not both static"))
            }
            _ => {}
        }
    }

    fn inject(&mut self, target: &Class, method: &Method, note: &Annotation) {
        let optional = note.int("require") == Some(0);
        let missing = if optional { "mixin-optional" } else { "mixin-place" };
        let kind = note.short().to_string();

        for text in note.texts("method") {
            let wanted = Wanted::read(&text);
            let places: Vec<&Method> = target.methods.iter().filter(|m| wanted.takes(&m.name, &m.desc)).collect();
            /* A name without its parameters is the first of its methods, unless it ends in a star */
            let places = if wanted.desc.is_none() && !text.ends_with(['*', '+']) {
                if places.iter().filter(|m| !m.is_synthetic()).count() > 1 {
                    self.say("mixin-doubt", &method.name, format!("{} has {} methods called {text}", target.name, places.len()));
                }
                places.into_iter().take(1).collect()
            } else {
                places
            };
            let ats = note.notes("at");
            /* A pattern looks in the whole class, and is fine when it finds its point in one method */
            let pattern = text.ends_with(['*', '+']);
            let places: Vec<&Method> = if pattern {
                places.into_iter().filter(|m| ats.iter().all(|at| point(m, at).is_ok())).collect()
            } else {
                places
            };
            if places.is_empty() {
                self.say(missing, &method.name, format!("{} has no method {text} for it", target.name));
            }
            for place in places {
                if place.access & ABSTRACT != 0 {
                    self.say(missing, &method.name, format!("{text} has no code in {}", target.name));
                    continue;
                }
                if place.is_static() && !method.is_static() {
                    self.say("mixin-shape", &method.name, format!("{}{} is static, and this is not", place.name, place.desc));
                }
                if kind == "WrapMethod" {
                    self.same_shape(method, place, &split_descriptor(&place.desc).0);
                    continue;
                }
                if kind == "Inject" {
                    self.callback(method, place);
                }
                if kind == "ModifyReturnValue" && split_descriptor(&method.desc).1 != split_descriptor(&place.desc).1 {
                    self.say("mixin-shape", &method.name, format!("{text} gives back another type"));
                }
                for at in &ats {
                    match point(place, at) {
                        Ok(op) => self.operation(method, op, &kind),
                        Err(why) => self.say(missing, &method.name, format!("{}{} {why}", place.name, place.desc)),
                    }
                }
            }
        }
    }

    /// An injection takes only its callback, or every parameter of its method before it.
    fn callback(&mut self, method: &Method, place: &Method) {
        let (parameters, _) = split_descriptor(&method.desc);
        let (expected, back) = split_descriptor(&place.desc);
        let Some(at) = parameters.iter().position(|p| p.contains("/callback/CallbackInfo")) else {
            self.say("mixin-shape", &method.name, "It does not take a CallbackInfo".to_string());
            return;
        };
        if parameters[at].ends_with("Returnable;") != (back != "V") {
            self.say("mixin-shape", &method.name, format!("Its callback is not the one of {}{}", place.name, place.desc));
        }
        if at > 0 && !fits(method, &parameters[..at], &expected) {
            self.say("mixin-shape", &method.name, format!("Its parameters are not the ones of {}{}", place.name, place.desc));
        }
    }

    fn same_shape(&mut self, method: &Method, place: &Method, expected: &[String]) {
        let (parameters, back) = split_descriptor(&method.desc);
        let taken = parameters.iter().position(|p| p.ends_with("/Operation;")).unwrap_or(parameters.len());
        if !fits(method, &parameters[..taken], expected) || back != split_descriptor(&place.desc).1 {
            self.say("mixin-shape", &method.name, format!("It does not look like {}{}", place.name, place.desc));
        }
    }

    /// Whether the injection takes what the call that it changes has.
    fn operation(&mut self, method: &Method, op: Option<&Op>, kind: &str) {
        let Some(Op::Call { to, is_static, .. }) = op else { return };
        let (arguments, back) = split_descriptor(&to.desc);
        let (parameters, gives) = split_descriptor(&method.desc);
        let wrong = match kind {
            "WrapOperation" | "Redirect" => {
                let receiver = usize::from(!is_static);
                let taken = parameters.iter().position(|p| p.ends_with("/Operation;"));
                let mine = match taken {
                    Some(end) => &parameters[..end],
                    None => &parameters[..(arguments.len() + receiver).min(parameters.len())],
                };
                gives != back || mine.len() != arguments.len() + receiver || !fits_from(method, mine, &arguments, receiver)
            }
            "ModifyExpressionValue" => gives != back,
            "ModifyArg" => match argument_index(method) {
                Some(index) => arguments.get(index) != Some(&gives),
                None => !arguments.contains(&gives),
            },
            _ => false,
        };
        if wrong {
            self.say("mixin-shape", &method.name, format!("It does not fit {}{}", to.name, to.desc));
        }
    }

    fn check(&mut self, note: &Annotation) {
        let class = self.class;
        let targets = self.targets(note);
        for target in &targets {
            for method in &class.methods {
                for note in &method.notes {
                    let kind = note.short();
                    if INTERFACE_MIXINS.contains(&kind) {
                        self.accessor(target, method, note);
                    } else if INJECTORS.contains(&kind) {
                        self.inject(target, method, note);
                    } else if kind == "Shadow" || kind == "Overwrite" {
                        let name = method.name.strip_prefix("shadow$").unwrap_or(&method.name);
                        let mut names = note.texts("aliases");
                        names.push(name.to_string());
                        if !target.methods.iter().any(|m| names.contains(&m.name) && m.desc == method.desc) {
                            self.say("mixin-shadow", name, format!("{} has no {name}{}", target.name, method.desc));
                        }
                    }
                }
            }
            for field in &class.fields {
                for note in field.notes.iter().filter(|n| n.short() == "Shadow") {
                    let mut names = note.texts("aliases");
                    names.push(field.name.strip_prefix("shadow$").unwrap_or(&field.name).to_string());
                    if !target.fields.iter().any(|f| names.contains(&f.name) && f.desc == field.desc) {
                        self.say("mixin-shadow", &field.name, format!("{} has no {} {}", target.name, field.name, field.desc));
                    }
                }
            }
        }
        let interface = class.methods.iter().any(|m| m.notes.iter().any(|n| INTERFACE_MIXINS.contains(&n.short())));
        for method in &class.methods {
            if !interface && method.is_static() && method.access & (PRIVATE | SYNTHETIC) == 0 && method.name != "<clinit>" {
                self.say("mixin-static", &method.name, "A static method of a mixin has to be private".to_string());
            }
        }
    }
}

fn argument_index(method: &Method) -> Option<usize> {
    method.notes.iter().find(|n| n.short() == "ModifyArg")?.int("index").filter(|i| *i >= 0).map(|i| i as usize)
}

/// The instruction that an `@At` means in a method. It has none when the kind of point always exists or is not looked for.
fn point<'a>(place: &'a Method, at: &Annotation) -> std::result::Result<Option<&'a Op>, String> {
    let value = at.text("value").unwrap_or_default();
    let target = at.text("target").unwrap_or_default();
    let wanted = Wanted::read(&target);
    let made = target.rsplit(')').next().unwrap_or("").trim_start_matches('L').trim_end_matches(';').replace('.', "/");
    let found: Vec<&Op> = place
        .ops
        .iter()
        .filter(|op| match (value.as_str(), op) {
            ("INVOKE" | "INVOKE_ASSIGN", Op::Call { to, .. }) => wanted.takes_member(&to.owner, &to.name, &to.desc),
            ("FIELD", Op::Field { to, put, is_static }) => {
                let code = 178 + i64::from(*put) + if *is_static { 0 } else { 2 };
                wanted.takes_member(&to.owner, &to.name, &to.desc) && at.int("opcode").is_none_or(|o| o < 0 || o == code)
            }
            ("NEW", Op::New(name)) => *name == made,
            ("RETURN" | "TAIL", Op::Return) => true,
            _ => false,
        })
        .collect();
    if !["INVOKE", "INVOKE_ASSIGN", "FIELD", "NEW", "RETURN", "TAIL"].contains(&value.as_str()) {
        return Ok(None);
    }
    let ordinal = at.int("ordinal").filter(|o| *o >= 0).unwrap_or(0) as usize;
    match found.get(ordinal) {
        Some(op) => Ok(Some(op)),
        None => Err(format!("has {} of {value} {target}, and it wants number {}", found.len(), ordinal + 1)),
    }
}

/// The name of the member that an accessor means: `getThing`, `bbs$setThing` and `isThing` are `thing`.
fn property(name: &str) -> String {
    let name = name.rsplit('$').next().unwrap_or(name);
    for start in ["get", "set", "is", "invoke", "call", "create", "new"] {
        if let Some(rest) = name.strip_prefix(start) {
            let mut letters = rest.chars();
            match letters.next() {
                Some(first) if first.is_uppercase() => {
                    if rest.len() > 1 && rest.chars().all(|c| c.is_uppercase() || c == '_') {
                        return rest.to_string();
                    }
                    return first.to_lowercase().collect::<String>() + letters.as_str();
                }
                _ => {}
            }
        }
    }
    name.to_string()
}

fn fits(method: &Method, mine: &[String], theirs: &[String]) -> bool {
    mine.len() <= theirs.len() && (mine.len() == theirs.len() || method.parameters.iter().flatten().any(|n| n == "Local"))
        && fits_from(method, mine, theirs, 0)
}

/// Whether the types are the same. One with `@Coerce` can be another.
fn fits_from(method: &Method, mine: &[String], theirs: &[String], skip: usize) -> bool {
    mine.iter().skip(skip).zip(theirs).enumerate().all(|(i, (a, b))| {
        a == b || method.parameters.get(i + skip).is_some_and(|notes| notes.iter().any(|n| n == "Coerce"))
    })
}

/// The mixins that the files of the build say, with whether the mod has them.
fn listed(root: &Path, version: &str) -> Result<BTreeSet<String>> {
    let mut names = BTreeSet::new();
    for part in ["main", "client"] {
        let folder = root.join("build/targets").join(version).join("resources").join(part);
        for entry in fs::read_dir(folder)?.filter_map(|e| e.ok()) {
            if !entry.file_name().to_string_lossy().ends_with(".mixins.json") {
                continue;
            }
            let config: serde_json::Value = serde_json::from_str(&fs::read_to_string(entry.path())?)?;
            let package = config["package"].as_str().unwrap_or("").replace('.', "/");
            for side in ["mixins", "client", "server"] {
                for name in config[side].as_array().into_iter().flatten().filter_map(|n| n.as_str()) {
                    names.insert(format!("{package}/{}", name.replace('.', "/")));
                }
            }
        }
    }
    Ok(names)
}

pub fn check(root: &Path, version: &Version) -> Result<Vec<Finding>> {
    let listed = listed(root, &version.name)?;
    let noted: BTreeMap<&String, &Annotation> = version
        .own
        .values()
        .filter_map(|c| c.notes.iter().find(|n| n.short() == "Mixin").map(|n| (&c.name, n)))
        .collect();

    let mut findings = Vec::new();
    for name in listed.iter().filter(|n| !noted.contains_key(n)) {
        findings.push(Finding::new(&version.name, "mixin-list", name.clone(), "It is listed, and there is no such mixin".into()));
    }
    for name in noted.keys().filter(|n| !listed.contains(**n)) {
        findings.push(Finding::new(&version.name, "mixin-list", name.to_string(), "No file lists it, so it does nothing".into()));
    }

    /* One without anything inside was left for later, and what it did in the other versions is lost */
    for name in noted.keys() {
        let class = &version.own[*name];
        if class.fields.is_empty() && class.interfaces.is_empty() && class.methods.iter().all(|m| m.name.starts_with('<')) {
            findings.push(Finding::new(&version.name, "mixin-empty", name.to_string(), "It has nothing inside, so it does nothing".into()));
        }
    }

    findings.par_extend(noted.par_iter().flat_map(|(name, note)| {
        let mut mixin = Mixin { version, class: &version.own[*name], findings: Vec::new() };
        mixin.check(note);
        mixin.findings
    }));

    /* A mixin is not a class of the game: using one as if it was closes the game */
    for class in version.own.values() {
        for op in class.methods.iter().flat_map(|m| &m.ops) {
            let owner = match op {
                Op::Call { to, .. } | Op::Field { to, .. } | Op::Lambda(to) => &to.owner,
                Op::New(name) => name,
                _ => continue,
            };
            let used = noted.contains_key(owner) && *owner != class.name && !class.name.starts_with(&format!("{owner}$"));
            let accessor = || version.own[owner].methods.iter().any(|m| m.notes.iter().any(|n| INTERFACE_MIXINS.contains(&n.short())));
            if used && !accessor() {
                findings.push(Finding::new(&version.name, "mixin-used", class.name.clone(), format!("It uses the mixin {owner}")));
            }
        }
    }
    Ok(findings)
}
