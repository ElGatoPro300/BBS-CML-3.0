# Draw Order modifier — blueprint

> **Status:** **Blueprint, signed off in conversation, nothing implemented.** To be built **after** `feature/modifiers-and-variables` is merged into the soft-transparency line (this branch has no modifier system, and a capability without a modifier would be dead code). Phases **D0–D4**.
> Related: [procedural-poses-and-soft-armor-blueprint.md](procedural-poses-and-soft-armor-blueprint.md) (soft queue, armor sorting, sections 12–26 and 32), [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md), and, on the modifiers branch, `how-to-modifier.md`, `how-to-modifier-limb-scope.md` and `modifier-effects-architecture-blueprint.md` (capabilities X0–X4).

## 1. Problem

The soft queue draws the semitransparent parts back to front, each unit (a limb piece, a layer of an armor cube, a held item) with one key `SoftSortKey(renderDepth, distanceSq, tieBreak)` computed from a point in eye space. One key per unit cannot be right where two volumes **interpenetrate**: the known case is the top of the chest armor over the head when crouching very close (section 25, limit in section 32). Automatic fixes were tried and discarded (per-face sorting, enclosure rules); what is left is letting the author **choose the order by hand**, per shot, and animate it.

## 2. Idea

A **modifier** (a type in the modifier stack, like Shake or Trail) named **Draw Order**. It picks limbs with the Limb scope selector and, for them, biases the **sort key** of their soft units. It never moves the geometry and never touches the depth buffer: it only changes *when* a soft part is drawn relative to the others.

Not in a pose, not in `PoseTransform`: the parameters live in the modifier, are keyframed in the modifier timeline, and work wherever modifiers work (form editor, film replay, model-block animation state).

## 3. Decisions

| # | Decision |
|---|---|
| D-D1 | **Name:** Draw Order (UI label and tooltip say "order", never "depth"). It is not "Depth sorter": it does not touch the depth buffer and it does not sort by itself, it corrects the order the queue already computes. |
| D-D2 | **Parameters** (all float, keyframeable, continuous): `offset_x`, `offset_y`, `offset_z`, `priority`, and a choice `space`: **Local** (axes of the limb, they turn and scale with it) or **View** (axes of the camera: x right, y up, z toward the camera). |
| D-D3 | **The offset moves the sort point, not the part.** Moving it toward the camera makes the unit sort as nearer, so it is drawn later (in front of its neighbors). View space is stable when orbiting; Local follows the rig. |
| D-D4 | **Priority** is a camera-independent shift of the order **among the units of the same form** (higher = later). Proposed meaning: a bias of `priority` times the depth span of the form's own units, so 1 passes every sibling and does not cross other forms unless they overlap closely. Open until D0 (alternative: lexicographic tier before distance inside a form). |
| D-D5 | **Targets** are the ones of the Limb scope: `limb/<bone>`, `bp/<id>/limb/<bone>`, `self`. The armor anchors (`armor_chest`, `armor_head`, ...) are groups and appear in the same tree, so the bias can target a limb, an armor slot or both. Requirement `BONE_TRANSFORM` (anchors have no geometry), not `LIMB_WITH_GEOMETRY`. |
| D-D6 | **Armor:** a bias on an anchor shifts every layer of that slot together (base back, trims, base front, glint keep their relative order). A bias on a limb shifts its pieces; the armor that dresses it only follows through the ambiguous-neighbor rule of section 24, and that rule must read the **biased** positions of the limb pieces so the two never contradict each other. |
| D-D7 | **Scope:** LIMB. FORM (bias the whole form against other forms of the film) is cheap with the same table and is included only if D0 finds no ordering problem with the film queue. |
| D-D8 | **Combination:** several Draw Order modifiers add (offsets per space, priorities); stack order does not matter. Muted, disabled and envelope are checked by the walk, as for the other modifiers. |
| D-D9 | **Soft only:** opaque parts are ordered by the depth buffer and are not affected. Said in the tooltip and in the "?" catalog of the modifier. |
| D-D10 | **Exposed variables** (required by `how-to-modifier.md`, point 12): writable per instance `offset_x`, `offset_y`, `offset_z`, `priority`; no read-only context. Defaults 0 (no bias). |

## 4. Design

