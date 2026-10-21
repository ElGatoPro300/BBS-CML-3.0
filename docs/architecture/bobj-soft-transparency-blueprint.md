# Soft transparency for BOBJ (emoticon) models — blueprint

> **Status:** **Blueprint, awaiting sign-off; nothing implemented.** Phases **B0–B4**. Written on `master`; to be ported to the other branches when needed.
> Related: [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md) (queue, gate, flush), [how-to-soft-transparency.md](how-to-soft-transparency.md), [procedural-poses-and-soft-armor-blueprint.md](procedural-poses-and-soft-armor-blueprint.md) (limb pieces, armor), [draw-order-modifier-blueprint.md](draw-order-modifier-blueprint.md).

## 1. Problem

The soft queue only handles cubic models: `ModelFormSoftDraw#submit` starts with `if (!(request.model().model instanceof Model cubic)) return false;`. A BOBJ model (the emoticons, `models/emoticons/...`, and any Blender `.bobj` rig) therefore always takes the live path: alpha blending with depth writes, no ordering against other soft forms, Trail copies or armor, and a translucent BOBJ hides what is behind it.

Two things are wanted:
1. **The form sorts correctly** against everything else in the queue and does not erase the forms behind it.
2. **A bone with transparency** (like a cubic limb) can be translucent while the rest is opaque, again without erasing what is behind it.

## 2. Why it cannot be done per bone as for cubic models

A BOBJ is **one skinned mesh** (`BOBJModelVAO`, one draw). Every vertex carries up to four bones with weights (`boneIndexData`, `weightData`); there is no geometry that belongs to one bone, so a bone cannot be drawn as a separate queue entry. The granularity of the queue is the **form**. Per-bone transparency is a different mechanism: an **alpha per vertex** derived from the weights.

## 3. Decisions

| # | Decision |
|---|---|
| D-B1 | **One queue entry per BOBJ form** (Trail copies included, with the instance index as tie-break). Key = distance of the draw root, as for the whole-form cubic entry. Same gate (`SoftDrawGate`): UI, picking and the shadow pass stay on their current paths. |
| D-B2 | **Bone alpha becomes a per-vertex alpha:** `alpha(v) = sum(weight_i * alpha(bone_i))` over the (up to 4) bones of the vertex; weights of a vertex sum to 1, so overlapping zones blend instead of conflicting and a seam between two bones fades smoothly. The final alpha is the form alpha times that value, with the same `effectiveAlpha` rule as cubic limbs. |
| D-B3 | **Source of the bone alpha:** the color alpha of the pose transform of the bone. Today `BOBJModel#applyPose` has `// TODO: bone.color.copy(transform.color)`; wiring it (and `BOBJBone#color`) is part of B3. The No shading and armor flags already reach `BOBJBone`. |
| D-B4 | **Order inside the same model.** A single mesh has no order of its own, so: nearly opaque (>= 0.9) draws once with depth writes (the nearest surface wins, as for cubic forms); more translucent draws **back faces first, then front faces** (inverted culling), as the armor layers do, which is correct for the usual closed/convex parts. Concave overlaps (arm in front of torso) stay approximate; documented limit. |
| D-B5 | **No shading per bone is out of scope:** it needs a separate draw per zone. A BOBJ follows the flag of the form. |
| D-B6 | **Hidden vertices:** a vertex whose alpha is ~0 contributes nothing (discarded by alpha), it does not stamp depth. |
| D-B7 | **Only the data that changes is rebuilt:** the per-vertex alpha buffer is recomputed when a bone alpha changes, not every frame; the GPU skinning path is untouched (alpha is a separate attribute buffer, computed on the CPU from the cached per-vertex bone lists that `BOBJSkinning` already builds). |

## 4. Design

**Domain (main, zero `net.minecraft`).** `BOBJVertexAlpha`: from the per-vertex bone indices and weights and an alpha per bone, fills a `float[]` alpha per vertex; reports whether any vertex is below 1 (so the form classifies as soft) and below ~0 (hidden). Covered by a plain-Java check (`tools/check_bobj_soft.py` + `tools/checks/BobjSoftCheck.java`): weights summing to 1, a vertex on two bones, a bone at 0 and at 1, a bone not in the list, cache invalidation.

