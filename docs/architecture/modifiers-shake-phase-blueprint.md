# Shake modifier — Phase (Fase) parameter

> **Status:** **Done** — Ph0–Ph5 landed (product answers 2026-10-14).  
> **Operator guide:** [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md)  
> **Related:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md),  
> [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md),  
> [modifiers-keyed-component-mask-blueprint.md](modifiers-keyed-component-mask-blueprint.md),  
> [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)

---

## 1. Problem

Shake’s procedural sample is:

```text
angle = tick * speed + stackPhase
dx = sin(angle),  dy = cos(angle)*0.5,  dz = sin(angle/2)*0.5
```

`stackPhase = stackIndex * goldenAngle` already desynchronizes stacked instances, but authors cannot **intentionally** offset the wave per form, per limb/body-part, or per Replay binding. Different forms with the same amount/speed look locked in phase on a given tick.

---

## 2. Product decisions (locked)

| Topic | Decision |
|-------|----------|
| UI name | **Phase** / **Fase** (`IKey`; not Delay) |
| Semantics | Additive offset on `angle` (not `delay × speed`) |
| Range | `−∞ … +∞` float |
| Default | `0` (identical look to today when unset / unkeyed) |
| Stack index phase | **Kept and summed**: `stackPhase + phaseGeneral + phaseExtra` |
| Visibility | Phase tracks are **first-class** (always visible). **Not** gated by “Show companion tracks” |
| Dope compact | General `phase` is a compact dope param (with amount/speed) |
| Bake → form | Bake general `phase` into instance default; strip incompatible Replay bindings (existing rule) |

### Per scope

| Scope | General phase | Extra phase |
|-------|---------------|-------------|
| **Form** | Yes — whole Form-scope mask | — |
| **Limb** | Yes | Per **limb path** (pose bones **and** body parts), summed with general |
| **Replay** | Yes | Per **binding** (numeric); for **pose** bindings also per bone (summed). No per-channel phase in v1 |

Limb extras must reach anything in the form tree that Limb targeting already can (bones + body parts + nested structure via existing limb paths).

---

## 3. Runtime contract

### 3.1 Angle

```text
angle = tick * speed
      + stackPhase(stackIndex)
      + phaseGeneral          // keyed or instance default
      + phaseExtra            // 0, or bone/limb path, or binding (+ bone for pose)
```

Then the existing `dx/dy/dz` (and Replay numeric `scalarWave() = 2*dy`) stay unchanged.

### 3.2 Resolution order

1. Resolve `phase` float like `amount`/`speed` (`ModifierKeyframeResolver`, form default `shake.phase`).
2. **Limb:** `phaseExtra = resolve(phase/<limbPath>)` default `0` (empty channel → 0, not form default).
3. **Replay numeric binding:** `phaseExtra = resolve(phase/bindings/<bindingId>)` default `0`.
4. **Replay pose binding:** `phaseExtra = resolve(phase/bindings/<bindingId>) + resolve(phase/bindings/<bindingId>/bones/<bone>)` (missing → 0 each).

Empty keyed channel ⇒ **0** for extras (do not fall back to general). General empty ⇒ instance `phase` field (default 0).

### 3.3 Who samples

| Path | Today | After |
|------|--------|--------|
| Form / Limb (`ModifierPosePlayback.resolveShakeContribution`) | stack only | + general; Limb apply passes per-target extra into sample **or** re-resolves per bone when applying |
| Replay numeric (`ModifierReplayShakeSample` / overlay walk) | stack only | + general + binding phase |
| Replay pose (`applyPoseBindings`) | stack + shared sample | + general + binding phase + per-bone phase when applying each bone |

**Performance note:** prefer one sample per modifier when `phaseExtra == 0` for all targets; when per-bone phases differ, either (a) re-sample `dx/dy/dz` per bone with that bone’s total phase, or (b) keep unit sample at general phase and document that per-bone phase only shifts a 1D scalar — **(a) is required for true phase parity on Limb/pose**. Blueprint mandates **(a)**.

---

## 4. Data model & keyframe paths

### 4.1 Instance field

```text
ShakeModifier.phase : ValueFloat("phase", 0F)   // no hard clamp; UI trackpad unbounded
```

Add to `ShakeModifierType` animatable list **and** compact dope list:

```text
ANIMATABLE: amount, speed, phase, envelope, enabled
DOPE_TRACKS (compact visible siblings): amount, speed, phase
```

