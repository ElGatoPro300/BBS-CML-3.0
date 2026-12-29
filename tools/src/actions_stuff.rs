use std::collections::{BTreeMap, BTreeSet, HashMap, HashSet};
use std::fs;
use std::path::{Path, PathBuf};

use anyhow::{bail, Context, Result};
use chrono::Local;
use clap::Subcommand;
use regex::{Captures, Regex};
use serde_json::{json, Map, Value};
use sha2::{Digest, Sha256};

#[derive(Subcommand)]
pub enum ActionsStuffCmd {
    /// Build a private Steve experiment from a locally supplied resource pack
    Import {
        pack: PathBuf,
        library: PathBuf,
        #[arg(long)]
        base: PathBuf,
        #[arg(long, default_value = "steve_as112_experimental")]
        name: String,
        #[arg(long)]
        legacy: Option<PathBuf>,
        #[arg(long)]
        skin: Option<PathBuf>,
    },
    /// Adapt a private, previously imported player model to BBS controller playback
    Adapt {
        model: PathBuf,
        #[arg(long)]
        output: Option<PathBuf>,
    },
    /// Stage a private player preset with ordered Molang channels and attachment controllers
    Parity {
        model: PathBuf,
        pack: PathBuf,
        output: PathBuf,
    },
}

pub fn run(cmd: ActionsStuffCmd) -> Result<u8> {
    match cmd {
        ActionsStuffCmd::Import {
            pack,
            library,
            base,
            name,
            legacy,
            skin,
        } => {
            let (dest, report) = import_build(
                &pack,
                &library,
                &base,
                &name,
                legacy.as_deref(),
                skin.as_deref(),
            )?;
            println!("Created {}", dest.display());
            println!(
                "Imported player aliases: {}",
                report["imported_player_aliases"]
            );
            println!(
                "Legacy fallback animations: {}",
                report["legacy_fallbacks"].as_array().map(|a| a.len()).unwrap_or(0)
            );
            println!(
                "Compatibility details: {}",
                dest.join("source/import-report.json").display()
            );
            Ok(0)
        }
        ActionsStuffCmd::Adapt { model, output } => {
            let target = output.as_deref().unwrap_or(&model);
            let report = adapt_model(&model, target)?;
            println!(
                "{}",
                serde_json::to_string(&json!({
                    "controller_count": report["controller_count"],
                    "state_count": report["state_count"],
                    "clip_aliases": report["clip_aliases"],
                }))?
            );
            Ok(0)
        }
        ActionsStuffCmd::Parity {
            model,
            pack,
            output,
        } => {
            let report = stage_parity(&model, &pack, &output)?;
            println!(
                "{}",
                serde_json::to_string(&json!({
                    "animations": report["animation_names"].as_object().map(|m| m.len()).unwrap_or(0),
                    "attachments": report["attachments"],
                }))?
            );
            Ok(0)
        }
    }
}

fn read_json_bom(path: &Path) -> Result<Value> {
    let raw = fs::read_to_string(path)
        .with_context(|| format!("Failed to read {}", path.display()))?;
    let trimmed = raw.strip_prefix('\u{feff}').unwrap_or(&raw);
    Ok(serde_json::from_str(trimmed)?)
}

fn expand_scientific(num_str: &str) -> String {
    if let Ok(v) = num_str.parse::<f64>() {
        let s = format!("{v:.15}");
        let trimmed = s.trim_end_matches('0').trim_end_matches('.');
        if trimmed == "-0" || trimmed.is_empty() {
            "0".to_string()
        } else {
            trimmed.to_string()
        }
    } else {
        num_str.to_string()
    }
}

