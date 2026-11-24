# Modifiers — Replay / Properties scope blueprint

> **Status:** Signed off — **R0–R6 complete** (feature + docs).  
> **Depends on:** [modifiers-core-blueprint.md](modifiers-core-blueprint.md), current Form/Limb scopes, companion tracks.  
> **Operator how-to:** [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)  
> **Factory overlay contract:** [modifiers-replay-overlay-factory-contract.md](modifiers-replay-overlay-factory-contract.md)  
> **Related later:** Film timeline toolbar / interaction modes (Block K in `cml2-to-cml3-port-roadmap.md`).

---

## 1. Problem

Shake (and future modifiers) can only target **Form / Limb** transform masks (T/R/S/P). Users also need an **additive overlay** on numeric channels: shape keys, props floats, pose bones, etc., without writing keyframes.

Film has tracks; form stacks do not. The same product idea must adapt by context.

---

## 2. Product decisions (locked)

| Topic | Decision |
|-------|----------|
| Scope identity | One domain scope id with **context adapters**: film/state UI label **REPLAY**, form UI label **PROPERTIES** |
| Consumers | Opt-in per `IModifierType` (Shake supports Form + Limb + Replay/Properties). Not all types will. |
| Runtime | **Overlay only**: sample base value → add modifier contribution → use result. **Never write keys.** |
| Broken refs | Orphan chrome (red), same spirit as limb orphans |
| Bool | Treat as 0…1 weight; on/off at threshold **0.5** (like masks) |
| Int | Shake in float space, **round** when writing back to int channel |
| Track pick UX | **Minimal interaction mode** now; API shaped for full timeline-toolbar port (Block K) |
| Binding order | Persisted on the **modifier `Value` graph** (asset), not editor layout settings |
| Families | Multiple timeline families per instance where meaningful (replay categories + future variables). Not action-clip timeline. |
| Animation state | Same Replay scope when maps exist |
| Pose / pose_overlay | **Option A:** one binding = whole pose track; inside: bone tree (**no body parts**) + shared T/R/S/P mask for all checked bones |
| Duplicate targets | **Allowed:** several bindings may reference the same track with different bone sets / channel toggles. Shake = **additive** if they overlap. Future remapper = **first / top wins** (document now, implement later). |
| Form PROPERTIES | Same chrome (fold list + toggles); picker selects **form Values** in the form tree instead of film sheets |

---

## 3. Domain model (proposed)

Extend `ModifierScope` with a third id, e.g. `replay` (persisted). Display name via adapter:

- `ModifierKeyframeContext.FILM_REPLAY` / `ANIMATION_STATE` → UIKeys Replay  
- `FORM_DEFAULTS` → UIKeys Properties  

### 3.1 Bindings list (ordered)

Replace “single mask bag” for this scope with an ordered list of **bindings** on the modifier instance (or under `targetFilter` as a dedicated `ValueList`):

```text
Modifier.targetFilter.scope = "replay"
modifier.replayBindings[] = ordered ValueGroups, each with stable bindingId
```

Each binding roughly:

| Field | Role |
|-------|------|
| `bindingId` | Stable UUID (reorder ≠ identity) |
| `kind` | `NUMERIC_TRACK` \| `POSE_TRACK` \| `FORM_VALUE` (adapter) |
| `targetPath` | Channel / value path (e.g. `shape_keys/smile`, `pose`, form value path) |
| `timelineFamily` | UI/metadata (model, player, props, variables, …) — for icon/color/label |
| `channels` / mask | For numeric: which float/int/bool sub-keys are on (weights 0…1 keyed like mask companions when bank expanded). For pose: T/R/S/P mask + `bones` set |
| order | List index = visual + remapper priority later |

**Same `targetPath` may appear more than once** (different `bindingId`, different bones/channels).

Keyframe paths for per-binding weights (expanded companions), sketch:

```text
instances/<id>/<bank>/replay/<bindingId>/mask/<component>
instances/<id>/<bank>/replay/<bindingId>/bones/<bone>   # or reuse targets/ convention
```

Exact path scheme finalized in implementation to stay consistent with `ModifierKeyframePaths`.

### 3.2 Type API

```java
// IModifierType
List<ModifierScope> getSupportedScopes(); // default FORM+LIMB; Shake adds REPLAY
boolean supportsReplayPropertiesScope();  // or derived from getSupportedScopes()
```

Inspector cycles **only scopes the type supports**.

---

## 4. Runtime (Shake overlay)

### 4.1 Numeric / bool / int

At evaluate tick `t`:

