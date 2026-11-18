# Action Overlay modifier — blueprint

> **Status:** **AO0 ✅ (read-only, findings in section 9), AO1 ✅ (type, gate, data, merge; section 11), AO2 ✅ (apply in the render; section 12; in-game verification pending: the track cannot be keyed until AO3).** Design signed off in conversation, revised by AO0 where marked; AO3 onwards not implemented. Phases **AO0–AO7** (AO5 is AO5a + AO5b).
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
| D-A10 | **Different config per copy (signed off after AO0).** A rule that reads the instance of a copy (`index`, `t`, `copy.time`) can give that copy another resolved config than the original's at the same instant. Since copies do not have an `Animator` (section 9, item 1), a copy whose resolved config **differs** from the original's is drawn with a **variant `Animator`**: one per distinct resolved config, owned by the form's renderer, so copies with an equal config share it and the ones that do not differ keep the baked pose (no cost when no rule is used). Works the same for Trail and Array (both are `CopyGenerator`). Details, cost and cap are settled in AO5a before AO5b builds it. Order against the generator follows D-V8: an overlay **before** the generator is part of what is copied (cheap case); an overlay **after** it with a rule on the instance is the per-copy case. |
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
| **AO0** ✅ | **Medium** (read-only) | (1) Does each Trail copy have its own `Animator`, and how does `ModelFormRenderer:272` run per copy? (2) Cost and behaviour of changing the resolved config in the middle of playback (fades, `tick`, restart of the playback). (3) Can Variables rules write an **integer index** for the animation name (and what about `syncGroup` / `bones`)? Is the animation order stable? (4) Where the list of slots comes from (standard, model, mob forms). (5) How the editor (`UIActionsConfigEditor`) can show a per-field check and `<none>` per slot. (6) Hosts: animation states, form editor, live forms (does `form.actions` exist there and what applies it). (7) Backwards compatibility of the factory's data with a field set. | Each question answered in this file and the table of limits filled. |
| **AO1** ✅ | **Medium** | Type `bbs:overlay_actions`, gate (replay and state), data (the keyed partial `ActionsConfig` with its marked-field set), `ActionOverlayMath` with its check. No render and no UI yet. | Check passes: neutral cases, field-wise merge, two overlays in order, data round trip. |
| **AO2** ✅ | **High** | Apply in the render: the extra layer over `resolve`, stack order, the film playback and the copy of a Trail (both sides of a Trail). | A slot changed by the overlay plays in a film; none of the other slots change; the order against the original track is as D-A4 says. |
| **AO3** ⬜ | **High** | Panel and timeline: foldable slots, check per field, `<none>`, envelope, "?" catalog entry, strings in the 22 languages. | The user can key a partial override in the modifier timeline and it saves and reloads. |
| **AO4** ⬜ | **High** | Variables: family `action.<slot>.<field>`, picker (OV4), the per-copy case ("from time x the copies use this animation"), and the animation index (P-A1) if AO0 allows it. | A rule changes `speed` and the animation of a slot, per copy after a Trail. |
| **AO5a** ⬜ | **Medium** (read-only, wide) | Design of the per-copy config (D-A10), before any code: how a copy with its own config gets a solved pose (a **variant `Animator`** per distinct resolved config, owned by the renderer); how it keeps its own clock between frames (ticking, fades, `tick` start); how it combines with the delay of the copy (a bake per variant, or a live pose); IK and physics per variant; the cap and the cost with 8 copies and 100 bones; Trail and Array both; mob forms excluded. Written in this file with a table of limits. | Each question answered in section 10 and the cost measured or bounded. |
| **AO5b** ⬜ | **Very high** | Build D-A10: resolve the config of **each copy** (rules read its instance: `index`, `t`, `copy.time`), group copies by equal config, draw the ones that differ with a variant `Animator`, the rest keep the baked pose. Same for Trail and Array. | A rule on `index` gives copy 3 another animation or speed than the original, in a Trail and in an Array, and copies with equal config share one variant. |
| **AO6** ⬜ | **Medium** | Hosts: animation states (as OV8a/b) and the form editor; **static variant** for live forms (one fixed partial config, no keys, no rules) only if its cost is low. | The decided hosts evaluate the overlay; the limits are written. |
| **AO7** ⬜ | **Low** | Closure: verification checklist, rows in `how-to-modifier.md`, README line, table of limits. | Checklist verified. |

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
| L-A6 | Per-copy `Animator`. | AO0: the copies do not have one (section 9, item 1). Settled by D-A10: variant animators per distinct config, in AO5a / AO5b. |
| L-A10 | Cost of the variants. | Each distinct config is one more solved pose per frame (animation, IK, physics). AO5a bounds it with a cap on variants (copies past the cap keep the baked pose) and measures it with 8 copies and a rig of 100 bones. |
| L-A11 | A variant and a copy delay together. | A copy with its own config and a delay needs the variant's pose at the past time (a bake per variant) or a live pose; decided in AO5a. |