(`enabled` remains package parent; envelope stays inspector/animatable as today.)

### 4.2 Path scheme (new segment `phase/`)

Under `instances/<id>/<bank>/`:

```text
phase                          → general (same as param id "phase" via ModifierKeyframePaths.path)
phase/limb/<limbPath...>       → Limb per-target (encode limb path safely)
phase/bindings/<bindingId>     → Replay per-binding
phase/bindings/<bindingId>/bones/<boneName> → Replay pose per-bone
```

**Limb path encoding:** reuse the canonical limb id string from `ModifierLimbPaths` (e.g. `limb/head`, `limb/rightArm/bp/0`), URL/path-safe as a single segment after `phase/` **or** nested to mirror limb structure. Prefer:

```text
instances/<id>/<bank>/phase/limb/head
instances/<id>/<bank>/phase/limb/rightArm/bp/0
```

Helpers on `ModifierKeyframePaths`: `phasePath`, `phaseLimbPath`, `phaseBindingPath`, `phaseBindingBonePath`, plus extractors for sheet builders / sink.

Do **not** overload `targets/`, `mask/`, or `replay/<bindingId>/channels|bones` — phase is a sibling family.

### 4.3 Persistence

- General: instance `ValueFloat` + optional keys (same as amount).
- Extras: keys only (defaults 0); no per-bone Value on the modifier unless compact UI needs a non-keyed default (v1: keys / trackpad write keys via sink).

---

## 5. UI

### 5.1 Inspector

- Shared row: **Phase** trackpad (like Amount / Speed), wired to animatable sink when film/state maps exist.
- Limb: when scope Limb, show phase chrome for selected targets (or tree) — per-limb trackpads writing `phase/limb/...` (always shown when Limb scope + targets exist; not companion-gated).
- Replay: on each binding row / section, a Phase control for that binding; pose bindings also expose per-bone phase (tree or list), always visible.

### 5.2 Timeline (dope)

**New track group** under the modifier package (name TBD via `IKey`, e.g. “Phase”), **always built** regardless of `modifiersShowCompanionTracks`:

| Sheet | When |
|-------|------|
| General `phase` | Always (also compact top-level with amount/speed) |
| `phase/limb/...` | Limb scope + that target selected / present in filter |
| `phase/bindings/<id>` | Replay scope + binding exists |
| `phase/bindings/<id>/bones/<bone>` | Replay pose binding + bone in binding |

Expanded bank: Phase subgroup under the instance group. The subgroup only exists with two or more phase tracks; a lone general phase is a plain child in parameter order (before envelope). Compact: general phase on the main dope row set; Phase subgroup still lists extras so they stay reachable without companion setting.

### 5.3 Localization

All labels/tooltips via `UIKeys` / JSON in **every** locale (Phase, Phase group title, per-bone/binding tooltips as needed).

---

## 6. Bake / ownership

- `ModifierOwnershipTransfer.bakePlayheadIntoDefaults`: include `phase` in animatable bake (already driven by `getAnimatableParams()` once listed).
- Replay binding strip on demote: unchanged (incompatible paths dropped); binding phase keys for stripped bindings removed via existing `removeChannelsForReplayBinding`-style cleanup — extend to `phase/bindings/<id>/**` when stripping a binding.
- Drag ownership (no bake): keep phase keys (same instance id).

---

## 7. Explicit non-goals (v1)

- Per-channel Replay phase (`*` / shape-key ids).
- Renaming stack-index phase or removing it.
- Random phase per instance on create.
- Delay-in-ticks mode (can be a later UI alias).

---

## 8. Implementation phases (commits)

Each phase should compile and be playable in isolation where noted.

### Ph0 — Paths + domain field ✅

- `ShakeModifier.phase`, type animatable/dope lists.
- `ModifierKeyframePaths` phase helpers + bank seeder / column invariant awareness for new param id `phase`.
- **Commit:** `feat(modifiers): add Shake phase field and keyframe paths`

### Ph1 — Sample math (Form general only) ✅

- Wire `phaseGeneral` into `resolveShakeContribution` and `ModifierReplayShakeSample.resolve`.
- Inspector trackpad + compact dope sheet for general phase.
- Locale keys for Phase.
- **Commit:** `feat(modifiers): apply general Shake phase in sample`
- **DoD:** Form/Limb/Replay with only general phase offset the wave; default 0 matches old look; stack reorder still shifts phase.

