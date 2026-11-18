# Action Overlay modifier — blueprint

> **Status:** **Design signed off in conversation; no phase implemented yet.** Phases **AO0–AO6**; AO0 is read-only.
> Related: [overlay-modifiers-blueprint.md](overlay-modifiers-blueprint.md) (the Overlay category, gate, Variables picker, pose walk), [how-to-modifier.md](how-to-modifier.md), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) (Trail, Variables, per-copy rules), [modifiers-core-blueprint.md](modifiers-core-blueprint.md).

## 1. Problem

A model form has an **`actions`** property (`ModelForm#actions`, `ValueActionsConfig`): a map from **action slot** (`idle`, `walking`, `running`, `swipe`...) to an `ActionConfig` (animation name, `loop`, `speed`, `fade`, `tick`, `fadeOut`, `smooth`, `interruptible`, `priority`, `syncGroup`, `bones`). In a replay it is a keyed track in the model-related tracks category. `ModelFormRenderer` merges two layers with `ActionsConfig.resolve(model defaults, form override)` and the `Animator` plays the result.

There is no way to change those slots **as a layer in the modifier stack**: with stack order, Variables rules, and per-copy values for the copies of a Trail ("from second X, the copies run this animation").

## 2. Idea

A new **Overlay** type, **Action Overlay**, that adds a **third layer** on top of the existing two:

`model defaults → form actions track → Action Overlay 1 → Action Overlay 2 ...`

It is almost a copy of the original actions track, oriented to the modifier timeline and to Variables. By default every slot is **`<none>`**: the layer below decides. The user only **overrides** what they want, and only the **fields they mark** inside a slot.

## 3. Decisions

| # | Decision |
|---|---|
| D-A1 | **One track, not one per field.** Like the original actions track: **one keyed channel** of `KeyframeFactories.ACTIONS_CONFIG`, stored in the modifier keys of the host (`ModifierKeyframeMaps`, reloaded by factory type key, as the Pose Overlay does). No per-field or per-slot channels. |
| D-A2 | **Step semantics.** `ActionsConfigKeyframeFactory#interpolate` returns the previous key (`a`), so the track works **by steps**. The key before the playhead rules whole; nothing is blended. Going back to `<none>` in a stretch is another key where the slot is absent. |
| D-A3 | **Partial value with marked fields (option A, signed off).** Each key holds a **partial** `ActionsConfig`: a slot that is absent is `<none>`; a slot that is present carries its values **and the set of fields the user marked as overridden**. Only marked fields are merged; the rest stay as the layer below gives them. A marked field may equal the default (so a field can be forced back to a default the model had changed). The editor shows a check per field. Option B (compare with the default) was **rejected** because it cannot force a value equal to the default. |
| D-A4 | **Field-wise merge.** The overlay does **not** replace a whole `ActionConfig`: it replaces the marked fields of the slot below. Overlays compose in stack order (the upper one wins on the fields it marks). Neutral: no key, empty slot, or no marked fields change nothing. |
| D-A5 | **Variables: a family of variables, not tracks.** Every field of every slot is a rule target through a variable family `action.<slot>.<field>` (`IModifierType#getVariableFamilies`, as `limb.<bone>.<param>` of the Pose Overlay and the Shake). A rule writes **on top of what the layers below and the track give**, and a rule on a slot whose key is `<none>` still applies (as a bone with no track still moves in the Pose Overlay). Numbers and booleans (`speed`, `fade`, `tick`, `fadeOut`, `loop`, `smooth`, `interruptible`, `priority`) work with the current rule value types. |
| D-A6 | **Animation by index (to investigate, P-A1).** `action.<slot>.name` would be an **integer index** into the animation list of the model, so a rule can change the animation. AO0 decides if it is viable (stability of the order, models that reload, forms without animations) or if another handle is needed. `syncGroup` and `bones` (strings) follow the same decision. |
| D-A7 | **Gate and category.** Category **Overlay**; film **replay** stack (`supportsStack`) and, as the other Overlays since OV8a, **animation states**. Never the form stack at first (see AO5 for the static variant). |
| D-A8 | **Per-copy behaviour is the point.** A Trail copy must be able to have different slots from the original (D-V8 order rules apply: before the Trail the overlay is part of what is copied; after it, a rule that reads `index` / `t` / `copy.time` can differ per copy). Whether a copy has its own `Animator` is the first thing AO0 reads. |
| D-A9 | **Form support.** Only forms that have `actions` (model forms). On any other form the add is allowed and a notice says there is nothing to drive (advisory, as D-V13). |

## 4. Design

**Domain (`src/main`, no `net.minecraft`).**
- `OverlayActionsModifier` / `OverlayActionsModifierType` registered in `BuiltInModifierTypes` (so `ModifierTypeContractCheck` covers it): the common `enabled` and `envelope` plus the keyed actions track.
- The partial value: the marked-field set per slot is part of the keyframe value (a small immutable `ActionFieldMask` carried by the partial `ActionsConfig`, serialised in `toData` / `fromData` of the factory, **backwards compatible**: an old key without the set is read as "all fields marked" only where the original track uses it, never in an overlay).
- `ActionOverlayMath`: pure helper `merge(ActionsConfig base, ActionsConfig overlay)` field-wise, with a check script in the style of `tools/check_overlay_pose.py`.
- Variable family `OverlayActionsVariables#SLOT` (`action.<slot>.<field>`); the list of slots comes from the standard names plus the model's own (AO0 settles the source).

