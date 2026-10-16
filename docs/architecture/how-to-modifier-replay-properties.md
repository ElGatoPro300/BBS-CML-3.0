# How to use Modifier Replay / Properties scope

> **Status:** Landed (blueprint phases **R0–R6**).  
> **Design:** [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md)  
> **Factory overlay contract:** [modifiers-replay-overlay-factory-contract.md](modifiers-replay-overlay-factory-contract.md)  
> **System context:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md)  
> **Authoring new types:** [how-to-modifier.md](how-to-modifier.md)

This is a **product / operator guide** for the third modifier scope (one domain id,
two UI labels). It does not replace Form/Limb transform scopes.

---

## What it is

| Context | UI label | How you pick targets |
|---------|----------|----------------------|
| Film Modifiers timeline / animation-state modifiers | **Replay** | Interaction mode: click a replay property/pose sheet |
| Form editor → Modifiers tab | **Properties** | Overlay list of overlayable form Values |

Same scope id in data: `ModifierScope.REPLAY` (persist alias `properties` → REPLAY).

**Behavior:** additive **overlay only**. Shake (and future types that opt in) sample
the base channel/value for the tick, add a procedural contribution, and write
**runtime** results. They never insert or rewrite user keyframes.

Opt-in per type via `IModifierType.getSupportedScopes()` (Shake includes REPLAY).

---

## When to use which scope

| Goal | Scope |
|------|--------|
| Shake the whole form root transform | **Form** |
| Shake selected bones / body parts | **Limb** |
| Shake a float / bool / shape-key / pose **track or form Value** on top of its keys | **Replay / Properties** |

Form/Limb apply in transform space (`ModifierPosePlayback` + MTI weights).  
Replay/Properties apply after property sampling (`ModifierReplayOverlay`) and/or on
ephemeral pose copies for pose-track bindings.

---

## Film workflow (Replay)

1. Enable experimental modifiers; open the film **Modifiers** timeline for a replay.
2. Select (or add) a Shake instance; cycle **Scope** until **Replay**.
3. Click **Add binding…** — a list of overlayable replay tracks/properties opens
   (needed because the Modifiers dock tab usually hides Channels). Pick an entry to
   append a binding. If Channels is also visible, click-to-pick still works (banner
   + Esc / Cancel).
4. Eligible sheets: float / double / int / long / bool / shape keys / pose (and pose
   bone sheets → pose binding with that bone pre-checked).
5. Expand the binding row:
   - **Phase** trackpad (always shown with a timeline sink; not companion-gated) —
     offsets this binding’s shake wave. See [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md).
   - **Numeric:** channel toggles — scalar `*` shows **Apply** (or **All** when
     several named sub-channels exist); named ids keep their channel name.
   - **Pose:** shared T/R/S mask toggles + bone tree (no body parts) + Phase per
     selected bone (summed with binding Phase + general Phase).
6. Optional weights (companion-gated):
   - Setting **Show companion tracks** + **unfolded** modifier group → **Masks**,
     **Limbs**, and **Bindings** subgroups for **every** chrome scope (empty
     channels included). **Ámbito** weights (`scope/form|limb|replay`) live under
     Masks; binding leaves under Bindings (`replay/<bindingId>/…`).
   - Setting **Auto-fold companion groups by scope** (default on): cycling the
     parent scope button auto-folds those subgroups (overwrites prior fold
     state): Form → Masks↑ Limbs↓ Bindings↓ · Limb → Masks↑ Limbs↑ Bindings↓ ·
     Replay → Masks↓ Limbs↓ Bindings↑. Off → folds stay manual. Scrubbing the
     timeline never changes folds. Inspector chrome still follows the enum.
   - Overlay strength uses `amount × envelope × scope/replay × binding weight`.
     Form/Limb pose MTI and Replay overlay may both apply when their weights are
     non-zero (independent 0…1 multipliers).
   - Cycling the scope button also seeds the chosen scope at **1** and the other
     two at **0**.
   - Companions **off** → no companion subgroups (sheet builder skips
     `appendCompanionSubgroups`; Phase is unaffected).
   - **Folded** group → single weight trackpad on the binding when a channel is on
     (same spirit as folded limb weight).
   - First dope key on an empty weight channel seeds **1** (same as empty-channel
     overlay fallback); drag can still go to **0**.
   - Creating a binding (Replay pick or Clip pick / form Value) inserts weight
     key(s) at **1** on its companion leaves at the playhead.
7. Dope **Phase** subgroup (always built when unfolded, independent of companions)
   lists general `phase`, `phase/bindings/<id>`, and pose `…/bones/<bone>` sheets.