**Open points for the user (to settle before AO2 / AO4):**
- **P-A1 ✅ (AO0):** the animation by index through a rule is viable as an **INT index into the model's animations sorted by name**, 0 = no animation (section 9, item 3).
- **P-A2:** whether the static variant for live forms (AO5) is wanted; AO0 says it is cheap for the merge, but the form stack gate has to open for this one type (section 9, item 6).
- **P-A3 ✅ (decided by the user):** v1 **includes a different config per copy through rules** (D-A10), not only "the original changes and each copy shows it with its own delay". The cheap case stays as the base (D-A8) and the per-copy case is built on top of it in AO5a / AO5b.

## 9. AO0 findings (read-only)

Nothing was changed in the source. Answers to the seven questions, with the code that backs each.

1. **Copies of a Trail and of an Array (the same path).** `TrailModifier` and `ArrayModifier` both implement `CopyGenerator` and share one draw path (`CopyAdapters`, `CopyLiveRenderer`, `CopyPreviewRenderer`, `ArrayPlanner` producing `CopyInstance`s). A copy is **the same form drawn again with the same `ModelFormRenderer`**: there is **one `Animator` per renderer, never one per copy**. In `ModelFormWorldDraw#render3D`, a copy takes `context.bakedPoses.get(form)` and applies the **baked pose of the original at an earlier time** (`TrailPoseBake`, armed by `CopyAdapters#armBake`), with "no new animation, IK or physics step"; the original solves its pose normally and records it. The Array default is the same: the copy is the form as it is now with its pose "k * delay ticks behind" (a live baked pose). Consequences: (a) an overlay applied to the **original's** config makes every copy show it **at its own delay** (copy k switches when its delayed time passes x), because the bake already holds the original's solved pose; (b) a copy cannot have a **different** config from the original at the same instant (a rule on `index` or `t` that wants copy 3 to run another animation): that would need an extra solved pose per distinct config, i.e. a second `Animator` per copy. That is the open point **P-A3**.
2. **Config change in the middle of playback.** `ModelFormRenderer#ensureAnimator` (called by `tick`, by `ModelFormWorldDraw#render3D` and by the UI preview) resolves `model.actions + form.actions` through `AnimationConfigResolver` (cached while the inputs are equal), compares with `lastConfigs` and, if it changed, calls `Animator#setup(model, config, fade = true)`. `setup` re-creates every role with `ActionPlaybackFactory#create(previous, ...)`: **when the animation of the role is the same, the old `ActionPlayback` is kept and only reconfigured** (speed, fade, loop...), so playback does not restart; a different animation makes a new playback, and the active role is re-set (it fades with `fade`). So a step change of a field is safe and cheap. **Hazard found:** `ensureAnimator` also runs during a **copy draw**, where the modifier frame is shifted in time (`ShiftedFrames`, `frame.hold(true)`). If the overlay were merged from the frame there, each copy would feed a different config to the one `Animator` of the form and thrash it. The merge must read the frame **only when it is not held** (`ModifierPlaybackFrame#isHeld` exists), so a copy draw leaves the animator alone.
3. **Variables and the animation name.** Rule values are numeric (`ExposedVariable.ValueType`: FLOAT, INT, BOOL, COLOR, ENUM, SET); there is **no string type**. So `speed`, `fade`, `fadeOut`, `tick`, `priority` (FLOAT / INT) and `loop`, `smooth`, `interruptible` (BOOL) work as they are. The name can be driven by an **INT index** (ENUM takes a static option list per variable, which does not fit a model-dependent list). `Animations` keeps its animations in a **`HashMap`** (no stable order); the editor list is the **names sorted**, with "none" first (`UIActionsConfigEditor#setConfigs`: the empty name means "no animation", and index 0 sets it). Decision: the index is the position in that **sorted-by-name list, 0 = no animation**, which is stable while the set of names of the model does not change (renaming or adding an animation shifts later indices: limit L-A5). `syncGroup` and `bones` are strings and **stay key-only** (no rule target in v1).
4. **Where the slots come from.** `Animator#getActions` lists the standard roles (`idle`, `running`, `sprinting`, `crouching`, `crouching_idle`, `dying`, `falling`, `swipe`, `jump`, `jump_alt`, `hurt`, `land`, `shoot`, `consume`, `base_pre`, `base_post`), `PlayerActionSelector.EXTRA_ACTIONS` and every extra configured name. The editor uses exactly that list, so the overlay editor and the variable family can use it too. Mob forms have no `ModelForm#actions` (D-A9).
5. **The editor.** `UIActionsConfigEditor` edits one `ActionsConfig` in place: a searchable slot list, a searchable animation list (index 0 "none" = empty name = **a disabled slot**), and trackpads / toggles / textboxes for `loop`, `speed`, `fade`, `tick`, `fadeOut`, `smooth`, `interruptible`, `priority`, `syncGroup`, `bones`; "reset" removes the slot (= inherit). It has **no per-field marker**. The overlay needs a variant with a check per field (marked = overridden) and a way to tell "slot absent" from "slot present with no marked field". Note the two different "none": in the animation list it means **no animation** (the slot is switched off); in the overlay, a field that is **not marked** means **inherit**. The panel must show both clearly.
6. **Hosts.** The merge point is `ensureAnimator`, which reads the modifier frame (`form.modifierPlayback`, explicit in a film replay and in an animation state, `FORM_DEFAULTS` otherwise). So the film and the animation states (the frame armed by `StatePlayer`, OV8a/b) work with the same hook, and the held-frame rule of item 2 keeps copies out of it. The form editor and live forms have no keyframe maps, so only a **static** value could apply there, and that needs the gate of the `FORM` stack opened for this type (D-V2 refuses Overlays in `form.modifiers` today).
7. **Data compatibility (revises D-A1 and D-A3).** `ActionsConfigKeyframeFactory` and `ActionsConfig#toData` **cannot carry a partial config**: a slot equal to the defaults is written as a bare string (its name) and read back as a full config with default fields, and a field cannot be "absent". So the Action Overlay gets **its own value type and factory**, a sibling of `ACTIONS_CONFIG`: a map slot → patch, where a patch is a map that holds **only the marked fields** (**the presence of a field is its mark**, so there is no separate field set to keep in sync, and "marked and equal to the default" is representable). The step interpolation (return the previous key) is copied. The existing factory and every saved film stay untouched.