1. Resolve base sample from track/value (existing interpolation).  
2. Compute shake delta from amount/speed/envelope/phase (same math as transform shake).  
3. Scale by binding channel weight (and envelope).  
4. `out = base + delta` (bool: map to 0…1 then threshold if consumer needs boolean).  
5. Int: `round(out)` when applying to int factory.

### 4.2 Pose track

For each binding with `kind=POSE_TRACK`:

1. Sample pose at `t`.  
2. For each checked bone, apply `ModifierTransformShakeApply` with that binding’s mask weights (same for all bones in the binding).  
3. If two bindings both affect `head`+`rx`, **add** deltas (Shake).  

### 4.3 Form PROPERTIES

Same overlay math on `BaseValue` / factory values discovered from the form tree (shape keys, floats, …). No film sheet required.

---

## 5. UI

### 5.1 Scope chrome

- Scope button cycles supported scopes; third slot shows Replay or Properties by context.  
- When Replay/Properties: hide Limb tree + transform mask section used for Form/Limb; show **bindings list** instead.

### 5.2 Binding row chrome

Foldable section per binding:

- Collapse arrow  
- Origin timeline/family icon + color wash  
- Title = track/value label  
- Suffix `— {timeline name}`  
- Right: remove (`−`), move up/down (persist order)  

Inside:

- **Numeric:** toggles for eligible float/int/bool channels (dynamic from factory).  
- **Pose:** T/R/S/P mask + bone tree (limbs-like, **no body parts**, no drill-to-BP).  
- Orphan styling if `targetPath` missing.

### 5.3 Add binding — interaction mode (MVP)

Landed film flow (P1–P4): see [modifiers-replay-add-binding-pick-plan.md](modifiers-replay-add-binding-pick-plan.md).

1. Centered overlay: timeline family (Channels; Variables stub) → Replay category.  
2. Activate Channels dock tab + ephemeral category; enter **interaction mode** (tip banner).  
3. User clicks a sheet/track → append binding (pose vs numeric from factory).  
4. Pick / Esc restores prior dock tab + category + Modifiers inspector.

Form PROPERTIES: value list picker instead of dock pick (same binding chrome after add).

```text
modifiers/ui/interaction/
  ModifierReplayBindingPickSession / Wizard   # film orchestrator + overlay
  ModifierTrackPickInteraction                # state machine
  UIModifierTrackPickOverlay                  # tip / Cancel
```

Keep free of full `TimelineToolbar` docks; toolbar later calls the same interaction API.

---

## 6. Film vs form adapters

| Concern | Film / Animation state | Form editor |
|---------|------------------------|-------------|
| Scope label | Replay | Properties |
| Picker | Interaction mode on sheets | Value tree picker |
| Maps | `modifierKeyframes` on replay/state | Form defaults / no replay maps (weights via form defaults or future state) |
| Apply hook | Playback sampling path for channels + pose | Form evaluate / pose playback path |

---

## 7. Follow-up (document only — not this PR)

### Camera clip modifiers

After Replay/Properties v1:

- Split modifiers timeline UI into filters/tabs, e.g.  
  - **Playback modifiers** (current replay/context stack — default)  
  - **Camera clip modifiers** (new stack keyed to camera clips / embedded views)  
- Shake may register as **both** replay-instance and camera-clip-instance capable; many types will be one or the other.  
- Only **keyframeable embedded views** in camera clips as first camera targets (not arbitrary non-keyframeable clip fields).  
- Separate data host (clip-local stack + maps), not overload `Replay.contextModifiers`.

No data model for this in the first Replay/Properties implementation.

---

## 8. Implementation phases (after sign-off)

| Phase | Deliverable |
|-------|-------------|
| **R0** | Domain: scope id, `getSupportedScopes()`, bindings `Value` list, path helpers, migration (unknown scope → FORM) |
| **R1** | Runtime: numeric overlay + int round + bool threshold; pose binding apply; multi-binding additive |
| **R2** | Interaction mode MVP + Replay add-binding flow (film) |
| **R3** | Inspector chrome: fold list, reorder, remove, numeric toggles, pose tree+mask, orphans |
| **R4** | PROPERTIES adapter (form): same chrome + value picker |
| **R5** | Expanded companions for binding weights (optional if compact weight chrome enough for v1) |
| **R6** | Docs: update product/how-to; camera-clip note already in §7 |

Each phase compiles; film path (R0–R3) before form PROPERTIES (R4) is acceptable if sign-off prefers film-first.

---

## 9. Risks

- **Sampling hooks:** need a clean injection point for channel overlays without forking every sheet factory. Prefer one post-sample gate in replay evaluate / property resolve.  
- **Pose + multi-binding:** overlapping bones must stay additive and cheap.  
- **Interaction mode vs dock focus:** picking must not steal undo incorrectly; use existing keyframe cache patterns where writes happen (bindings are structural Values, not keys).  
- **Scope cycle UX:** types without Replay must not show the third scope.