**Client.**
- `BobjSoftDraw` (new, beside `ModelFormSoftDraw`, which is already 460 lines): the BOBJ branch of `submit`. Builds the entry, captures what the deferred callback needs, runs the back/front passes.
- **Deferred pose.** The callback runs when the queue is flushed, after the form states are undone. Cubic forms capture `ModelPoseSnapshot` (groups only). For BOBJ the armature matrices must still be the ones of this draw at flush time; B0 checks whether the VAO is per form (2.2 notes `BOBJModel.copy()` builds its own armature VAO) and whether anything re-poses it between submit and flush. If not guaranteed, the entry captures the matrices (`armature.matrices`) and `updateMesh` runs inside the callback.
- `BOBJModelVAO`: an optional per-vertex color/alpha attribute (a buffer bound to `Attributes.COLOR`) used in place of the constant `glVertexAttrib4f(COLOR, ...)` only when the alpha array exists. Check the format under Iris (the VAO already sets Iris attributes).
- `ModelFormRenderer`/pipeline: classification `SoftOpacityPolicy` with the form alpha and the minimum bone alpha, as for cubic.

## 5. Phases

One phase per request.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **B0** | **Medium** | Read-only: is the BOBJ VAO per form; can the armature change between submit and flush; Iris attribute format for a per-vertex color; which models and loaders exist (`BOBJModelLoader`, emoticons `_simple`); the draw path of each (`ModelInstance#render`, `ModelFormDrawPipeline`). Fix D-B4 and the pose capture in this file. | The risks above are answered with the code. |
| **B1** | **High** | Whole-form BOBJ entry (D-B1) with the live draw skipped, nearly-opaque rule, Trail tie-break; UI/picking/shadow unchanged. | A translucent emoticon no longer hides soft forms behind it and sorts against Trail copies and armor. |
| **B2** | **Medium** | Inner order (D-B4): back faces, then front faces for the translucent case. | A translucent emoticon shows its inner surfaces plausibly. |
| **B3** | **High** | Bone alpha: wire `BOBJBone` color from the pose, `BOBJVertexAlpha` + check, per-vertex alpha buffer in `BOBJModelVAO`, classification with the bone alpha, armor alpha uses it for BOBJ limbs (`armorAlpha`). | One bone translucent, the rest opaque, with smooth seams. |
| **B4** | **Low** | Closure: checklist below, docs rows, translations if any string is added. | Checklist verified. |

## 6. Risks and limits

- **Pose at flush time** (B0). If the armature is shared or re-posed, the deferred draw would show a wrong pose: the one point that can silently look right in a test and wrong in a film.
- **Concave self-overlap** (D-B4): inner order is approximate.
- **Per-vertex alpha at low vertex density:** a large triangle between two zones interpolates alpha linearly; sharp bone edges need geometry there.
- **Iris/Sodium:** the extra attribute must work with the pack's vertex format; if it cannot, B3 falls back to the form alpha only.
- **Armor and held items** on BOBJ rigs follow the same rules as cubic ones once the bone alpha exists.

## 7. Verification (B4 checklist)

1. Translucent emoticon (alpha 0.5) in front of a soft form, and behind it: neither erases the other.
2. Two copies (Trail) of a BOBJ: correct order between copies.
3. Alpha 0.95: one entry with depth writes; no inner artifacts.
4. Alpha 0.3: back faces then front faces; inner parts visible.
5. One bone at alpha 0.3, the rest opaque: the zone fades, the seam is smooth, nothing behind is erased.
6. Two bones overlapping a zone: the blend is smooth, no popping when one changes.
7. Animate the bone alpha: no flicker; the buffer is rebuilt only on change.
8. Armor on a BOBJ rig with the armor toggles.
9. UI preview, picking and the shadow pass unchanged.
10. With and without a shader pack.