**What changes in the design above.** D-A1: one keyed channel, but of a **new factory** (`ACTIONS_OVERLAY`), not `ACTIONS_CONFIG`. D-A3: the mark is the presence of the field in the patch (no extra set). D-A6: the index is into the sorted names, 0 = no animation. D-A8: the "carried by the original" case is the cheap base (item 1); per-copy different configs are now D-A10 (P-A3 decided: included), built in AO5a / AO5b. AO2 adds the held-frame rule of item 2. The phases after AO4 are renumbered (AO5a, AO5b, AO6 hosts, AO7 closure).

**Limits found.** (L-A5) is confirmed: the index shifts when the model's animations change. (L-A7) `syncGroup` and `bones` cannot be rule targets (strings). (L-A8) Copies show the overlay with their own delay but cannot differ from the original at the same instant (P-A3). (L-A9) The animation "none" (no animation) and the overlay "not marked" are different things and the UI must say so.

## 11. AO1 — what was built (type, gate, data, merge)

No render and no UI yet. Everything is domain (`src/main`, no `net.minecraft`) except the strings.

- **Value of a key** (`cubic/animation/`): `ActionConfigPatch` (the fields of one slot, each `null` = not marked; a set field is marked even when it equals the default; an empty name is a mark that switches the slot off) and `ActionsOverlay` (slot → patch; a slot with no marked field is kept as it is and changes nothing). The mark is the **presence of the key** in the data, so a patch only writes what it marks (`fade_out` and `sync_group` use the same keys as `ActionConfig`).
- **Factory:** `ActionsOverlayKeyframeFactory` (`KeyframeFactories.ACTIONS_OVERLAY`, type key `actions_overlay`), a sibling of `ACTIONS_CONFIG` (untouched). Step interpolation: it returns the previous key.
- **Merge:** `ActionOverlayMath.merge(base, overlay)` and `merge(base, List<overlay>)`: the config below is copied, and for each slot with a non-empty patch the slot below (or the default one of its role when the layer below does not list it) gets the marked fields. The config below is never changed; an empty overlay or a `null` changes nothing; of two overlays the last one wins on the field both mark.
- **Track:** `OverlayActionsTrack` (path `instances/<id>/<bank>/actions`, `channelOf`, `valueAt`). `valueAt` reads the key before the tick, and **the first key before it**, as every channel (and the actions track of a form) does; no track or no key is `<none>`.
- **Type:** `OverlayActionsModifier` + `OverlayActionsModifierType` (`bbs:overlay_actions`), registered in `BuiltInModifierTypes`. Category Overlay, scope **Form** only, `supportsStack` = `kind.hostsOverlays()` (film replay and animation state), `evaluateFormSupport` OK only for the model form (`bbs:model`), the notice otherwise (D-A9). **No envelope** (the values are steps, so there is nothing to weigh: a small revision of section 4); the only animatable parameter is `enabled`, the package row, through `OverlayActionsVariables` (`enabled`, the one variable until the Variables phase adds the `action.<slot>.<field>` family).
- **Strings:** one key, `bbs.ui.forms.editors.modifiers.var.overlay_actions.param.description` (the description of the switch), in the **22 languages**, with the word each language already uses for "actions". Not reviewed by a native speaker; the least certain are Thai, Urdu, Azerbaijani, Hungarian, Vietnamese, Persian, Hebrew and Arabic. The type name, description and the panel strings come with AO3.
- **Check:** `python tools/check_action_overlay.py` (`ActionOverlayCheck`): patch and merge rules, the data round trip (the mark survives, also a mark equal to the default; an unwritten field is not marked), the factory (steps, empty value, registration, the other factory untouched), the track in the keyframe maps (steps, first key before the tick, save and load) and the type (registered, Form scope, no envelope, gate per stack kind, support per form). `check_modifier_stack_gate` (generic over the Overlay category), `check_modifier_type_contract` (now passes for all types), `check_overlay_pose`, `check_overlay_transform`, `check_overlay_transform_rules`, `check_rule_target_tree` and `check_rule_value_types` still pass. `python tools/organize_imports.py` and `python tools/organize_lang.py` leave nothing to update; `--parity` reports no key of this change (its existing mismatches come from before).

