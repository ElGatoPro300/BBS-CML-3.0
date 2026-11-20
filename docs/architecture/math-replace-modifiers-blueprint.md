# Math and Replace modifiers — blueprint

> **Status:** **Design agreed in conversation; nothing read in depth or implemented yet.** Phases **MR0–MR6**; MR0 is read-only. Every statement about existing code below is from a first look (names and one read of `ShakeModifier`, `ModifierFormula` and `RemapperClip`) and is **to be confirmed by MR0**.
> Related: [how-to-modifier.md](how-to-modifier.md) (authoring contract, order, variables, "A track that is not a float still belongs to the column"), [overlay-modifiers-blueprint.md](overlay-modifiers-blueprint.md), [action-overlay-modifier-blueprint.md](action-overlay-modifier-blueprint.md) (the last series: the pattern of phases, the column rule, the checks), [modifiers-core-blueprint.md](modifiers-core-blueprint.md).

## 1. Problem

The **Shake** adds a procedural oscillation (`amount`, `speed`, `phase`) to the components of a transform that the user selects, in a scope (Form, Limb, Replay bindings). The oscillation is fixed: there is no way to say "add exactly this value" or "add the result of this formula", and nothing in the stack **replaces** a value instead of adding to it.

## 2. Idea

Two new modifiers that are almost a copy of the Shake, with the oscillation replaced by a **formula**:

- **Math** — evaluates a formula (or parsed values, with variables) and **adds** the result to the base values of the targets of its scope, as the Shake does.
- **Replace** — the same, but the result **replaces** the base values (the envelope blends from the base towards it).

Most of the machinery already exists (the Shake's scopes, component mask, targets, replay bindings and pose walk; the formula compiler of the Math profile with its variables; the overlay maths). The work is mostly wiring, plus the parts that are new: formula keys that can **blend** from one formula to the next, and a **replace** write mode where today everything is additive.

**On the name.** The camera clip `RemapperClip` is **not** a value replacer: its keyed channel (0 to 1) chooses which tick of the clips underneath is applied (`context.applyUnderneath`), so it **remaps time** (slow motion, reverse, freeze, ease in / out of a camera move). The second modifier is therefore called **Replace**, to avoid the confusion; the time function already has its own place (the `time` rule target of the modifiers and the Step Interpolation).

## 3. Decisions (agreed)

| # | Decision |
|---|---|
| D-M1 | **One formula per modifier** (not one per component group). The formula yields the value, or the values, for the components the mask selects (how several values are written in one formula is settled in MR0/MR1: a vector syntax such as `1, 0, 2.5`, or one result applied to every selected component). |
| D-M2 | **Formula keys that blend.** A keyed string field holds the formula. By default the keys work by steps. When the key's interpolation is not constant, the value at a tick is the **blend of the formula of the key before and the formula of the key after** (both evaluated at that tick, mixed by the key's interpolation and its progress). Possible because a formula is evaluated, not interpolated as text; it needs a keyframe factory of its own (a string factory cannot evaluate). |
| D-M3 | **Math is additive**, like the Shake: its value is added to the base values of the other keyframes and tracks. |
| D-M4 | **Replace replaces.** The final value of each targeted component is the value of the formula; the **envelope** is the blend from the base value towards it (0 = base, 1 = the formula). |
| D-M5 | **Replace includes replay tracks and properties in v1** (not only pose and transform). Today the overlays on replay tracks and properties are additive (`ModifierChannelOverlay`, the shake delta of `ModifierReplayOverlay`), so a replace mode of writing is new work (MR4). |
| D-M6 | **Names:** `Math` and `Replace` (display names; type ids `bbs:math` and `bbs:replace`, to confirm against the existing ids). |
| D-M7 | Same **scopes, component mask, targets and replay bindings** as the Shake; same capabilities where the Shake has them (pose, form properties, replay track delta, clip track delta). What differs is stated per type below. |

## 4. Design (to be confirmed by MR0)

