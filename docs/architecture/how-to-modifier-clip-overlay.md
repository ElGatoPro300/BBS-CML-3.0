# How to use Modifier Clip workspace / `CLIP` scope

> **Status:** Landed — **C0–C5** (`ModifierScope.CLIP`, Film stacks,
> binding `clipId`/`uid`, shared `ModifierChannelOverlay`, workspace category bar,
> two-step binding pick + orphans, in-range playback via `ModifierClipOverlay`,
> HUD content numeric overlays, copy-uid / orphan-delete policy, l10n).  
> **Design:** [modifiers-clip-workspace-blueprint.md](modifiers-clip-workspace-blueprint.md)  
> **Shared overlay idea:** [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)  
> **Authoring types:** [how-to-modifier.md](how-to-modifier.md)

This guide describes the **Clip modifiers** workspace category and domain scope
`ModifierScope.CLIP`: additive **runtime overlays** on numeric tracks of camera
clips that have an embedded keyframe view. It does **not** replace Replay/Properties
on forms/replays, and it is **not** the same system as CameraClip subclasses
(e.g. DollyZoom) that live only as clips on the camera timeline.

---

## What it is

| Context | UI label | How you pick targets |
|---------|----------|----------------------|
| Film Modifiers timeline → category **Clip modifiers** | **Clips** (no scope button) | Two-step pick (below) |
| Film Modifiers timeline → category **Replay modifiers** | Form / Limb / Replay (existing) | Unchanged — see Replay how-to |

Same overlay contract as Replay: sample base → add procedural contribution →
**runtime only** (never insert/rewrite user keys).

Domain scope id: **`clip`**. Replay remains **`replay`** (film label Replay /
form label Properties). Shared math lives in **`ModifierChannelOverlay`**;
Clip stack walk + in-range apply is **`ModifierClipOverlay`** (film tick `T`).

Eligible numeric factories (enforced allowlist): **double / float / int / long / bool**.
Pose and shape-keys are deferred for CLIP (Replay may still overlay them).
Color / string / link have no overlay provider and are not bindable.

---

## Workspace categories (film Modifiers timeline)

| Category | Persisted stack | Scopes shown |
|----------|-----------------|--------------|
| **Replay modifiers** | Selected **Replay** `contextModifiers` + maps | Form / Limb / Replay (as today) |
| **Clip modifiers** | **Film**-owned clip stack + maps | Implicit **CLIP** only (no scope button) |

**Landed:** icon category bar on `modifiersTimeline`; Clip Add forces CLIP and
filters `supportsClipModifiers()`. **Add binding…** runs two-step pick (camera
timeline → embed numeric track); orphans resolve via `Clip.uid`.

Deleting a replay must **not** delete clip modifiers (film-owned).

---

## Eligible clips

A clip is a binding candidate when **all** of:

1. It supports an **embedded** keyframe view (`embedView` / equivalent), and  
2. That view exposes at least one **numeric** track (double / float / int / long / bool).

Clips without embed (typical pure CameraClip effects such as DollyZoom) are
**out of scope** for this feature — they remain ordinary camera clips.

---

## Film workflow

1. Open film **Modifiers** timeline; select category **Clip modifiers**.
2. Add a type that supports clip overlays (default: any type that supports Replay,
   unless it opts out — see [how-to-modifier.md](how-to-modifier.md)).
3. Click **Add binding…** and complete the **two-step pick** (next section).
4. Key envelope / amount / binding weights on the **modifiers** timeline; those
   keys control *when* strength changes (`FILM_CLIP` maps).
5. Scrub/play the film: overlay applies only while the playhead is **inside that
   clip’s tick range**. Outside → no active target for that binding.

Binding chrome: show clip **display name** when available; missing clip or track
→ **orphan** (red) with tooltip inviting a manual rebind. Bindings are **not**
auto-deleted when the clip is removed (same spirit as Replay orphans).

### Copy / split policy

`Clip.copy()` / breakdown **clears** `uid`. The copy is a new identity; existing
CLIP bindings keep pointing at the source clip (or become orphan if that source
is gone). Rebind manually if the copy should be targeted.

---

## Add binding pick UX

Same spirit as Replay “click a sheet to bind”, but the host is the **camera clips**
timeline + embed view — not a floating list of all tracks.

1. User clicks **Add binding…** on a Clip-workspace modifier.
2. Film focuses / opens the **camera clips** timeline (interaction mode / banner
   + Esc / Cancel, analogous to Replay track-pick).
3. User selects a clip that is **eligible** (embed + ≥1 numeric track). Ineligible
   clips stay non-pickable or show a clear refusal (no silent no-op).
4. That clip’s **embedded keyframe view** opens (`embedView`).
5. User clicks a **numeric** sheet/track in the embed → binding is appended with
   **clip id** + `targetPath` (+ default channels as for Replay scalar/named).
6. Interaction ends; Modifiers inspector / timeline stays the authoring home for
   weights and keys.

Do **not** replace this with a flat overlay list of every clip track unless a
later product decision explicitly says so. The camera timeline + embed is the
canonical discoverability path.

---

## Binding model

| Field | Role |
|-------|------|
| `bindingId` | Stable id |
| `kind` | `clip_numeric_track` |
| `clipId` | Stable camera-clip identity (`Clip.uid`) |
| `targetPath` | Embedded track path |
| `channels` | Numeric channel ids (same spirit as Replay) |

---

## Frontier: CameraClip “modifiers” vs this stack

| System | What it is |
|--------|------------|
| **Clip modifiers workspace** | BBS modifier stack on **Film**; overlays channels of embeddable clips |
| **`mchorse.bbs_mod.camera.clips.modifiers.*`** | CameraClip subclasses on the camera timeline (DollyZoom, etc.) |

Do **not** merge these systems in MVP. If a CameraClip later gains an embed +
numeric tracks, it may become a **candidate target** for CLIP bindings; it does
not automatically become a `Modifier` instance.

---

## Author checklist (types)

1. Support channel overlay via `ModifierScope.REPLAY` and/or `CLIP` as designed in C0–C1.
2. Default: `supportsClipModifiers()` is true when Replay is supported; override
   **`false`** for exceptions and document why in the type’s feasibility note.
3. Overlay runtime only; no key writes from evaluate/apply.
4. Localize any new UI keys in every supported locale.

---

## Related code

| Area | Entry |
|------|--------|
| Scope | `ModifierScope.CLIP` |
| Film persistence | `Film.clipModifiers`, `Film.clipModifierKeyframes` |
| Shared overlay math | `ModifierChannelOverlay` |
| Clip playback | `ModifierClipOverlay` (in-range, `FILM_CLIP`) |
| Eligibility | `ModifierClipBindingEligibility` + `IOverlayChannelProvider` |
| UI category | Modifiers timeline category bar (Replay \| Clips) |