Undo: structural binding list edits and scope changes go through the Value
`preNotify` / film undo handler; companion weight keys and nested `phase/…`
extras (binding / bone Phase) use the keyframe cache/submit path with
`ensureCachedChannels` (same as mask/limb). Inspector binding chrome resyncs
after undo via `resyncFromSink`. Removing a binding (or bake demote strip) also
drops that binding’s `phase/bindings/<id>/**` channels.

Reordering bindings (↑↓ on package inspector sections) updates the **Bindings**
companion track order live (fingerprint includes list order). Shake overlay is
still additive regardless of order; order matters for UX and a future remapper.

---

## Form editor workflow (Properties)

1. Form editor → **Modifiers** tab → select Shake → cycle scope to **Properties**.
2. Click **Add value…** → pick an overlayable path from the list.
3. Same binding chrome as film (fold, reorder, remove, toggles / pose tree).
4. Offline preview uses `FORM_DEFAULTS`: overlays recompute from stored Values each
   frame (no stacking). Animation-state preview uses state maps like film.

There is no film sheet pick in the form stack; bindings are form Values only.

---

## Binding model (short)

Ordered `modifier.replayBindings[]` on the instance:

| Field | Role |
|-------|------|
| `bindingId` | Stable id (reorder ≠ identity) |
| `kind` | `numeric_track` / `pose_track` / `form_value` |
| `targetPath` | Sheet or form property path |
| `channels` | Numeric channel ids or pose mask component ids |
| `bones` | Pose bone names (pose kind only) |

Multiple bindings may share the same `targetPath` (e.g. different bone sets).  
Shake overlays **add**; a future remapper may use top-of-list wins (documented, not
implemented).

Keyframe paths for weights:

```text
instances/<id>/<bank>/replay/<bindingId>/channels/<channelId>
instances/<id>/<bank>/replay/<bindingId>/mask/<componentId>
instances/<id>/<bank>/replay/<bindingId>/bones/<boneName>
```

Shake Phase extras for this binding (sibling family, not under `replay/`):

```text
instances/<id>/<bank>/phase/bindings/<bindingId>
instances/<id>/<bank>/phase/bindings/<bindingId>/bones/<boneName>
```

Bool overlays use threshold **0.5**; ints are rounded after float-space shake.

---

## Orphans

Missing `targetPath` (or unresolved form property for numeric kinds) → red header /
“not found” styling, same spirit as limb orphans. Clear or retarget the binding.

---

## Out of scope (this guide)

**Clip modifiers workspace** / domain scope **`CLIP`** (film-owned stack, bindings
to camera clips with embed + numeric tracks) is a **sibling feature**: same overlay
idea, shared helper planned, distinct scope id and UI category. See
[how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md) and
[modifiers-clip-workspace-blueprint.md](modifiers-clip-workspace-blueprint.md).

Also out of scope here: merging with CameraClip subclasses (DollyZoom, etc.) that
are not embeddable track hosts.

World-space replay root XYZ remains on existing replay tracks, not this scope.

---

## Author checklist (types that want Replay)

1. List `ModifierScope.REPLAY` in `getSupportedScopes()`.
2. Do not overload Form/Limb MTI for Replay — use binding weights / envelope×amount.
3. Overlay runtime only; no key writes from evaluate/apply.
4. Localize any new UI keys in every supported locale.
5. Clip workspace (planned): default opt-in when Replay is supported; override
   `supportsClipModifiers() == false` only for exceptions — see
   [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md).

## Author checklist (new overlayable keyframe factories)

1. `implements IKeyframeFactory<T>, IOverlayChannelProvider`.
2. Implement `listOverlayChannels` / `defaultOverlayChannels` / `readOverlayChannel` /
   `writeOverlayChannel` (see [modifiers-replay-overlay-factory-contract.md](modifiers-replay-overlay-factory-contract.md)).
3. Keep channel id strings stable (bindings + companion tracks key them).
4. Pose-like factories: add mask ids to `KeyframeOverlayChannels.POSE_TRANSFORM_IDS`
   (and matching `ModifierTransformComponent` if UI grouping is needed). Bone apply stays
   outside the provider (partial Pose template).

---

## Related code (orientation)

| Area | Entry |
|------|--------|
| Domain bindings | `ModifierReplayBinding(s)`, `ModifierScope.REPLAY` |
| Runtime | `ModifierReplayOverlay`, `ModifierReplayShakeSample` |
| Shake Phase | [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md), `ModifierPhaseExtras` |
| Film pick | `ModifierReplayBindingPickSession` / wizard → `ModifierTrackPickInteraction` |
| Form pick | `ModifierFormPropertyCandidates`, `ModifierReplayBindingFromFormValue` |
| Inspector | `UIModifierReplayBindingsSection` / `UIModifierReplayBindingRow` |
| Companions | `ModifierReplayCompanionWeights`, `ModifierCompanionTrackGroup.Kind.BINDINGS` |
