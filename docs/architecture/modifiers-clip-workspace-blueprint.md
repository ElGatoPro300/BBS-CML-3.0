# Modifiers — Clip workspace + `CLIP` scope blueprint

> **Status:** Landed — **C0–C5** (domain + overlay helper + workspace UI + binding pick/orphans + in-range playback + harden/locales).  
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

Shared: ModifierChannelOverlay ✅
  ← used by ModifierReplayOverlay; Clip playback via ModifierClipOverlay ✅
```

`IModifierType` (C0):

```java
default boolean supportsClipModifiers()
{
    return this.supportsScope(ModifierScope.REPLAY);
}
```

CLIP is **not** listed in `getSupportedScopes()` (C0); Clip workspace (C2) forces
scope CLIP when `supportsClipModifiers()` is true.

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

## 5. Runtime sketch (landed C4)

On camera / clip evaluation at film tick `T` (`ModifierClipOverlay`):

1. For each CLIP-scope `ShakeModifier` on `Film.clipModifiers`…
2. For each `CLIP_NUMERIC_TRACK` binding whose `clipId` matches `Clip.uid` and whose
   clip range contains `floor(T)`…
3. Sample base channel → add procedural contribution (`ModifierChannelOverlay`) →
   runtime only (`FILM_CLIP` maps for strength / weights / phase).

No key writes. Strength uses envelope × amount × scope mul (CLIP has no form/limb MTI).
**C1 decision:** CLIP scope mul = `1` (do **not** reuse `scope/replay` path ids). A dedicated
`scope/clip` weight channel remains optional / deferred.

---

## 6. Implementation phases

| Phase | Goal | DoD (summary) |
|-------|------|----------------|
| **C0** | Domain scaffolding | ✅ `ModifierScope.CLIP` + `isChannelOverlay()`; Film `clipModifiers` / `clipModifierKeyframes`; binding `clip_id` + kind `clip_numeric_track`; `IModifierType.supportsClipModifiers()` (default = supports REPLAY). CLIP is **not** listed in `getSupportedScopes()` (avoids inspector cycle); Clip workspace (C2) forces scope CLIP. |
| **C1** | Shared overlay helper | ✅ `ModifierChannelOverlay` (scope mul, channel expand, scaled delta, apply, shake sample); Replay overlay/sample call it; CLIP mul = `1` |
| **C2** | Workspace category UI | ✅ `ModifierFilmWorkspace` + category bar; FilmHost switches `clipModifiers` / maps; Add filters `supportsClipModifiers` and forces CLIP; inspector hides scope cycle in Clip; bindings chrome via `isChannelOverlay()` (Add binding pick = C3) |
| **C3** | Candidates + pick + orphans | ✅ `Clip.uid` + `ClipIdentity`; `ModifierClipBindingPickSession` (select clip → embed → track); `CLIP_NUMERIC_TRACK` write; ineligible notify; orphan red + clip name chrome |
| **C4** | Playback in range | ✅ `ModifierClipOverlay` (film tick `T`, `clip.uid` match, in-range only); wired into Keyframe / Image / Video / Curve / Effects / Remapper apply paths + HUD layout (`HudLayout`); strength via `FILM_CLIP` maps. |
| **C5** | Harden + locales | ✅ Delete clip → orphan red (no scrub); copy/breakdown/`pasteClips` clear `uid`; HUD content scalars via `HudProperty`; Image/Video overlay on uniform+keyed; Effects static overlay; HUD binding uses `channel.getId()` (+ legacy prefix match); scalar allowlist; `binding.clip_orphan` l10n; how-to Landed |

Suggested PR slices: **one phase per PR** when possible. Do not start C2 before C0 lands.

### Open / deferred (non-blocking)

- Whether CLIP instances later get a `scope/clip` weight channel (C1: mul = `1` only).
- **Pose / shape-keys** embed overlays: deferred (Replay may still use them; CLIP pick uses scalar allowlist only).
- **Color / string / link:** no `IOverlayChannelProvider` — not bindable; runtime never overlays them.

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
| [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md) | Operator + author guide (Landed C0–C5) |
| [how-to-modifier.md](how-to-modifier.md) | Type author checklist + opt-out |
| [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md) | Replay/Properties (landed); shared overlay sibling |
| [modifiers-replay-overlay-factory-contract.md](modifiers-replay-overlay-factory-contract.md) | Overlay channel factory contract |
