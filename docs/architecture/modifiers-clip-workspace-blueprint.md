# Modifiers — Clip workspace + `CLIP` scope blueprint

> **Status:** Planned — **C0 domain scaffolding landed** (no UI / playback yet).  
> **Signed product lock:** hybrid Film-wide stack + clip-id bindings; shared overlay with Replay; workspace category bar.  
> **Depends on:** [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md) (landed), Film camera clips with `embedView`.  
> **Operator / author how-to:** [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md)  
> **Authoring checklist:** [how-to-modifier.md](how-to-modifier.md)

---

## 1. Problem

Film already has a **Replay workspace** modifiers timeline (Form / Limb / Replay scopes on a
**replay-local** stack). Users also need the same **channel overlay** idea on **camera clips**
that expose embedded keyframe views (intensity, curves, props floats, etc.), without putting
that data on a Replay (deleting a replay must not wipe camera-global clip overlays).

---

## 2. Product decisions (locked)

| Topic | Decision |
|-------|----------|
| Workspace categories | Same `modifiersTimeline` panel; icon-bar categories like replay sheet categories (`UIReplayCategoryBar` pattern): **Replay modifiers** vs **Clip modifiers** |
| Persistence | **Hybrid on Film:** film-wide `clipModifiers` stack + `clipModifierKeyframes` maps; each binding stores a stable **clip id** + track path. **Not** on `Replay`. |
| Scope id | New domain enum **`ModifierScope.CLIP`** (`id = "clip"`). Same overlay semantics as Replay via a **shared helper**; not a copy-paste of Replay code. |
| UI in Clip workspace | **No scope button** (only CLIP applies). Labels say **Clips**, never **Replay**. |
| Binding model | Reuse binding list chrome; new kind(s) e.g. `clip_numeric_track` with `clipId` + `targetPath` + channels. Show **clip display name** when known; **orphan red** if clip/track missing (Replay spirit). |
| Add binding UX | **Two-step:** (1) open/focus **camera clips** timeline → pick eligible clip; (2) open that clip’s **embed view** → click numeric track. Not a flat all-tracks list (unless product revisits later). |
| Eligible clips | Any camera clip with embedded keyframe view **and** ≥1 numeric track (float / int / bool). |
| Time | Overlay evaluates only when film tick is **inside the target clip’s range**. Outside range → no active targets / no eval for that binding. |
| Modifiers timeline time | Keys/weights on the **modifiers** maps drive *when* overlay strength changes; clip-local embed tick does not own that envelope. |
| Type opt-in | Default: types that support **`REPLAY`** also support **CLIP** workspace / scope, unless they override **`supportsClipModifiers() == false`**. |
| vs CameraClip subclasses | **Separate systems.** DollyZoom-class clips without embed are not candidates. Document the frontier. |
| Instances | Separate stacks → separate instances (Replay workspace ≠ Clip workspace). |

---

## 3. Domain sketch (planned)

```text
Film
  ├─ clipModifiers          ModifierStack          // CONTEXT-like, film-owned
  └─ clipModifierKeyframes  ModifierKeyframeMaps

ModifierScope.CLIP ("clip")

ModifierReplayBinding (+ clip fields) or dedicated clip binding Value
  ├─ bindingId
  ├─ kind = clip_numeric_track (name TBD)
  ├─ clipId                  // stable clip identity
  ├─ targetPath              // embed track / channel path
  └─ channels                // same spirit as Replay numeric

Shared: ModifierChannelOverlay (name TBD)
  ← used by ModifierReplayOverlay path and Clip overlay path
```

`IModifierType` (planned):

```java
default boolean supportsClipModifiers()
{
    return this.supportsScope(ModifierScope.REPLAY);
}
```

Types that list `REPLAY` in `getSupportedScopes()` should also list **`CLIP`** when
`supportsClipModifiers()` is true (or registry/UI derives CLIP from that flag — exact
wiring in implementation phase).

---

## 4. UI sketch (planned)

1. Category bar on modifiers timeline (2 entries MVP): Replay workspace | Clip workspace.
2. Replay workspace: current behavior (replay stack + maps; Form/Limb/Replay scopes).
3. Clip workspace: film stack + maps; inspector without scope cycle; **Add binding**
   runs the two-step camera-timeline → embed-view pick; orphans red; binding title
   can show clip name.
4. Empty chrome / companions: same patterns as Replay workspace where applicable;
   no Form/Limb companion groups required for CLIP-only instances.

---

## 5. Runtime sketch (planned)

On camera / clip evaluation at film tick `T`:

1. For each enabled CLIP-scope modifier on the film clip stack…
2. For each binding whose `clipId` resolves and whose clip range contains `T`…
3. Sample base channel → add procedural contribution (shared helper) → runtime only.

No key writes. Strength uses envelope × amount × (CLIP has no form/limb MTI;
`scope/replay` weight family may be N/A or a dedicated clip scope weight — decide in C1;
prefer **not** reusing `scope/replay` path id for CLIP instances).

---

## 6. Implementation phases

| Phase | Goal | DoD (summary) |
|-------|------|----------------|
| **C0** | Domain scaffolding | ✅ `ModifierScope.CLIP` + `isChannelOverlay()`; Film `clipModifiers` / `clipModifierKeyframes`; binding `clip_id` + kind `clip_numeric_track`; `IModifierType.supportsClipModifiers()` (default = supports REPLAY). CLIP is **not** listed in `getSupportedScopes()` (avoids inspector cycle); Clip workspace (C2) forces scope CLIP. |
| **C1** | Shared overlay helper | Extract Replay numeric overlay apply/sample into shared helper; Replay path still green; CLIP can call helper in unit/smoke path |
| **C2** | Workspace category UI | Category bar; switch stacks/maps; Add picker filters by `supportsClipModifiers`; no scope button in Clip |
| **C3** | Candidates + pick + orphans | Interaction mode: focus camera clips timeline → select eligible clip → `embedView` → click numeric track → write binding (`clipId` + path); ineligible refusal; red orphan; clip name in chrome |
| **C4** | Playback in range | Camera eval applies CLIP overlays only inside clip range; modifiers timeline keys drive strength |
| **C5** | Harden + locales | Edge cases (delete clip, copy clip id policy); full l10n; how-tos marked Landed for shipped slices |

Suggested PR slices: **one phase per PR** when possible. Do not start C2 before C0 lands.

### Open in implementation (non-blocking for docs)

- Exact clip **stable id** API on camera clips (create if missing).
- Whether CLIP instances get a `scope/clip` weight channel or only envelope×amount×binding.
- Pose-like embed tracks: MVP is **numeric only**; pose deferred unless a clip exposes overlayable pose sheets.

---

## 7. Anti-patterns

- Persisting clip modifiers on `Replay.contextModifiers`.
- Copy-pasting `ModifierReplayOverlay` into a second god-class.
- Showing Form/Limb scope chrome in Clip workspace.
- Evaluating overlays when the target clip is out of range.
- Treating DollyZoom / non-embed CameraClips as binding candidates.
- English-only UI keys.

---

## 8. Related docs

| Doc | Role |
|-----|------|
| [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md) | Operator + author guide (planned) |
| [how-to-modifier.md](how-to-modifier.md) | Type author checklist + opt-out |
| [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md) | Replay/Properties (landed); shared overlay sibling |
| [modifiers-replay-overlay-factory-contract.md](modifiers-replay-overlay-factory-contract.md) | Overlay channel factory contract |