**Domain (main source set, zero `net.minecraft`).** `DrawOrderBias` (record: offset x/y/z, space, priority) and `DrawOrderTable` (target key to the sum of the contributions; reusable, no allocation per frame). Pure functions in a `rendering/soft` policy: `biasedPoint(point, localToEye, bias)` and `biasedKey(key, bias, formSpan)`, covered by `tools/check_draw_order.py` + `tools/checks/DrawOrderCheck.java` (zero offset is the identity, Local follows a rotation, View does not, priorities add, nothing changes with an empty table).

**Capability.** A new small interface next to `IPoseModifier` / `IChannelModifier` / `ICopyModifier`, in the effects package of the modifiers branch: `IDrawOrderModifier#contributeDrawOrder(DrawOrderTable, ModifierEnv)` (name to confirm in D0). The walk that collects it runs where the pose walk runs, with the modifier's own tick, and the result travels in the render context of the form as an optional field (like `drawEffects`; `null` when no Draw Order modifier is in the stack, so the cost for everyone else is one null check).

**Consumers (client).**
- `ModelFormSoftDraw`: when it builds the units of a limb it looks the bone up in the table and shifts the point it sorts by; the same biased points go to `limbsOf` (which the armor reads).
- `SoftArmorDeferred`: the extent of an armor cube applies the bias of its anchor (and of its ancestors up to the limb, as the opacity flag does in section 31) to the center it sorts by, before `SoftArmorPolicy#layerKeySq`.
- Live armor (opaque, not queued) and the depth stamp of nearly opaque forms are untouched.

**Modifier type (client).** Type and descriptor on the model of Shake: Limb selector, the five parameters, "?" catalog, accent color, compatible with forms that have a soft draw (model forms, cubic and BOBJ; others ignore it through the compatibility check).

## 5. Phases

One phase per request. Strings of the modifier in the **22 languages**, real translations reviewed per language, not English copies.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **D0** | **Low** | After the merge, read-only: check the real names and signatures of the capabilities, the walk, the render context and the Limb selector on merged code; settle the meaning of `priority` (D-D4) and FORM scope (D-D7); update this file. | The contract below matches the code. |
| **D1** | **Medium** | `DrawOrderBias`, `DrawOrderTable` and the pure policy + check. No consumer yet. | The check passes. |
| **D2** | **High** | Capability, walk and render-context field; consumers in `ModelFormSoftDraw` and `SoftArmorDeferred`. A test-only contributor proves the order changes without a modifier. | Compiles, checks pass, a debug contributor reorders a limb and an armor slot in game. |
| **D3** | **Medium** | The Draw Order type, descriptor/panel, exposed variables, strings in 22 languages, how-to row. | The modifier can be added and keyframed from the UI. |
| **D4** | **Low** | Closure: checklist below, docs rows. | Checklist verified in game. |

## 6. Risks

- **Trail copies.** Copies re-evaluate the form at their own time; the bias must come from that evaluation, not from the original. Check in D2/D3.
- **Camera dependence.** A fix in View or Local space is right for the shot it was made in; keyframes are the tool for the rest. Documented, not hidden.
- **Large intersections.** One order per unit still cannot be right if two volumes cross through the middle; the modifier only chooses which side is wrong.
- **Held and head-slot items** are queued units too but are not targets in v1 (they follow the form alpha).
- **Unverified assumptions:** this file was written from the docs of the modifiers branch (X0–X4 marked done), not from its code; D0 exists to check them.

## 7. Verification (D4 checklist)

1. Soft chest armor, crouch very close to the camera: the top of the chestplate over the head shows; a Draw Order on `armor_chest` (View, small negative z, or a negative priority) puts it behind the head; the rest of the armor is unchanged.
2. Same with the bias on `torso` or on `head` instead of the anchor: the armor follows only where the neighbor rule applies.
3. Keyframes: the bias ramps from 0 to the value and back; no flicker at the ends.
4. Local vs View: orbit the camera; View keeps the fix, Local turns with the limb.
5. Two modifiers on the same target add; muting one removes its share.
6. Opaque form (or a form with the toggles off): nothing changes.
7. Save and reload a film and a model block: parameters persist.
8. Trail with the form: each copy keeps the bias of its own time.
9. Everything with and without a shader pack; the UI strings in several languages.