**Domain (`src/main`, no `net.minecraft`).**
- `MathModifier` / `ReplaceModifier` with their types registered in `BuiltInModifierTypes` (so `ModifierTypeContractCheck` covers them). They share one **base** (the Shake's structure without the wave): the formula track, the mask, the evaluation of a formula at a tick, the blend between two keys. Math and Replace differ in **one operation**: add or replace-by-weight. That operation lives in one pure helper (the `OverlayMath` family: `add` and `replace`), not in two copies.
- The **formula** is a `ModifierFormula` of the Math profile (compiled once per text, never throws, keeps its error and range for the red mark). Variables available to the formula: the ones of the modifier timeline and the rule formulas (tick, instance, the variables declared by Variables modifiers; the exact list is read in MR0).
- The **keys** are a new factory (a text with evaluation), registered like `actions_overlay`, with the step / blend rule of D-M2. The track is a **child row of the package** (the lesson of the Action Overlay): its id is in `getAnimatableParams()` and `getDopeTrackParams()`, the modifier has a keyable value for it, and the channel is at a plain param path, so the column sync, the key panels and the copy-not-share rule apply without special cases.
- **Evaluation** per target at a tick: read the keys, evaluate one or two formulas, blend, then Math adds / Replace writes by the weight of the target (scope weights, envelope), exactly where the Shake takes its weight.

**Client.** Descriptors and panels like `ShakeModifierClientDescriptor` / `UIShakeModifierPanel`; a text field with the red mark and the error message for the formula (the one the Variables rules use); the folded package key shows the editor of its child key under the inspector, mounted with `UIModifierInspectorFrame#addCompanion` (how-to rule); the unfolded child key shows the factory editor alone.

**Strings.** Every new key in the **22 languages**, reviewed per language; `python tools/organize_lang.py --parity` and `python tools/organize_imports.py` on every phase.

## 5. Phases

One phase per request. "Level" is the effort the phase needs (Low: mechanical; Medium: several known places; High: new behaviour across the walk or the timeline; Very high: new data model plus UI plus several paths).

| Phase | Level | Content | Done when |
|---|---|---|---|
| **MR0** ⬜ | **Medium** (read-only, wide) | (1) How the Shake is built: `ShakePoseApplier`, the component mask, the targets and scopes, the replay bindings, `overlayFormProperties`, `replayTrackDelta`, `clipTrackDelta`, the variables it exposes. (2) The Math profile: `ModifierMathBuilder`, `ModifierFormula`, the validator, which variables a formula can read in the timeline and in a rule, the cost of evaluating per frame and per copy. (3) Where additive writes happen today for **replay tracks and properties** and what a **replace** needs there (`ModifierChannelOverlay`, `ModifierReplayOverlay`, the clip overlay), including the order against other modifiers (stack order, the Blender rule) and a Trail (both sides, per the how-to). (4) How to write one value or several from one formula (vector syntax or one value for all the mask). (5) A key factory with evaluation: where a factory can reach the builder, or whether evaluation stays in the applier. (6) Pose replace: what "the value replaces" means for rotation (Euler / quaternion), scale and pivot in `PoseTransform` and `Transform`. (7) Gate and category: where the types sit in the Add menu, the stack kinds they live in (form, replay, state, clip workspace). | Each question answered in this file and the table of limits filled. |
| **MR1** ⬜ | **Medium** | Data and formula: the base shared by both types, the two types registered, the formula key factory with the step / blend rule, the evaluation of a formula at a tick, `OverlayMath`-style `add` / `replace` helpers. Domain only. | A check proves the evaluation, the blend between two keys, the step case, an invalid formula (evaluates to the neutral value), and the maths of add and replace. |
| **MR2** ⬜ | **High** | **Math** in pose and transform: the pose walk for form and limb targets, scope weights, mask, envelope, order against the Shake and a Trail. | A Math modifier adds the result of its formula to a form and a limb, composes with a Shake in both orders. |
| **MR3** ⬜ | **High** | **Replace** in pose and transform: the replace operation by weight, rotation / scale / pivot semantics from MR0, order and Trail. | A Replace modifier sets the value of its formula on a form and a limb, and the envelope blends from the base. |
| **MR4** ⬜ | **High** | Replay **tracks and properties** for both types (additive for Math, replace-by-weight for Replace) and the clip overlay where the Shake has it. | The same formula drives a replay track or property, added by Math and replaced by Replace. |
| **MR5** ⬜ | **High** | Panel, timeline track (child row of the package, column rule), the formula editor with its red mark, the folded package key editor, the "?" catalog, strings in the 22 languages. | The user can key and blend formulas in the modifier timeline; saves and reloads. |
| **MR6** ⬜ | **Medium** | Variables: what a rule can write (the keyed parameters declared as variables), per-copy behaviour after a Trail; then closure: verification checklist, rows in `how-to-modifier.md`, README line, table of limits. | Checklist verified. |

## 6. Order and variables (contract lines, to fill in MR0)

**Order line.** To be written per the how-to ("Decide the order when you design the modifier"): what each type does before and after a Trail (the time each side is evaluated at, the frame it is applied in), and every path that does not walk the ordered stack. A Replace after another modifier hides what is below it on the same component: the order in the stack decides, as the Blender rule says for the overlays.

**Rules and variables line.** The parameters that are keyed (the formula track, the envelope, `enabled`) and which of them a rule can write: the formula is **text**, so a rule cannot write it (the exemption the Action Overlay track has in the contract check); the envelope and `enabled` are normal targets.

## 7. Verification list (to refine)

1. A Math modifier with a constant formula adds exactly that value to a form and to a limb; with a formula of the tick it moves over time.
2. A Replace modifier with the same formula sets the value; the envelope at 0, 0.5 and 1.
3. Two keys with different formulas: steps by default; with a non-constant interpolation the value blends over the span between them.
4. An invalid formula: red mark in the editor, neutral value at playback, nothing breaks.
5. Order: Math and Replace against a Shake and against each other, both orders; against a Trail, both orders.
6. Replay tracks and properties with Math (added) and Replace (replaced), with and without keys on the track.
7. The column of the timeline: child key and parent key move, delete and insert together (the check of the Action Overlay is the model).
8. Variables rules on the envelope and the switch; formulas that read declared variables.
9. Save and reload a film; undo / redo; language switch of every new string.

## 8. Risks, overlaps and limits

| # | Limit / risk | Note |
|---|---|---|
| L-M1 | The Shake and Math overlap for the cases where a formula of the tick is a wave. | Not a problem: the Shake stays the oscillation; Math is the custom value. |
| L-M2 | A formula is evaluated every frame, per target and per copy. | MR0 measures; compile once per text and cache the result by text. |
| L-M3 | Replace on a replay track or property needs a write mode the overlays do not have. | D-M5; MR0 item 3 settles where it goes. |
| L-M4 | Rotation and scale have no single "replace" (Euler, quaternion, scale is a factor). | MR0 item 6; the result may be per component of the mask, in the units the editor shows. |
| L-M5 | A text track cannot be written by a rule. | Declared, as the exemption of the contract check. |
| L-M6 | Blending two formulas evaluates both at every tick of the span. | Cost only inside a span with a non-constant interpolation. |

**Open points for the user (to settle in MR0 / MR1):**
- **P-M1:** how one formula yields several values (a vector syntax such as `1, 0, 2.5`, or one value for every selected component).
- **P-M2:** the exact variables a formula may read (decided by what the Math profile already exposes).
