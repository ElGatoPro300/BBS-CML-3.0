//! Looks for OpenGL that only fails in some versions: called from another thread, or behind the back of what the game remembers.

use std::collections::{BTreeMap, BTreeSet, HashMap, VecDeque};

use super::classfile::{Class, Member, Method, Op};
use super::workspace::{method_key, Version};
use super::Finding;

/// How many instructions after a lambda the call that takes it can be.
const LAMBDA_REACH: usize = 14;

/// How many calls apart the same value can be set directly and through the game to count as one.
const PAIR_REACH: usize = 3;

/// What the game can remember: the OpenGL call, the values that ask for it, and the calls of `GlState` for it.
const STATES: [(&str, &[i64], &[&str]); 16] = [
    ("glBindFramebuffer", &[36006, 36010], &["glBindFramebuffer", "bindFramebuffer", "rebindFramebuffer"]),
    ("glBindTexture", &[32873], &["bindTexture", "rebindTexture"]),
    ("glActiveTexture", &[34016], &["activeTexture", "glActiveTexture"]),
    ("glUseProgram", &[35725], &["useProgram", "glUseProgram"]),
    ("glDepthFunc", &[2932], &["depthFunc"]),
    ("glDepthMask", &[2930], &["depthMask", "writeDepth"]),
    ("glColorMask", &[3107], &["colorMask"]),
    ("glViewport", &[2978], &["viewport"]),
    ("glBlendFunc", &[32968, 32969], &["blendFunc"]),
    ("glBlendFuncSeparate", &[32968, 32969], &["blendFuncSeparate"]),
    ("glPolygonOffset", &[10752, 32824], &["polygonOffset", "clearPolygonOffset"]),
    ("depth test", &[2929], &["enableDepthTest", "disableDepthTest"]),
    ("blend", &[3042], &["enableBlend", "disableBlend"]),
    ("cull", &[2884], &["enableCull", "disableCull"]),
    ("scissor", &[3089], &["enableScissor", "disableScissor", "enableScissorTest", "disableScissorTest"]),
    ("polygon offset", &[32823], &["enablePolygonOffset", "disablePolygonOffset", "clearPolygonOffset"]),
];

const MANAGERS: [&str; 3] = [
    "com/mojang/blaze3d/platform/GlStateManager",
    "com/mojang/blaze3d/opengl/GlStateManager",
    "com/mojang/renderpearl/backend/opengl/GlStateManager",
];

/// Calls that give a lambda to the render thread, where OpenGL is right.
const BACK: [&str; 7] = ["Minecraft", "BlockableEventLoop", "RenderSystem", "ClientThreadCall", "MinecraftServer", "RenderCallQueue", "SwingUtilities"];

fn is_raw(owner: &str) -> bool {
    owner.starts_with("org/lwjgl/opengl/") && !owner.contains("WGL") && !owner.ends_with("/GL")
}

fn is_remembered(owner: &str) -> bool {
    owner.ends_with("/GlState") || owner.ends_with("/GlStateManager")
}

fn short(name: &str) -> &str {
    name.rsplit('/').next().unwrap_or(name)
}

/// Whether the call runs what it takes in another thread.
fn starts_thread(to: &Member) -> bool {
    let owner = short(&to.owner);
    match owner {
        "Thread" => to.name == "<init>" || to.name.starts_with("start"),
        "CompletableFuture" | "CompletionStage" => to.name.ends_with("Async"),
        "ForkJoinPool" => true,
        _ => {
            to.owner.starts_with("java/util/concurrent/")
                && owner.contains("Executor")
                && ["execute", "submit", "schedule", "scheduleAtFixedRate", "scheduleWithFixedDelay", "invokeAll"]
                    .contains(&to.name.as_str())
        }
    }
}

/// The call that takes a lambda: the next one that has a functional parameter and is not about other values.
fn taker(ops: &[Op], at: usize) -> Option<&Member> {
    ops.iter().skip(at + 1).take(LAMBDA_REACH).find_map(|op| match op {
        Op::Call { to, .. } if starts_thread(to) || BACK.contains(&short(&to.owner)) => Some(to),
        _ => None,
    })
}

fn is_thread(version: &Version, class: &Class) -> bool {
    version.lineage(&class.name).iter().any(|c| c.name == "java/lang/Thread") || class.parent.as_deref() == Some("java/lang/Thread")
}

/// Every method of the mod that another thread runs, with the one that it comes from.
fn other_threads(version: &Version) -> HashMap<String, (Option<String>, Member)> {
    let mut reached = HashMap::new();
    let mut waiting = VecDeque::new();
    for class in version.own.values() {
        let thread = is_thread(version, class);
        for method in &class.methods {
            if thread && method.name == "run" && method.desc == "()V" {
                let to = Member { owner: class.name.clone(), name: method.name.clone(), desc: method.desc.clone() };
                waiting.push_back((None, to));
            }
            for (i, op) in method.ops.iter().enumerate() {
                if let Op::Lambda(to) = op {
                    if taker(&method.ops, i).is_some_and(starts_thread) {
                        waiting.push_back((None, to.clone()));
                    }
                }
            }
        }
    }

    while let Some((from, to)) = waiting.pop_front() {
        let Some((class, index)) = version.own_method(&to) else { continue };
        let method = &class.methods[index];
        let key = method_key(&class, method);
        if reached.contains_key(&key) {
            continue;
        }
        reached.insert(key.clone(), (from, to));
        for (i, op) in method.ops.iter().enumerate() {
            let next = match op {
                Op::Call { to, .. } => to,
                Op::Lambda(to) if !taker(&method.ops, i).is_some_and(|t| BACK.contains(&short(&t.owner))) => to,
                _ => continue,
            };
            waiting.push_back((Some(key.clone()), next.clone()));
        }
    }
    reached
}