**Client.**
- Descriptor and panel in `modifiers/types/overlay/` next to the other Overlay types. The track editor reuses `UIActionsConfigKeyframeFactory` / `UIActionsConfigEditor`, extended with a **check per field** and a `<none>` state per slot (AO0 decides whether a variant class is needed).
- The track sheet is built like the Pose Overlay tracks (`ModifierPoseTrackSheets`) but with one sheet.

**Render.**
- One point of merge in `ModelFormRenderer` (the `resolve` call), fed by the stack walk for the form (and the copy being drawn). No change in the `Animator`; AO0 confirms how a changed config rebuilds playback without a stutter (`ActionTrackCheck` covers config changes without advancing a tick).

**Strings.** Every new key in the **22 languages**, reviewed per language; `python tools/organize_lang.py --parity` and `python tools/organize_imports.py` every phase.

## 5. Phases

One phase per request.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **AO0** ⬜ | **Medium** (read-only) | (1) Does each Trail copy have its own `Animator`, and how does `ModelFormRenderer:272` run per copy? (2) Cost and behaviour of changing the resolved config in the middle of playback (fades, `tick`, restart of the playback). (3) Can Variables rules write an **integer index** for the animation name (and what about `syncGroup` / `bones`)? Is the animation order stable? (4) Where the list of slots comes from (standard, model, mob forms). (5) How the editor (`UIActionsConfigEditor`) can show a per-field check and `<none>` per slot. (6) Hosts: animation states, form editor, live forms (does `form.actions` exist there and what applies it). (7) Backwards compatibility of the factory's data with a field set. | Each question answered in this file and the table of limits filled. |
| **AO1** ⬜ | **Medium** | Type `bbs:overlay_actions`, gate (replay and state), data (the keyed partial `ActionsConfig` with its marked-field set), `ActionOverlayMath` with its check. No render and no UI yet. | Check passes: neutral cases, field-wise merge, two overlays in order, data round trip. |
| **AO2** ⬜ | **High** | Apply in the render: the extra layer over `resolve`, stack order, the film playback and the copy of a Trail (both sides of a Trail). | A slot changed by the overlay plays in a film; none of the other slots change; the order against the original track is as D-A4 says. |
| **AO3** ⬜ | **High** | Panel and timeline: foldable slots, check per field, `<none>`, envelope, "?" catalog entry, strings in the 22 languages. | The user can key a partial override in the modifier timeline and it saves and reloads. |
| **AO4** ⬜ | **High** | Variables: family `action.<slot>.<field>`, picker (OV4), the per-copy case ("from time x the copies use this animation"), and the animation index (P-A1) if AO0 allows it. | A rule changes `speed` and the animation of a slot, per copy after a Trail. |
| **AO5** ⬜ | **Medium** | Hosts: animation states (as OV8a/b) and the form editor; **static variant** for live forms (one fixed partial config, no keys, no rules) only if AO0 says it is cheap. | The decided hosts evaluate the overlay; the limits are written. |
| **AO6** ⬜ | **Low** | Closure: verification checklist, rows in `how-to-modifier.md`, README line, table of limits. | Checklist verified. |

## 6. Order and variables (contract lines)

**Order line.**

| Stack (evaluation order) | What the user sees |
|---|---|
| `[Action Overlay, Trail]` | each copy carries the overlay at its own time (the key before the copy's time rules). |
| `[Trail, Action Overlay]` | the overlay acts on the result; with a rule that reads `index` / `t` / `copy.time` the slot can differ per copy (AO0 and AO4 confirm and, if needed, fix the instance context). |

**Rules line.** One value per field per slot per frame. A rule writes over what the layers give. The animation is chosen by index (P-A1). Exposed variables beyond the family: none in v1. Rules apply only where the host gives keyframe maps (films, and states by OV8a).

## 7. Verification list (to refine in AO0)

1. A slot overridden by the overlay in a film, with `<none>` before and after it (back to the original track).
2. Only the marked fields change; a marked field equal to the default still forces it.
3. Two Action Overlays: the upper one wins only on its marked fields.
4. With the original actions track keyed at the same time.
5. With a Trail, both orders, original and copies; a rule from time x.
6. A rule on `speed`, on `fade` and on the animation index.
7. A form without actions: the notice shows and nothing breaks.
8. Saving and reloading a film with the track; an old film without it loads unchanged.
9. Animation state host; form editor preview (AO5).
10. Language switch for every new string.

## 8. Risks, overlaps and limits

| # | Limit / risk | Note |
|---|---|---|
| L-A1 | Live forms without a film have no keys or rules. | At most a static variant (AO5). Same limit as D-V12. |
| L-A2 | Step semantics only. | By `interpolate` of the factory; no blending between keys. |
| L-A3 | The marked-field set is new data in a keyframe value. | Must stay compatible with the factory of the original track (AO0 item 7). |
| L-A4 | Changing the config in the middle of playback may restart or cut an animation. | AO0 item 2; the `fade` field is the existing tool for smoothness. |
| L-A5 | The animation index depends on the order of the model's animations. | P-A1: if the order is not stable, the rule needs another handle or the field is left key-only. |
| L-A6 | Per-copy `Animator`. | D-A8: if the copies share one, AO2 needs per-copy config armed during the copy draw, as `ShiftedFrames` does for the frame. |

**Open points for the user (to settle before AO2 / AO4):**
- **P-A1:** the animation by index through a rule (D-A6): viability decided by AO0.
- **P-A2:** whether the static variant for live forms (AO5) is wanted, once AO0 gives its cost.