### Ph2 — Timeline Phase group (general visible always) ✅

- Sheet builder: Phase group not gated by companion setting; general phase sheet membership.
- Sink writes for `phase` param.
- **Commit:** `feat(modifiers): always-visible Phase dope group for Shake`

### Ph3 — Limb per-target phase ✅

- Resolve + apply per limb path (bones + body parts); re-sample per target when extras differ.
- UI: limb phase controls + dope sheets `phase/limb/...`.
- **Commit:** `feat(modifiers): per-limb Shake phase (bones and body parts)`
- **DoD:** General + bone sum; two bones can be offset independently; body part path works.

### Ph4 — Replay per-binding (+ pose bones) ✅

- Binding phase in overlay numeric walk and pose bindings; per-bone for pose.
- Binding row Phase UI + dope sheets; strip phase keys on binding remove / bake filter.
- **Commit:** `feat(modifiers): per-binding Shake phase for Replay`
- **DoD:** Two bindings on same shake can desync; pose bones sum general+binding+bone.

### Ph5 — Docs + operator how-to ✅

- Operator guide [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md); Replay how-to + architecture Shake notes updated; this blueprint marked Done.
- **Commit:** `docs(modifiers): document Shake phase parameter`

---

## 9. Risks

| Risk | Mitigation |
|------|------------|
| Per-bone re-sample cost | Only when that bone’s `phaseExtra ≠ 0`; else shared sample |
| Path collisions with limb ids containing `/` | Mirror `ModifierLimbPaths` encoding; single parser |
| Compact dope column sync with new `phase` sibling | Extend `getDopeTrackParams` / column invariant tests mentally: amount, speed, phase move together with package |
| Users confuse Phase with Delay | Locale tooltip: offset of the shake wave (additive to angle) |

---

## 10. Test plan (manual)

- [ ] New Shake: phase 0 ≡ old motion at tick 0 / play.
- [ ] Form scope: animate phase; wave shifts; amount/speed unchanged in meaning.
- [ ] Limb: general only vs general + one bone; body part phase independent.
- [ ] Replay numeric: two bindings, different binding phases on bodyYaw / prop float.
- [ ] Replay pose: binding phase + one bone phase.
- [ ] Companion setting OFF: Phase group + extras still visible; mask/scope companions still gated.
- [ ] Bake context→form: phase baked; player-track bindings stripped; phase keys for stripped bindings gone.
- [ ] Stack reorder with phase 0: still desyncs via stackPhase.
- [ ] Locales: Phase strings in all languages; `organize_lang.py --parity`.

---

## 11. Open polish (non-blocking)

- Exact `IKey` copy for Phase group title / tooltips (write with Ph1 locales).
- Whether compact UI shows a single combined “Phase” package child or three siblings (amount, speed, phase) — prefer **three siblings** like today’s amount+speed.

---

## Sign-off

| Item | Source |
|------|--------|
| Name Phase; additive angle; −∞…∞; default 0 | Product |
| Always-visible Phase group (not companions) | Product |
| Limb: general + per limb path (bones **and** body parts), sum | Product |
| Replay: general + per binding; pose + per bone; no per-channel v1 | Product |
| Sum with stack-index phase | Product |
| Compact dope includes general phase | Product |
| Bake general phase; strip incompatible bindings | Product |

## Parameter with extras (generic concept)

`IModifierType#getExtrasParam()` names the dope param that can have **extras**: more tracks of the same kind per limb (`phase/limb/<id>`) and per Replay binding (`phase/bindings/<id>[/bones/<bone>]`). Default is none; Shake returns `phase`.

- **Timeline rule** (`ModifierKeyframeSheetBuilder`): the param is a plain child track, in parameter order, while it is the only track of its kind. With one or more extras it moves into one subgroup together with them (subgroup title and extra labels use the param's own label, `IModifierClientDescriptor#getAnimatableParamLabel`).
- **Adding a modifier type with extras:** list the param in `getDopeTrackParams()` and return its id from `getExtrasParam()`. Nothing else in the builder depends on the name `phase`.
- **Known limits:** the extras channel paths still live under the fixed `phase/` namespace of the instance (`ModifierKeyframePaths`, `ModifierPhaseExtras`, the animatable sink, the promotion / demotion / re-link renames), so a type can have **one** such param; a second one would need the namespace to carry the param id. The fold key and enum of the subgroup (`Kind.PHASE`) keep their historical name.