fn path(reached: &HashMap<String, (Option<String>, Member)>, key: &str) -> String {
    let mut steps = Vec::new();
    let mut next = Some(key.to_string());
    while let Some(key) = next {
        let (from, to) = &reached[&key];
        steps.push(format!("{}.{}", short(&to.owner), to.name));
        next = from.clone();
    }
    steps.reverse();
    steps.join(" > ")
}

/// Whether the game asks for the render thread in this call.
fn asks_thread(version: &Version, to: &Member) -> bool {
    version.class(&to.owner).is_some_and(|class| {
        class.methods.iter().filter(|m| m.name == to.name && m.desc == to.desc).any(|m| {
            m.ops.iter().any(|op| matches!(op, Op::Call { to, .. } if to.name.starts_with("assertOnRenderThread")))
        })
    })
}

/// The OpenGL calls that the game skips when it thinks that the value is already there. What it turns on and off it always remembers.
fn remembered(version: &Version) -> BTreeSet<&'static str> {
    let Some(manager) = MANAGERS.iter().find_map(|name| version.class(name)) else { return BTreeSet::new() };
    STATES
        .iter()
        .map(|(raw, ..)| *raw)
        .filter(|raw| {
            !raw.starts_with("gl")
                || manager.methods.iter().any(|m| {
                    m.ops.iter().any(|op| matches!(op, Op::Call { to, .. } if to.name == *raw))
                        && m.ops.iter().any(|op| matches!(op, Op::Field { to, is_static: true, .. } if to.owner.starts_with("com/mojang/")))
                })
        })
        .collect()
}

fn outer(name: &str) -> &str {
    name.split('$').next().unwrap_or(name)
}

fn is_adapter(name: &str) -> bool {
    short(name).starts_with("GlState") || short(name).starts_with("DrawState")
}

/// The state that a call sets directly, with the place of it in `STATES`.
fn sets(to: &Member, before: Option<&Op>) -> Option<usize> {
    if !is_raw(&to.owner) {
        return None;
    }
    if to.name == "glEnable" || to.name == "glDisable" {
        let Some(Op::Int(what)) = before else { return None };
        return STATES.iter().position(|(name, asks, _)| !name.starts_with("gl") && asks.contains(what));
    }
    STATES.iter().position(|(name, ..)| *name == to.name)
}

/// The states that a method sets behind the back of the game, without giving it the same value next to it.
fn lonely(method: &Method) -> Vec<usize> {
    let calls: Vec<(&Member, Option<&Op>)> = method
        .ops
        .iter()
        .enumerate()
        .filter_map(|(i, op)| if let Op::Call { to, .. } = op { Some((to, i.checked_sub(1).map(|p| &method.ops[p]))) } else { None })
        .collect();
    calls
        .iter()
        .enumerate()
        .filter_map(|(i, (to, before))| {
            let state = sets(to, *before)?;
            let near = &calls[i.saturating_sub(PAIR_REACH)..(i + PAIR_REACH + 1).min(calls.len())];
            let paired = near.iter().any(|(to, _)| is_remembered(&to.owner) && STATES[state].2.contains(&to.name.trim_start_matches('_')));
            (!paired).then_some(state)
        })
        .collect()
}

fn behind_the_game(version: &Version, findings: &mut Vec<Finding>) {
    let remembered = remembered(version);
    let mut groups: BTreeMap<&str, Vec<&Method>> = BTreeMap::new();
    for class in version.own.values().filter(|c| !is_adapter(&c.name)) {
        groups.entry(outer(&class.name)).or_default().extend(&class.methods);
    }

    for (class, methods) in groups {
        let mut direct: BTreeMap<usize, usize> = BTreeMap::new();
        for state in methods.iter().flat_map(|m| lonely(m)) {
            *direct.entry(state).or_default() += 1;
        }
        for (state, count) in direct {
            let (raw, asks, _) = STATES[state];
            if !remembered.contains(raw) {
                continue;
            }
            /* Who asks for the value and sets it again leaves it as it was */
            let asked = methods.iter().any(|m| {
                let reads = m.ops.iter().any(|op| matches!(op, Op::Call { to, .. } if to.name.starts_with("glGet") || to.name == "glIsEnabled"));
                reads && m.ops.iter().any(|op| matches!(op, Op::Int(n) if asks.contains(n)))
            });
            if !asked || count < 2 {
                findings.push(Finding::new(&version.name, "state-left", class.to_string(),
                    format!("{raw} is set directly, it is not put back, and the game remembers the one of before")));
            }
        }
    }
}

pub fn check(version: &Version) -> Vec<Finding> {
    let mut findings = Vec::new();
    let reached = other_threads(version);
    for key in reached.keys() {
        let Some((class, index)) = version.own_method(&reached[key].1) else { continue };
        for op in &class.methods[index].ops {
            let Op::Call { to, .. } = op else { continue };
            if is_remembered(&to.owner) || to.owner.ends_with("/RenderSystem") && asks_thread(version, to) {
                findings.push(Finding::new(&version.name, "thread-state", format!("{}.{}", class.name, class.methods[index].name),
                    format!("{}.{} belongs to the render thread: {}", short(&to.owner), to.name, path(&reached, key))));
            } else if is_raw(&to.owner) && to.name.starts_with("gl") {
                findings.push(Finding::new(&version.name, "thread-gl", outer(&class.name).to_string(),
                    format!("OpenGL in another thread, which needs a context of its own: {}", path(&reached, key))));
            }
        }
    }
    behind_the_game(version, &mut findings);
    findings
}