fn write_json(path: &Path, value: &Value) -> Result<()> {
    let text = serde_json::to_string_pretty(value)?;
    let sci_re = Regex::new(r#""(?:\\.|[^"\\])*"|(-?\d+(?:\.\d+)?[eE][+-]?\d+)"#)?;
    let replaced = sci_re.replace_all(&text, |caps: &Captures| {
        if let Some(m) = caps.get(1) {
            expand_scientific(m.as_str())
        } else {
            caps[0].to_string()
        }
    });
    fs::write(path, format!("{replaced}\n"))?;
    Ok(())
}

fn adapt_expression(value: &Value) -> Value {
    let Some(s) = value.as_str() else {
        return value.clone();
    };
    let quote_re = Regex::new(r#"("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')"#).unwrap();
    let gs_re = Regex::new(r"(?i)\b(?:q|query)\.ground_speed\b").unwrap();
    let pos_re = Regex::new(r"(?i)\b(?:q|query)\.position\(\s*([012])\s*\)").unwrap();

    let mut out = String::with_capacity(s.len());
    let mut last = 0;
    for m in quote_re.find_iter(s) {
        let chunk = &s[last..m.start()];
        let c1 = gs_re.replace_all(chunk, "query.ground_speed_mps");
        let c2 = pos_re.replace_all(&c1, |caps: &Captures| {
            let axis = match &caps[1] {
                "0" => "x",
                "1" => "y",
                _ => "z",
            };
            format!("query.position_{axis}")
        });
        out.push_str(&c2);
        out.push_str(m.as_str());
        last = m.end();
    }
    let tail = &s[last..];
    let c1 = gs_re.replace_all(tail, "query.ground_speed_mps");
    let c2 = pos_re.replace_all(&c1, |caps: &Captures| {
        let axis = match &caps[1] {
            "0" => "x",
            "1" => "y",
            _ => "z",
        };
        format!("query.position_{axis}")
    });
    out.push_str(&c2);
    Value::String(out)
}

fn documents(path: &Path) -> Result<Vec<Value>> {
    let raw = fs::read(path).with_context(|| format!("Failed to read {}", path.display()))?;
    let needle = br#"{"format_version""#;
    let mut pos = 0;
    let mut result = Vec::new();
    while let Some(rel) = raw[pos..].windows(needle.len()).position(|w| w == needle) {
        let start = pos + rel;
        let text = String::from_utf8_lossy(&raw[start..]);
        let mut de = serde_json::Deserializer::from_str(&text).into_iter::<Value>();
        if let Some(Ok(val)) = de.next() {
            let consumed = de.byte_offset();
            result.push(val);
            pos = start + consumed.max(1);
        } else {
            pos = start + needle.len();
        }
    }
    Ok(result)
}

fn vector(value: &Value) -> Result<Vec<Value>> {
    if let Some(obj) = value.as_object() {
        let inner = obj
            .get("post")
            .or_else(|| obj.get("vector"))
            .or_else(|| obj.get("pre"))
            .cloned()
            .unwrap_or(json!(0));
        return vector(&inner);
    }
    if let Some(arr) = value.as_array() {
        if arr.len() != 3 {
            bail!("Animation vector must have three components");
        }
        return Ok(arr.clone());
    }
    Ok(vec![value.clone(), value.clone(), value.clone()])
}

fn channel(value: &Value) -> Result<Vec<Value>> {
    if let Some(obj) = value.as_object() {
        if obj.contains_key("vector") || obj.contains_key("post") || obj.contains_key("pre") {
            let mut frame = vec![json!(0), json!("linear")];
            frame.extend(vector(value)?);
            return Ok(vec![Value::Array(frame)]);
        }
        let mut pairs: Vec<(f64, &Value)> = obj
            .iter()
            .filter_map(|(k, v)| k.parse::<f64>().ok().map(|t| (t, v)))
            .collect();
        pairs.sort_by(|a, b| a.0.total_cmp(&b.0));

        let mut frames = Vec::new();
        for (time, entry) in pairs {
            let mut interp = "linear".to_string();
            if let Some(eobj) = entry.as_object() {
                if let Some(lm) = eobj.get("lerp_mode").and_then(|v| v.as_str()) {
                    interp = lm.to_string();
                }
                if let (Some(pre), Some(post)) = (eobj.get("pre"), eobj.get("post")) {
                    if pre != post && time > 0.0 {
                        let mut f = vec![json!((time - 0.00001_f64).max(0.0)), json!(interp)];
                        f.extend(vector(pre)?);
                        frames.push(Value::Array(f));
                    }
                }
            }
            let mut f = vec![json!(time), json!(interp)];
            f.extend(vector(entry)?);
            frames.push(Value::Array(f));
        }
        return Ok(frames);
    }

    let mut frame = vec![json!(0), json!("linear")];
    frame.extend(vector(value)?);
    Ok(vec![Value::Array(frame)])
}

fn bone_map(name: &str) -> &str {
    match name {
        "root" => "anchor_low",
        "waist" => "low_body",
        "body" => "body",
        "head" => "head",
        "rightarm" => "right_arm",
        "leftarm" => "left_arm",
        "rightleg" => "right_leg",
        "leftleg" => "left_leg",
        "rightitem" => "right_arm_item",
        "leftitem" => "left_arm_item",
        other => other,
    }
}

fn convert(animation: &Value, available: &HashSet<String>) -> Result<(Value, Vec<String>)> {
    let mut groups = Map::new();
    let mut unmapped = Vec::new();
    let bones = animation.get("bones").and_then(|v| v.as_object());

    if let Some(bones_map) = bones {
        for (name, transform) in bones_map {
            let original = name.strip_prefix("egjh9").unwrap_or(name);
            if original != name && bones_map.contains_key(original) {
                continue;
            }
            let dest = bone_map(original);
            if !available.contains(dest) {
                unmapped.push(name.clone());
                continue;
            }
            let mut bone_out = Map::new();
            if let Some(tobj) = transform.as_object() {
                for (src_k, dst_k) in [
                    ("position", "translate"),
                    ("rotation", "rotate"),
                    ("scale", "scale"),
                ] {
                    if let Some(v) = tobj.get(src_k) {
                        let mut frames = channel(v)?;
                        for f in &mut frames {
                            if let Some(arr) = f.as_array_mut() {
                                for item in arr.iter_mut().skip(2) {
                                    *item = adapt_expression(item);
                                }
                            }
                        }
                        bone_out.insert(dst_k.to_string(), Value::Array(frames));
                    }
                }
                if let Some(rel) = tobj.get("relative_to") {
                    bone_out.insert("relative_to".to_string(), rel.clone());
                }
            }
            groups.insert(dest.to_string(), Value::Object(bone_out));
        }
    }

    let length = animation
        .get("animation_length")
        .and_then(|v| v.as_f64())
        .unwrap_or(0.0);
    let mut last = 0.0_f64;
    for g in groups.values() {
        if let Some(gobj) = g.as_object() {
            for frames in gobj.values() {
                if let Some(arr) = frames.as_array() {
                    for f in arr {
                        if let Some(t) = f.as_array().and_then(|a| a.first()).and_then(|v| v.as_f64())
                        {
                            if t > last {
                                last = t;
                            }
                        }
                    }
                }
            }
        }
    }
    let fallback = if last == 0.0 { 1.0 } else { 0.0 };
    let duration = length.max(last).max(fallback);
    Ok((json!({ "duration": duration, "groups": groups }), unmapped))
}

fn import_build(
    pack: &Path,
    library: &Path,
    base: &Path,
    name: &str,
    legacy: Option<&Path>,
    skin: Option<&Path>,
) -> Result<(PathBuf, Value)> {
    let archive = pack.join("__brarchive");
    let mut animations: HashMap<String, Value> = HashMap::new();
    for doc in documents(&archive.join("animations.brarchive"))? {
        if let Some(obj) = doc.get("animations").and_then(|v| v.as_object()) {
            for (k, v) in obj {
                animations.insert(k.clone(), v.clone());
            }
        }
    }
    let mut controllers: HashMap<String, Value> = HashMap::new();
    for doc in documents(&archive.join("animation_controllers.brarchive"))? {
        if let Some(obj) = doc.get("animation_controllers").and_then(|v| v.as_object()) {
            for (k, v) in obj {
                controllers.insert(k.clone(), v.clone());
            }
        }
    }
    let player = documents(&archive.join("entity.brarchive"))?
        .into_iter()
        .find_map(|doc| {
            let desc = doc.get("minecraft:client_entity")?.get("description")?;
            if desc.get("identifier")?.as_str()? == "minecraft:player" {
                Some(desc.clone())
            } else {
                None
            }
        })
        .context("minecraft:player entity not found in entity.brarchive")?;

    let aliases = player["animations"]
        .as_object()
        .context("player.animations missing")?;
    let players_dir = library.join("assets/models/player");
    let destination = players_dir.join(name);
    if destination.exists() {
        bail!("Refusing to overwrite an existing model: {}", destination.display());
    }

    let base_files: Vec<PathBuf> = fs::read_dir(base)?
        .filter_map(|e| e.ok())
        .map(|e| e.path())
        .filter(|p| {
            p.file_name()
                .and_then(|n| n.to_str())
                .map(|n| n.ends_with(".bbs.json"))
                .unwrap_or(false)
        })
        .collect();
    if base_files.len() != 1 {
        bail!("Base model must contain exactly one BBS geometry file");
    }

    let mut model = read_json_bom(&base_files[0])?;
    let mut config = read_json_bom(&base.join("config.json"))?;
    let available: HashSet<String> = model["model"]["groups"]
        .as_object()
        .map(|m| m.keys().cloned().collect())
        .unwrap_or_default();

    let var_re = Regex::new(r"\b(?:v|variable)\.[a-zA-Z0-9_]+")?;
    let q_re = Regex::new(r"\b(?:q|query)\.[a-zA-Z0-9_]+")?;

    let mut imported = Map::new();
    let mut audit = Vec::new();
    let mut unique_sources = HashSet::new();

    for (alias, id_val) in aliases {
        let Some(identifier) = id_val.as_str() else {
            continue;
        };
        let Some(original) = animations.get(identifier) else {
            continue;
        };
        let (converted, unmapped) = convert(original, &available)?;
        let key = format!("as112/{alias}");
        let mapped_bones: Vec<String> = converted["groups"]
            .as_object()
            .map(|m| m.keys().cloned().collect())
            .unwrap_or_default();
        let exprs = serde_json::to_string(original)?;
        let script_vars: BTreeSet<String> = var_re
            .find_iter(&exprs)
            .map(|m| m.as_str().to_string())
            .collect();
        let queries: BTreeSet<String> = q_re
            .find_iter(&exprs)
            .map(|m| m.as_str().to_string())
            .collect();
        let runtime_meta: Vec<String> = original
            .as_object()
            .map(|m| {
                m.keys()
                    .filter(|k| !matches!(k.as_str(), "bones" | "animation_length" | "loop"))
                    .cloned()
                    .collect()
            })
            .unwrap_or_default();

        imported.insert(key.clone(), converted);
        unique_sources.insert(identifier.to_string());
        audit.push(json!({
            "name": key,
            "source": identifier,
            "unmapped_bones": unmapped,
            "mapped_bones": mapped_bones,
            "script_variables": script_vars.into_iter().collect::<Vec<_>>(),
            "queries": queries.into_iter().collect::<Vec<_>>(),
            "runtime_metadata": runtime_meta,
        }));
    }

    let mut legacy_names = Vec::new();
    if let Some(leg_dir) = legacy {
        let legacy_files: Vec<PathBuf> = fs::read_dir(leg_dir)?
            .filter_map(|e| e.ok())
            .map(|e| e.path())
            .filter(|p| {
                p.file_name()
                    .and_then(|n| n.to_str())
                    .map(|n| n.ends_with(".bbs.json"))
                    .unwrap_or(false)
            })
            .collect();
        if legacy_files.len() == 1 {
            let old = read_json_bom(&legacy_files[0])?;
            if let Some(old_anims) = old.get("animations").and_then(|v| v.as_object()) {
                for (k, v) in old_anims {
                    imported.insert(format!("legacy/{k}"), v.clone());
                    legacy_names.push(k.clone());
                }
            }
        }
    }

    model["animations"] = Value::Object(imported.clone());
    config["procedural"] = json!(false);
    config["texture"] = json!(format!("assets:models/player/{name}/steve.png"));
    if let Some(cobj) = config.as_object_mut() {
        cobj.remove("animations");
        cobj.remove("sneaking_pose");
    }

    let mut actions = Map::new();
    for (alias, id_val) in aliases {
        let key = format!("as112/{alias}");
        if imported.contains_key(&key) {
            let is_loop = id_val
                .as_str()
                .and_then(|id| animations.get(id))
                .and_then(|a| a.get("loop"))
                .and_then(|v| v.as_bool())
                == Some(true);
            actions.insert(
                key.clone(),
                json!({"name": key, "loop": is_loop, "smooth": true, "fade": 4, "fade_out": 4}),
            );
        }
    }
    for role in &legacy_names {
        actions.insert(
            role.clone(),
            json!({"name": format!("legacy/{role}"), "fade": 4, "smooth": true}),
        );
    }

    let defaults = [
        ("idle", "bob"),
        ("running", "walk"),
        ("sprinting", "move"),
        ("crouching", "snevrd"),
        ("crouching_idle", "qfzlng"),
        ("dying", "kuewhd"),
        ("swipe", "attack"),
        ("toot_horn", "tooting_goat_horn"),
    ];
    for (role, alias) in defaults {
        let key = format!("as112/{alias}");
        if imported.contains_key(&key) {
            let mut obj = json!({"name": key, "fade": 4, "fade_out": 4, "smooth": true});
            if matches!(role, "crouching_idle" | "dying") {
                obj["loop"] = json!(false);
            }
            actions.insert(role.to_string(), obj);
        }
    }
    for role in ["running", "sprinting", "crouching"] {
        if let Some(a) = actions.get_mut(role) {
            a["sync_group"] = json!("locomotion");
        }
    }
    for role in [
        "swipe",
        "consume",
        "drink",
        "shoot",
        "bow",
        "crossbow_charge",
        "crossbow_hold",
        "blocking",
        "toot_horn",
    ] {
        if let Some(a) = actions.get_mut(role) {
            a["bones"] = json!("right_arm,left_arm");
        }
    }
    config["actions"] = Value::Object(actions);

    fs::create_dir_all(&destination)?;
    write_json(&destination.join("model.bbs.json"), &model)?;
    write_json(&destination.join("config.json"), &config)?;
    fs::copy(
        skin.unwrap_or(&base.join("steve.png")),
        destination.join("steve.png"),
    )?;

    let source_dir = destination.join("source");
    fs::create_dir_all(&source_dir)?;
    write_json(&source_dir.join("player.json"), &player)?;

    let mut used_anims = Map::new();
    let mut used_ctrls = Map::new();
    for id_val in aliases.values() {
        if let Some(id) = id_val.as_str() {
            if let Some(v) = animations.get(id) {
                used_anims.insert(id.to_string(), v.clone());
            }
            if let Some(v) = controllers.get(id) {
                used_ctrls.insert(id.to_string(), v.clone());
            }
        }
    }
    write_json(&source_dir.join("animations.json"), &Value::Object(used_anims))?;
    write_json(
        &source_dir.join("controllers.json"),
        &Value::Object(used_ctrls),
    )?;
    write_json(
        &source_dir.join("manifest.json"),
        &read_json_bom(&pack.join("manifest.json"))?,
    )?;

    let sha = format!(
        "{:x}",
        Sha256::digest(fs::read(archive.join("animations.brarchive"))?)
    );
    let defaults_map: Map<String, Value> = defaults
        .iter()
        .map(|(k, v)| (k.to_string(), json!(v)))
        .collect();
    let report = json!({
        "pack": pack.to_string_lossy(),
        "sha256": sha,
        "imported_player_aliases": audit.len(),
        "unique_player_animations": unique_sources.len(),
        "legacy_fallbacks": legacy_names,
        "default_mappings": defaults_map,
        "limitations": [
            "Bedrock controller scripts, events, anim_time_update and blend_weight are preserved but not executed by BBS.",
            "Pack-specific script variables and unsupported queries require manual adaptation.",
            "Only bones present on the supplied Steve rig are retargeted; accessory and first-person rigs may differ.",
            "Discontinuous pre/post keyframes use a 0.00001 second boundary approximation."
        ],
        "animations": audit,
    });
    write_json(&source_dir.join("import-report.json"), &report)?;
    Ok((destination, report))
}

const ROLES: &[(&str, &str)] = &[
    ("idle", "bob"),
    ("running", "walk"),
    ("sprinting", "move"),
    ("crouching", "snevrd"),
    ("crouching_idle", "qfzlng"),
    ("dying", "kuewhd"),
    ("falling", "fall"),
    ("swipe", "attack"),
    ("jump", "jump"),
    ("jump_alt", "jump"),
    ("hurt", "hurt"),
    ("land", "legacy/land"),
    ("consume", "eat"),
    ("drink", "ygsrfx"),
    ("shoot", "rjnuku"),
    ("bow", "rjnuku"),
    ("crossbow_charge", "mhyyzj"),
    ("crossbow_hold", "hfnozn"),
    ("throw_spear", "mlndpo"),
    ("spyglass", "ofpzzq"),
    ("toot_horn", "tooting_goat_horn"),
    ("brush", "brush"),
    ("swimming", "swim"),
    ("swimming_idle", "swim"),
    ("crawling", "qgafwd"),
    ("flying", "fly"),
    ("flying_idle", "fly"),
    ("elytra", "ekwgfb"),
    ("riding", "legacy/riding_idle"),
    ("riding_idle", "legacy/riding_idle"),
    ("sleeping", "sleeping"),
    ("riptide", "bbs_riptide"),
    ("blocking", "oghagy"),
    ("base_pre", ""),
    ("base_post", ""),
    ("bundle", "holding"),
    ("spear_charge", "holding"),
    ("stab", "bbs_stab"),
];

const ONCE_ROLES: &[&str] = &["dying", "swipe", "jump", "jump_alt", "hurt", "land", "stab"];
const ARM_ROLES: &[&str] = &[
    "swipe",
    "shoot",
    "consume",
    "drink",
    "bow",
    "crossbow_charge",
    "crossbow_hold",
    "throw_spear",
    "spyglass",
    "toot_horn",
    "brush",
    "blocking",
    "bundle",
    "spear_charge",
    "stab",
];

fn adapt_model(model_folder: &Path, output: &Path) -> Result<Value> {
    let source = model_folder.join("source");
    let mut player = read_json_bom(&source.join("player.json"))?;
    let controllers = read_json_bom(&source.join("controllers.json"))?;
    let native = read_json_bom(&source.join("animations.json"))?;
    let mut model = read_json_bom(&model_folder.join("model.bbs.json"))?;
    let mut config = read_json_bom(&model_folder.join("config.json"))?;

    let animations = model["animations"]
        .as_object_mut()
        .context("model.animations missing")?;
    animations.insert(
        "as112/sleeping".into(),
        json!({"duration": 1, "groups": {"anchor_low": {"rotate": [[0, "linear", -90, 0, 0]]}}}),
    );
    animations.insert(
        "as112/look_at_target_ui".into(),
        json!({"duration": 1, "groups": {"head": {"rotate": [[0, "linear", "query.head_pitch", "query.head_yaw", 0]]}}}),
    );
    animations.insert(
        "as112/tmxius".into(),
        json!({"duration": 1, "groups": {
            "right_arm": {"rotate": [[0, "linear", -35, 0, -10]]},
            "left_arm": {"rotate": [[0, "linear", -35, 0, 10]]}
        }}),
    );
    animations.insert(
        "as112/bbs_riptide".into(),
        json!({"duration": 1, "groups": {"anchor_low": {"rotate": [[0, "linear", -90, 0, "query.anim_time*720"]]}}}),
    );
    animations.insert(
        "as112/bbs_stab".into(),
        json!({"duration": 0.4, "groups": {
            "right_arm": {
                "rotate": [[0, "linear", 0, 0, 0], [0.1, "linear", 85, -10, 0], [0.25, "linear", 70, -10, 0], [0.4, "linear", 0, 0, 0]],
                "translate": [[0, "linear", 0, 0, 0], [0.1, "linear", 0, 0, -4], [0.4, "linear", 0, 0, 0]]
            }
        }}),
    );

    let player_scripts = player["scripts"].clone();
    let aliases = player["animations"]
        .as_object_mut()
        .context("player.animations missing")?;
    aliases.insert("bbs_riptide".into(), json!("bbs.riptide"));
    aliases.insert("bbs_stab".into(), json!("bbs.stab"));

    let mut clips = Map::new();
    for (alias, id_val) in aliases.iter() {
        let name = format!("as112/{alias}");
        let Some(anim) = animations.get(&name) else {
            continue;
        };
        let original = id_val
            .as_str()
            .and_then(|id| native.get(id))
            .and_then(|v| v.as_object());
        let mut clip = Map::new();
        clip.insert("name".into(), json!(name));
        clip.insert("duration".into(), anim["duration"].clone());
        let is_loop = original
            .and_then(|o| o.get("loop"))
            .and_then(|v| v.as_bool())
            == Some(true);
        let is_hold = original
            .and_then(|o| o.get("loop"))
            .and_then(|v| v.as_str())
            == Some("hold_on_last_frame")
            || original.is_none();
        clip.insert("loop".into(), json!(is_loop));
        clip.insert("hold".into(), json!(is_hold));
        if let Some(orig) = original {
            for k in ["anim_time_update", "blend_weight", "timeline"] {
                if let Some(v) = orig.get(k) {
                    clip.insert(k.into(), v.clone());
                }
            }
        }
        clips.insert(alias.clone(), Value::Object(clip));
    }
    if let Some(c) = clips.get_mut("bbs_riptide") {
        c["loop"] = json!(true);
        c["hold"] = json!(false);
    }
    if let Some(c) = clips.get_mut("bbs_stab") {
        c["hold"] = json!(false);
    }

    let mut profile = json!({
        "format": 1,
        "aliases": aliases.clone(),
        "scripts": player_scripts,
        "controllers": controllers,
        "clips": clips,
        "native_events": [],
        "direct_roles": ["bundle"],
        "pack_settings": {"oreville_ans:pntihm": "default", "oreville_ans:fyumxp": "default"},
    });

    if let Some(blink_id) = aliases.get("blink").and_then(|v| v.as_str()) {
        profile["controllers"][blink_id] =
            json!({"initial_state": "default", "states": {"default": {}}});
    }
    let native_roots = profile["scripts"]["animate"].clone();
    profile["scripts"]["animate"] = json!(["bbs.player.pose"]);
    profile["controllers"]["bbs.player.pose"] = json!({
        "initial_state": "default",
        "states": {
            "default": {"animations": native_roots, "blend_transition": 0.2,
                "transitions": [{"riptide": "q.is_using_riptide"}, {"creative": "q.is_creative_flying"}]},
            "creative": {"animations": ["fly", "look_at_target"], "blend_transition": 0.2,
                "transitions": [{"riptide": "q.is_using_riptide"}, {"default": "!q.is_creative_flying"}]},
            "riptide": {"animations": ["bbs_riptide"], "blend_transition": 0.2,
                "transitions": [{"default": "!q.is_using_riptide"}]}
        }
    });

    let mut role_defaults = Map::new();
    for (role, alias) in ROLES {
        if alias.is_empty() {
            config["actions"][*role] = json!({"name": ""});
            role_defaults.insert((*role).to_string(), config["actions"][*role].clone());
            continue;
        }
        let name = if alias.starts_with("legacy/") {
            (*alias).to_string()
        } else {
            format!("as112/{alias}")
        };
        if !animations.contains_key(&name) {
            bail!("Missing animation for {role}: {alias}");
        }
        let mut action = json!({
            "name": name,
            "loop": !ONCE_ROLES.contains(role),
            "speed": 1,
            "fade": 4,
            "fade_out": 4,
            "smooth": true,
            "interruptible": true,
            "priority": -1,
        });
        if matches!(*role, "running" | "sprinting" | "crouching") {
            action["sync_group"] = json!("locomotion");
        }
        if ARM_ROLES.contains(role) {
            action["bones"] = json!("right_arm,left_arm");
        }
        config["actions"][*role] = action.clone();
        role_defaults.insert((*role).to_string(), action);
    }

    profile["native_events"] = json!([
        config["actions"]["swipe"]["name"].clone(),
        config["actions"]["jump"]["name"].clone(),
        config["actions"]["jump_alt"]["name"].clone(),
    ]);
    profile["role_defaults"] = Value::Object(role_defaults);
    config["controller"] = json!("controllers.bbs.json");

    let ctrl_count = profile["controllers"].as_object().map(|m| m.len()).unwrap_or(0);
    let state_count: usize = profile["controllers"]
        .as_object()
        .map(|m| {
            m.values()
                .map(|c| c["states"].as_object().map(|s| s.len()).unwrap_or(0))
                .sum()
        })
        .unwrap_or(0);
    let clip_aliases = profile["clips"].as_object().map(|m| m.len()).unwrap_or(0);
    let roles_obj: Map<String, Value> = ROLES
        .iter()
        .map(|(k, v)| ((*k).to_string(), json!(v)))
        .collect();

    let report = json!({
        "controller_count": ctrl_count,
        "state_count": state_count,
        "clip_aliases": clip_aliases,
        "bbs_roles": roles_obj,
        "vanilla_adaptations": ["sleeping", "look_at_target_ui", "tmxius"],
        "bbs_fallbacks": {
            "land": "legacy/land",
            "riding": "legacy/riding_idle",
            "riding_idle": "legacy/riding_idle",
            "bundle": "holding pose through the BBS item action pipeline",
            "spear_charge": "holding pose for direct previews; native controller during play",
            "stab": "BBS arm thrust for the version-specific stabbing event",
            "riptide": "BBS spin pose for a state without a directly named source clip"
        },
        "omitted": ["blink: normal Steve has no facial bones", "sound effects", "particle effects"],
        "query_approximations": [
            "Recorded actors without health channels use 20 health while alive.",
            "Camera distance and cape queries use neutral third-person defaults.",
            "The gliding speed factor uses the Java player's velocity coefficient.",
            "Uninitialized variables in legacy fallback clips keep their original zero default.",
            "Bedrock pack settings use the normal Steve preset; unused custom settings are enabled.",
            "Kinetic spear cooldowns and fishing-rod animation frame are unavailable in this game version.",
            "Accessory and first-person bones absent from the original rig are not fabricated."
        ]
    });

    fs::create_dir_all(output)?;
    let same_dir = output.canonicalize().ok() == model_folder.canonicalize().ok();
    if same_dir {
        let stamp = Local::now().format("%Y%m%d-%H%M%S-%6f").to_string();
        let backup = model_folder
            .join("source")
            .join(format!("before-controllers-{stamp}"));
        fs::create_dir_all(&backup)?;
        for name in [
            "model.bbs.json",
            "config.json",
            "controllers.bbs.json",
            "controller-adaptation-report.json",
        ] {
            let src = model_folder.join(name);
            if src.exists() {
                fs::copy(&src, backup.join(name))?;
            }
        }
    }

    for (name, val) in [
        ("controllers.bbs.json", &profile),
        ("model.bbs.json", &model),
        ("controller-adaptation-report.json", &report),
        ("config.json", &config),
    ] {
        let tmp = output.join(format!("{name}.bbs-controller.tmp"));
        write_json(&tmp, val)?;
        fs::rename(&tmp, output.join(name))?;
    }

    Ok(report)
}

const KNOWN: &[(&str, &str)] = &[
    ("bob", "idle/breathe"),
    ("walk", "locomotion/walk"),
    ("move", "locomotion/run"),
    ("snevrd", "locomotion/crouch_walk"),
    ("qfzlng", "locomotion/crouch_idle"),
    ("rjnuku", "bow/aim"),
    ("mhyyzj", "crossbow/aim"),
    ("hfnozn", "crossbow/charge"),
    ("oghagy", "shield/block"),
    ("holding", "items/hold"),
    ("eat", "items/eat"),
    ("ygsrfx", "items/drink"),
    ("attack", "combat/attack"),
    ("jump", "locomotion/jump"),
    ("hurt", "combat/hurt"),
    ("fall", "locomotion/fall"),
    ("fly", "locomotion/fly"),
    ("swim", "locomotion/swim"),
    ("kuewhd", "combat/death"),
    ("ekwgfb", "locomotion/glide"),
    ("mlndpo", "trident/throw"),
    ("ofpzzq", "items/spyglass"),
    ("qgafwd", "locomotion/crawl"),
];

fn anim_category(animation: &Value) -> &'static str {
    let Some(bones) = animation.get("groups").and_then(|v| v.as_object()) else {
        return "logic/events";
    };
    if bones.is_empty() {
        return "logic/events";
    }
    if bones.keys().any(|k| k.contains("leg")) {
        return "locomotion/pose";
    }
    if bones.keys().any(|k| k.contains("arm")) {
        return "upper_body/pose";
    }
    if bones.contains_key("head") {
        return "head/pose";
    }
    "body/pose"
}

fn action_hints(profile: &Value) -> HashMap<String, String> {
    let terms = [
        ("crossbow", "crossbow"),
        ("bow", "bow"),
        ("shield", "shield"),
        ("trident", "trident"),
        ("spyglass", "spyglass"),
        ("goat_horn", "horn"),
        ("brush", "brush"),
        ("fishing_rod", "fishing"),
        ("is_swimming", "swim"),
        ("is_gliding", "glide"),
        ("is_sleeping", "sleep"),
        ("is_riding", "riding"),
        ("is_sneaking", "crouch"),
        ("is_sprinting", "run"),
    ];
    let term_res: Vec<(Regex, &str)> = terms
        .iter()
        .map(|(w, c)| (Regex::new(&format!(r"\b{w}\b")).unwrap(), *c))
        .collect();
    let var_ref_re = Regex::new(r"\b(?:v|variable)\.([a-z0-9_]+)").unwrap();
    let assign_re = Regex::new(r"\b(?:v|variable)\.([a-z0-9_]+)\s*=([^;]+);").unwrap();

    let mut variables: HashMap<String, HashSet<String>> = HashMap::new();
    let tags = |text: &str, vars: &HashMap<String, HashSet<String>>| -> HashSet<String> {
        let mut res = HashSet::new();
        for (re, cat) in &term_res {
            if re.is_match(text) {
                res.insert((*cat).to_string());
            }
        }
        for cap in var_ref_re.captures_iter(text) {
            if let Some(vs) = vars.get(&cap[1]) {
                res.extend(vs.iter().cloned());
            }
        }
        res
    };

    let scripts = serde_json::to_string(&profile["scripts"]).unwrap_or_default();
    for _ in 0..3 {
        for cap in assign_re.captures_iter(&scripts) {
            let vals = tags(&cap[2], &variables);
            if vals.len() == 1 {
                variables.insert(cap[1].to_string(), vals);
            }
        }
    }

    let mut hints: HashMap<String, HashSet<String>> = HashMap::new();
    if let Some(ctrls) = profile["controllers"].as_object() {
        for ctrl in ctrls.values() {
            let ctrl_tags = tags(&serde_json::to_string(ctrl).unwrap_or_default(), &variables);
            let mut incoming: HashMap<String, HashSet<String>> = HashMap::new();
            if let Some(states) = ctrl["states"].as_object() {
                for state in states.values() {
                    if let Some(trans) = state.get("transitions").and_then(|v| v.as_array()) {
                        for t in trans {
                            if let Some(tobj) = t.as_object() {
                                for (target, expr) in tobj {
                                    incoming
                                        .entry(target.clone())
                                        .or_default()
                                        .extend(tags(expr.as_str().unwrap_or(""), &variables));
                                }
                            }
                        }
                    }
                }
                for (name, state) in states {
                    let vals = incoming
                        .get(name)
                        .filter(|s| !s.is_empty())
                        .unwrap_or(&ctrl_tags);
                    if vals.len() != 1 {
                        continue;
                    }
                    if let Some(layers) = state.get("animations").and_then(|v| v.as_array()) {
                        for layer in layers {
                            let layer_aliases: Vec<&str> = if let Some(s) = layer.as_str() {
                                vec![s]
                            } else if let Some(obj) = layer.as_object() {
                                obj.keys().map(|s| s.as_str()).collect()
                            } else {
                                Vec::new()
                            };
                            for alias in layer_aliases {
                                if let Some(clip_name) =
                                    profile["clips"][alias]["name"].as_str()
                                {
                                    hints
                                        .entry(clip_name.to_string())
                                        .or_default()
                                        .extend(vals.iter().cloned());
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    hints
        .into_iter()
        .filter(|(_, s)| s.len() == 1)
        .map(|(k, s)| (k, s.into_iter().next().unwrap()))
        .collect()
}

fn naming(model: &Value, hints: &HashMap<String, String>) -> Result<BTreeMap<String, String>> {
    let mut mapping = BTreeMap::new();
    let mut used = HashSet::new();
    let mut counters: HashMap<String, usize> = HashMap::new();
    let six_lower = Regex::new(r"^[a-z]{6}$")?;
    let slug_re = Regex::new(r"[^a-z0-9_/]+")?;
    let known_map: HashMap<&str, &str> = KNOWN.iter().copied().collect();

    let mut sorted_anims: Vec<(&String, &Value)> = model["animations"]
        .as_object()
        .context("model.animations missing")?
        .iter()
        .collect();
    sorted_anims.sort_by_key(|(k, _)| *k);

    for (old, animation) in sorted_anims {
        let alias = old.strip_prefix("as112/").unwrap_or(old);
        let new = if let Some(leg) = old.strip_prefix("legacy/") {
            format!("legacy/{}", slug_re.replace_all(&leg.to_lowercase(), "_"))
        } else if let Some(k) = known_map.get(alias) {
            format!("as112/{k}")
        } else if !six_lower.is_match(alias) {
            format!("as112/{}", slug_re.replace_all(&alias.to_lowercase(), "_"))
        } else {
            let group = match hints.get(old) {
                Some(h) => format!("{h}/pose"),
                None => anim_category(animation).to_string(),
            };
            let c = counters.entry(group.clone()).or_insert(0);
            *c += 1;
            format!("as112/{group}_{:03}", *c)
        };
        if !used.insert(new.clone()) {
            bail!("Duplicate descriptive animation name: {new}");
        }
        mapping.insert(old.clone(), new);
    }
    Ok(mapping)
}

fn rename_layers(values: &Value, aliases: &HashMap<String, String>) -> Value {
    let Some(arr) = values.as_array() else {
        return json!([]);
    };
    let out: Vec<Value> = arr
        .iter()
        .map(|v| {
            if let Some(s) = v.as_str() {
                json!(aliases.get(s).map(|x| x.as_str()).unwrap_or(s))
            } else if let Some(obj) = v.as_object() {
                let mut m = Map::new();
                for (k, expr) in obj {
                    let nk = aliases.get(k).cloned().unwrap_or_else(|| k.clone());
                    m.insert(nk, expr.clone());
                }
                Value::Object(m)
            } else {
                v.clone()
            }
        })
        .collect();
    Value::Array(out)
}

fn rename_profile(profile: &mut Value, mapping: &BTreeMap<String, String>) -> Map<String, Value> {
    let mut aliases: HashMap<String, String> = HashMap::new();
    if let Some(clips) = profile["clips"].as_object() {
        for (k, clip) in clips {
            if let Some(cname) = clip["name"].as_str() {
                if let Some(mapped) = mapping.get(cname) {
                    aliases.insert(
                        k.clone(),
                        mapped.strip_prefix("as112/").unwrap_or(mapped).to_string(),
                    );
                }
            }
        }
    }

    let mut controllers: HashMap<String, String> = HashMap::new();
    if let Some(ctrls) = profile["controllers"].as_object() {
        for (idx, (old, ctrl)) in ctrls.iter().enumerate() {
            let mut counts: HashMap<String, usize> = HashMap::new();
            if let Some(states) = ctrl["states"].as_object() {
                for state in states.values() {
                    if let Some(arr) = state.get("animations").and_then(|v| v.as_array()) {
                        for val in arr {
                            let keys: Vec<&str> = if let Some(s) = val.as_str() {
                                vec![s]
                            } else if let Some(obj) = val.as_object() {
                                obj.keys().map(|s| s.as_str()).collect()
                            } else {
                                Vec::new()
                            };
                            for key in keys {
                                if let Some(al) = aliases.get(key) {
                                    let grp = al.split('/').next().unwrap_or("state").to_string();
                                    *counts.entry(grp).or_insert(0) += 1;
                                }
                            }
                        }
                    }
                }
            }
            let group = counts
                .into_iter()
                .max_by_key(|(_, c)| *c)
                .map(|(g, _)| g)
                .unwrap_or_else(|| "state".to_string());
            controllers.insert(
                old.clone(),
                format!("controller.player.{group}.{:03}", idx + 1),
            );
        }
    }

    if let Some(pa) = profile["aliases"].as_object() {
        for (k, id_val) in pa {
            if let Some(id) = id_val.as_str() {
                if let Some(new_c) = controllers.get(id) {
                    aliases.insert(
                        k.clone(),
                        new_c.strip_prefix("controller.").unwrap_or(new_c).to_string(),
                    );
                }
            }
        }
    }

    let mut new_aliases = Map::new();
    if let Some(pa) = profile["aliases"].as_object() {
        for (k, v) in pa {
            let nk = aliases.get(k).cloned().unwrap_or_else(|| k.clone());
            let nv = v
                .as_str()
                .and_then(|s| controllers.get(s))
                .map(|s| json!(s))
                .unwrap_or_else(|| v.clone());
            new_aliases.insert(nk, nv);
        }
    }
    profile["aliases"] = Value::Object(new_aliases);
    for (k, v) in &controllers {
        aliases.insert(k.clone(), v.clone());
    }

    profile["scripts"]["animate"] = rename_layers(&profile["scripts"]["animate"], &aliases);

    let mut new_clips = Map::new();
    if let Some(clips) = profile["clips"].as_object() {
        for (k, v) in clips {
            let nk = aliases.get(k).cloned().unwrap_or_else(|| k.clone());
            let mut nv = v.clone();
            if let Some(old_name) = v["name"].as_str() {
                if let Some(mapped) = mapping.get(old_name) {
                    nv["name"] = json!(mapped);
                }
            }
            new_clips.insert(nk, nv);
        }
    }
    profile["clips"] = Value::Object(new_clips);

    let six_lower = Regex::new(r"^[a-z]{6}$").unwrap();
    let mut updated = Map::new();
    if let Some(ctrls) = profile["controllers"].as_object() {
        for (old, ctrl) in ctrls {
            let mut ctrl_clone = ctrl.clone();
            if let Some(states) = ctrl["states"].as_object() {
                let mut names: HashMap<String, String> = HashMap::new();
                for (i, sname) in states.keys().enumerate() {
                    let mapped = if six_lower.is_match(sname) {
                        format!("phase_{:02}", i + 1)
                    } else {
                        sname.clone()
                    };
                    names.insert(sname.clone(), mapped);
                }
                let mut new_states = Map::new();
                for (sname, state) in states {
                    let mut st = state.clone();
                    st["animations"] = rename_layers(
                        state.get("animations").unwrap_or(&json!([])),
                        &aliases,
                    );
                    if let Some(trans) = state.get("transitions").and_then(|v| v.as_array()) {
                        let nt: Vec<Value> = trans
                            .iter()
                            .map(|t| {
                                let mut m = Map::new();
                                if let Some(tobj) = t.as_object() {
                                    for (tk, tv) in tobj {
                                        let ntk = names.get(tk).cloned().unwrap_or_else(|| tk.clone());
                                        m.insert(ntk, tv.clone());
                                    }
                                }
                                Value::Object(m)
                            })
                            .collect();
                        st["transitions"] = Value::Array(nt);
                    }
                    let ns = names.get(sname).cloned().unwrap_or_else(|| sname.clone());
                    new_states.insert(ns, st);
                }
                ctrl_clone["states"] = Value::Object(new_states);
                let init = ctrl
                    .get("initial_state")
                    .and_then(|v| v.as_str())
                    .unwrap_or("default");
                ctrl_clone["initial_state"] =
                    json!(names.get(init).map(|s| s.as_str()).unwrap_or(init));
            }
            let new_key = controllers.get(old).cloned().unwrap_or_else(|| old.clone());
            updated.insert(new_key, ctrl_clone);
        }
    }
    profile["controllers"] = Value::Object(updated);

    if let Some(ne) = profile["native_events"].as_array() {
        let mapped: Vec<Value> = ne
            .iter()
            .map(|v| {
                v.as_str()
                    .and_then(|s| mapping.get(s))
                    .map(|m| json!(m))
                    .unwrap_or_else(|| v.clone())
            })
            .collect();
        profile["native_events"] = Value::Array(mapped);
    }
    if let Some(rd) = profile["role_defaults"].as_object_mut() {
        for cfg in rd.values_mut() {
            if let Some(n) = cfg["name"].as_str() {
                if let Some(m) = mapping.get(n) {
                    cfg["name"] = json!(m);
                }
            }
        }
    }

    controllers
        .into_iter()
        .map(|(k, v)| (k, json!(v)))
        .collect()
}

fn attachment(
    description: &Value,
    geometries: &HashMap<String, Value>,
    animations: &HashMap<String, Value>,
    controllers: &HashMap<String, Value>,
    settings: &Value,
) -> Result<Value> {
    let aliases = description["animations"]
        .as_object()
        .context("attachment animations missing")?;
    let identifier = description["identifier"].as_str().unwrap_or("");
    let geom_key = description["geometry"]["default"].as_str().unwrap_or("");
    let geometry = geometries
        .get(geom_key)
        .cloned()
        .unwrap_or_else(|| json!({"bones": [{"name": "shield", "pivot": [0, 0, 0]}]}));

    let mut groups = Map::new();
    if let Some(bones) = geometry["bones"].as_array() {
        for bone in bones {
            if let Some(bname) = bone["name"].as_str() {
                let mut g = Map::new();
                g.insert(
                    "origin".into(),
                    bone.get("pivot").cloned().unwrap_or_else(|| json!([0, 0, 0])),
                );
                if let Some(parent) = bone.get("parent") {
                    g.insert("parent".into(), parent.clone());
                }
                groups.insert(bname.to_string(), Value::Object(g));
            }
        }
    }

    let mut converted = Map::new();
    let mut clips = Map::new();
    let mut used_ctrls = Map::new();

    for (alias, src_val) in aliases {
        let Some(src) = src_val.as_str() else {
            continue;
        };
        if let Some(c) = controllers.get(src) {
            used_ctrls.insert(src.to_string(), c.clone());
        }
        let Some(anim) = animations.get(src) else {
            continue;
        };
        let mut parts = Map::new();
        if let Some(bones) = anim.get("bones").and_then(|v| v.as_object()) {
            for (bone, transform) in bones {
                groups
                    .entry(bone.clone())
                    .or_insert_with(|| json!({"origin": [0, 0, 0]}));
                let mut part = Map::new();
                if let Some(tobj) = transform.as_object() {
                    for (k, t) in [
                        ("position", "translate"),
                        ("rotation", "rotate"),
                        ("scale", "scale"),
                    ] {
                        if let Some(v) = tobj.get(k) {
                            let mut frames = channel(v)?;
                            for f in &mut frames {
                                if let Some(arr) = f.as_array_mut() {
                                    for item in arr.iter_mut().skip(2) {
                                        *item = adapt_expression(item);
                                    }
                                }
                            }
                            part.insert(t.into(), Value::Array(frames));
                        }
                    }
                    if let Some(rel) = tobj.get("relative_to") {
                        part.insert("relative_to".into(), rel.clone());
                    }
                }
                parts.insert(bone.clone(), Value::Object(part));
            }
        }
        let duration = anim
            .get("animation_length")
            .and_then(|v| v.as_f64())
            .unwrap_or(1.0)
            .max(0.05);
        converted.insert(
            alias.clone(),
            json!({"duration": duration, "groups": parts}),
        );
        let mut clip = json!({
            "name": alias,
            "duration": duration,
            "loop": anim.get("loop").and_then(|v| v.as_bool()) == Some(true),
            "hold": anim.get("loop").and_then(|v| v.as_str()) == Some("hold_on_last_frame"),
        });
        for k in ["anim_time_update", "blend_weight", "timeline", "start_delay"] {
            if let Some(v) = anim.get(k) {
                clip[k] = v.clone();
            }
        }
        clips.insert(alias.clone(), clip);
    }

    let mount = if identifier == "minecraft:shield" {
        "shield"
    } else {
        "item"
    };
    let reference = match identifier {
        "minecraft:bow" => json!({
            "main_hand": {"position": [1.5, 1, -1], "rotation": [0, 0, 0], "scale": 0.9},
            "off_hand": {"position": [-1.5, 1, -1], "rotation": [0, 0, 0], "scale": 0.9}
        }),
        "minecraft:crossbow" => json!({
            "main_hand": {"position": [0, 23.5, -6], "rotation": [90, 0, 0], "scale": 1},
            "off_hand": {"position": [0, 23.5, -6], "rotation": [90, 0, 0], "scale": 1}
        }),
        _ => json!({
            "main_hand": {"position": [-1, 9, 9], "rotation": [90, 0, 90], "scale": 1},
            "off_hand": {"position": [-1, 9, 9], "rotation": [90, 0, -90], "scale": 1}
        }),
    };

    Ok(json!({
        "mount": mount,
        "grip_reference": reference,
        "source_geometry": geometry,
        "model": {"groups": groups},
        "animations": converted,
        "controller": {
            "format": 1,
            "aliases": aliases,
            "scripts": description["scripts"],
            "clips": clips,
            "pack_settings": settings,
            "controllers": used_ctrls,
        }
    }))
}

fn stage_parity(model_folder: &Path, pack: &Path, output: &Path) -> Result<Value> {
    if output.exists() {
        bail!("Output already exists: {}", output.display());
    }
    let mut model = read_json_bom(&model_folder.join("model.bbs.json"))?;
    if model
        .get("animation_aliases")
        .and_then(|v| v.as_object())
        .map(|m| !m.is_empty())
        .unwrap_or(false)
    {
        bail!("Use a pre-parity backup as input; this preset is already migrated");
    }
    let mut config = read_json_bom(&model_folder.join("config.json"))?;
    let mut profile = read_json_bom(&model_folder.join("controllers.bbs.json"))?;
    let player = read_json_bom(&model_folder.join("source/player.json"))?;
    let native = read_json_bom(&model_folder.join("source/animations.json"))?;

    let available: HashSet<String> = model["model"]["groups"]
        .as_object()
        .map(|m| m.keys().cloned().collect())
        .unwrap_or_default();
    if let Some(pa) = player["animations"].as_object() {
        for (alias, id_val) in pa {
            if let Some(orig) = id_val.as_str().and_then(|id| native.get(id)) {
                let (conv, _) = convert(orig, &available)?;
                model["animations"][format!("as112/{alias}")] = conv;
            }
        }
    }

    let hints = action_hints(&profile);
    let mapping = naming(&model, &hints)?;
    let mut new_anims = Map::new();
    if let Some(anims) = model["animations"].as_object() {
        for (k, v) in anims {
            let nk = mapping.get(k).cloned().unwrap_or_else(|| k.clone());
            new_anims.insert(nk, v.clone());
        }
    }
    model["animations"] = Value::Object(new_anims);
    model["animation_aliases"] = json!(mapping);

    let mut new_actions = Map::new();
    if let Some(acts) = config["actions"].as_object() {
        for (k, v) in acts {
            let nk = mapping.get(k).cloned().unwrap_or_else(|| k.clone());
            let mut nv = v.clone();
            if let Some(n) = v["name"].as_str() {
                nv["name"] = json!(mapping.get(n).map(|s| s.as_str()).unwrap_or(n));
            }
            new_actions.insert(nk, nv);
        }
    }
    config["actions"] = Value::Object(new_actions);

    let controller_names = rename_profile(&mut profile, &mapping);

    let archive = pack.join("__brarchive");
    let mut all_animations = HashMap::new();
    for doc in documents(&archive.join("animations.brarchive"))? {
        if let Some(obj) = doc.get("animations").and_then(|v| v.as_object()) {
            for (k, v) in obj {
                all_animations.insert(k.clone(), v.clone());
            }
        }
    }
    let mut all_controllers = HashMap::new();
    for doc in documents(&archive.join("animation_controllers.brarchive"))? {
        if let Some(obj) = doc.get("animation_controllers").and_then(|v| v.as_object()) {
            for (k, v) in obj {
                all_controllers.insert(k.clone(), v.clone());
            }
        }
    }
    let mut geometries = HashMap::new();
    for doc in documents(&archive.join("models/entity.brarchive"))? {
        if let Some(arr) = doc.get("minecraft:geometry").and_then(|v| v.as_array()) {
            for g in arr {
                if let Some(id) = g["description"]["identifier"].as_str() {
                    geometries.insert(id.to_string(), g.clone());
                }
            }
        }
    }

    let mut settings = profile["pack_settings"].clone();
    settings["oreville_ans:jlfjfs"] = json!(true);
    settings["oreville_ans:ksgtzn"] = json!(true);

    let mut attachments = Map::new();
    for doc in documents(&archive.join("attachables.brarchive"))? {
        let desc = &doc["minecraft:attachable"]["description"];
        if let Some(id) = desc.get("identifier").and_then(|v| v.as_str()) {
            if matches!(
                id,
                "minecraft:bow" | "minecraft:crossbow" | "minecraft:shield"
            ) {
                attachments.insert(
                    id.to_string(),
                    attachment(desc, &geometries, &all_animations, &all_controllers, &settings)?,
                );
            }
        }
    }
    let attach_keys: Vec<String> = attachments.keys().cloned().collect();
    profile["attachments"] = Value::Object(attachments);

    fs::create_dir_all(output)?;
    write_json(&output.join("model.bbs.json"), &model)?;
    write_json(&output.join("config.json"), &config)?;
    write_json(&output.join("controllers.bbs.json"), &profile)?;
    for entry in fs::read_dir(model_folder)?.filter_map(|e| e.ok()) {
        let p = entry.path();
        if p.extension().and_then(|s| s.to_str()) == Some("png") {
            if let Some(fname) = p.file_name() {
                fs::copy(&p, output.join(fname))?;
            }
        }
    }

    let known_obj: Map<String, Value> = KNOWN
        .iter()
        .map(|(k, v)| ((*k).to_string(), json!(v)))
        .collect();
    let report = json!({
        "animation_names": mapping,
        "controller_names": controller_names,
        "attachments": attach_keys,
        "known_action_names": known_obj,
        "limitations": [
            "Unidentified clips receive bone/function categories and stable numbered pose names, not guessed action labels.",
            "Attachment controllers animate Java item meshes relative to imported neutral grips; custom Bedrock item mesh/material selection is not rendered.",
            "Sound and particle events are retained in the source, not emitted by the controller runtime."
        ]
    });
    write_json(&output.join("parity-adaptation-report.json"), &report)?;
    Ok(report)
}