**Limits.** (L-A12) Until AO3 the type has **no client descriptor**: it shows in the Overlay tab of a replay with its raw id and the generic icon, and adding it opens no panel (the UI is null-safe about it, as it already is for any type without a descriptor). It evaluates nothing until AO2. (L-A13) The envelope is not supported (D-A2 steps): a rule cannot fade it; `enabled` is the switch. (L-A14) `evaluateFormSupport` uses the form type id `bbs:model` as a string, as the capabilities carry no flag for "has actions"; if more forms get an `actions` property, it needs a flag in `FormCapabilities`.

**Still to see in the game:** nothing visible yet; the Overlay tab of a film replay lists the type (raw id). The rest is checked by `ActionOverlayCheck`.

## 12. AO2 — what was built (apply in the render)

- **Applier (domain):** `OverlayActionsApplier.apply(base, formStack, contextStack, context, maps, tick, instance)`. It returns `base` itself when nothing applies (no context stack, no overlay in it, no keys of a host, all muted or off, nothing marked); otherwise it prepares the rules of the tick (`ModifierRuleHost#prepareForInstance`, as the pose walk does, so a rule on `enabled` works), reads the overlays **in the order of the walk** (`ModifierEvaluationOrder#merge`), drops the muted and switched-off ones, takes the key of each track at the tick (`OverlayActionsTrack#valueAt`) and merges them over the config with `ActionOverlayMath` (the later overlay wins on the fields both mark). `hasOverlay(stack)` is the cheap test that lets a form without an overlay skip all of it.
- **Hook:** `ModelFormRenderer#ensureAnimator` merges the overlays over `model defaults + form.actions` (`withActionOverlays`), before the existing comparison with `lastConfigs`, so a change goes through the same `Animator#setup(..., fade = true)` as a change of the actions track: an unchanged animation keeps its playback and only reconfigures, a different one fades (AO0, item 2). The merge runs only for a frame armed with keys (`isExplicit`: a film replay or an animation state) and only for the **root** form of the tree (the stack belongs to its owner, as the Form scope of the Pose Overlay does); a nested body-part form, the form editor and a live entity get nothing.
- **Held frame (AO0 hazard):** while a Trail or Array copy is drawn the frame is held and shifted in time; `ensureAnimator` now **returns early in that case** (the animator exists and the model did not change), so a copy draw never feeds another config to the one `Animator` of the form. This is a behaviour change for held frames only: the config could not differ there before (the actions property has no overlay provider).
- **Copies:** the overlay is part of the config of the **original**, which solves its pose with it and records it; the copies replay that pose with their own delay (copy k switches when its delayed time passes the key). **The two sides of a Trail behave the same in this phase:** an overlay before or after the generator is read at the time of the original, because a baked pose cannot take a config on top; a different config per copy (a rule on `index`, `t`, `copy.time`) is D-A10, AO5a / AO5b.
- **Check:** `ActionOverlayCheck` now also covers the applier: no overlay, no keys, no host keys, no context stack, a keyed overlay, the config below untouched, muted, switched off, two overlays and the order of the stack, a key with no slot (`<none>`: the layer below rules again), and a rule on the switch. `check_action_track` (config changes without advancing a tick), `check_modifier_stack_gate`, `check_modifier_type_contract`, `check_overlay_pose`, `check_overlay_transform_rules`, `check_trail_phases`, `check_result_pose_deltas` and `check_replay_order` still pass. The hook in the renderer itself needs the game.

**Limits.** (L-A15) There is **no way to key the track yet** (no panel or sheet until AO3), so nothing can be seen in the game. (L-A16) The overlay is read at the tick of the frame; the fade of an animation state (`blend`) is not used because the values are steps. (L-A17) A form nested as a body part gets no overlay from the stack of the replay (owner only); the Limb scope does not exist for this type. (L-A18) Each call of `ensureAnimator` with an active overlay builds a merged config (a few small objects); forms without an overlay pay one scan of the context stack.

**Still to see in the game (from AO3, when the track can be keyed):** a slot overridden in a film replay and in an animation state; the animation of a Trail and of an Array copy switching with its delay; no thrash of the animator while copies draw.