---

## 10. Sign-off checklist

- [x] Pose = whole-track binding + shared mask/bones (A)  
- [x] Multi-binding same track allowed; Shake additive; remapper top-wins later  
- [x] Order on modifier Value  
- [x] REPLAY / PROPERTIES labels via adapters  
- [x] Overlay only, no key writes  
- [x] Minimal interaction mode, Block K-ready  
- [x] Camera clip modifiers = follow-up note only  
- [x] Developer approves this blueprint → implementation may start at R0  

### R0 landed

- [x] `ModifierScope.REPLAY` (+ `properties` alias → REPLAY, unknown → FORM)  
- [x] `ModifierReplayBinding` / `ModifierReplayBindings` / `ModifierReplayBindingKind`  
- [x] `Modifier.replayBindings`  
- [x] `IModifierType.getSupportedScopes()` / `supportsScope()`; Shake includes REPLAY  
- [x] `ModifierKeyframePaths` replay mask/channels/bones helpers  

### R1 landed

- [x] `ModifierReplayShakeSample` — amount×envelope + procedural dx/dy/dz (no Form/Limb MTI)  
- [x] `ModifierReplayOverlay` — numeric/shape-key/bool/int property overlays; pose-track multi-binding additive  
- [x] Hooks: `FilmModifierPlayback` / `StatePlayer` / `UIFormEditor` (after `applyProperties`); pose via `ModifierPosePlayback` REPLAY branch  
- [x] `ModifierScopeWeights` defaults for REPLAY: form=0, limb=0  

### R2 landed

- [x] `ModifierTrackPickInteraction` + `UIModifierTrackPickOverlay` (Esc/Cancel)  
- [x] `UIKeyframes.trackPickHandler` / dope-sheet consume (no key insert while picking)  
- [x] Film wire: `UIFilmPanel.modifierTrackPick`, replay editor handler, inspector **Add binding…**  
- [x] Scope cycle uses `getSupportedScopes()` (Form → Limb → Replay); Replay hides limb/mask chrome  
- [x] Undo: `replayBindings.addBinding` + scope Value via `preNotify`; `markNextUndoUnmergeable` before bind/scope writes  

### R3 landed

- [x] `UIModifierReplayBindingsSection` / `UIModifierReplayBindingRow` (fold, up/down/remove, family wash)  
- [x] Numeric: channel toggles (incl. shape-key ids / `*`); orphan header when path missing  
- [x] Pose: shared T/R/S mask toggles + bone tree via `fillBones` (no body parts); bone orphans  
- [x] Undo: `markUndo` before `channels`/`bones` sets and `removeBinding`/`moveBinding`  

### R4 landed

- [x] Form PROPERTIES: value list overlay (`ModifierFormPropertyCandidates` + `ModifierReplayBindingFromFormValue`)  
- [x] Same binding chrome via `UIModifierStackPanel` (no track pick; label **Add value…**)  
- [x] Form editor `FORM_DEFAULTS` property overlays (base = `getOriginalValue()` to avoid frame stacking)  
- [x] Undo: `UIFormEditor.markNextUndoUnmergeable` before `addBinding`  

### R5 landed

- [x] Bindings companion subgroup (`ModifierCompanionTrackGroup.Kind.BINDINGS`) under show-companion-tracks  
- [x] `ModifierReplayCompanionWeights` → channels / pose mask / bones float sheets  
- [x] Companion copy / move / remove / column-cache include `replay/*`  
- [x] Sink path-only writes for `replay/…`; toggle ON seeds weight `1`, OFF clears channel  
- [x] Compact bank: single binding-channel weight trackpad (like limb weight)  
- [x] Undo: keyframe cache/submit via sink + expander; structural toggles still `markUndo`  

### R6 landed

- [x] Operator how-to: [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)  
- [x] Cross-links: `how-to-modifier.md`, `bbs-3.0-modifiers-and-variables.md` scopes, `docs/architecture/README.md`, PROJECT-STRUCTURE how-tos  
- [x] Camera-clip modifiers remain follow-up only (§7)  

**Replay / Properties v1 is documentation-complete.** Further work is optional polish, new types opting into REPLAY, or the camera-clip follow-up.

---

## 11. Open for implementation detail only (not blocking)

These can be decided in R0/R1 without another product round-trip:

- Exact NBT field names under `targetFilter` vs sibling `replayBindings`.  
- Whether compact bank exposes a single “binding weight” chrome analogous to limb weight.  
- First film timeline families wired in the add menu (Player / Model / Props / …).  
