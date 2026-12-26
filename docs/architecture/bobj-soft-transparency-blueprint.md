# Soft transparency for BOBJ (emoticon) models — blueprint

> **Status:** **All phases implemented (B0 to B4, sections 8 to 12); in-game verification of B1 and B3 pending (checklist in section 7).** Phases **B0–B4**. Written on `master`; to be ported to the other branches when needed.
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
| D-B4 | **Order inside the same model.** A single mesh has no order of its own, so it reuses what the cubic whole-form entry already does: nearly opaque (>= 0.9) draws once with depth writes (the nearest surface wins); more translucent goes through `SoftFaceReplay` (back faces first, then front faces, `SoftFacePolicy`, setting `softTransparencyBackfaces`). Nothing new to write for this (B0). Concave overlaps (arm in front of torso) stay approximate; documented limit. |
| D-B5 | **No shading per bone is out of scope:** it needs a separate draw per zone. A BOBJ follows the flag of the form. |
| D-B6 | **Hidden vertices:** a vertex whose alpha is ~0 contributes nothing (discarded by alpha), it does not stamp depth. |
| D-B7 | **Only the data that changes is rebuilt:** the per-vertex alpha buffer is recomputed when a bone alpha changes, not every frame; the GPU skinning path is untouched (alpha is a separate attribute buffer, computed on the CPU from the cached per-vertex bone lists that `BOBJSkinning` already builds). |

## 4. Design

**Domain (main, zero `net.minecraft`).** `BOBJVertexAlpha`: from the per-vertex bone indices and weights and an alpha per bone, fills a `float[]` alpha per vertex; reports whether any vertex is below 1 (so the form classifies as soft) and below ~0 (hidden). Covered by a plain-Java check (`tools/check_bobj_soft.py` + `tools/checks/BobjSoftCheck.java`): weights summing to 1, a vertex on two bones, a bone at 0 and at 1, a bone not in the list, cache invalidation.

**Client.**
- `BobjSoftDraw` (new, beside `ModelFormSoftDraw`, which is already 460 lines): the BOBJ branch of `submit`. Builds the entry, captures what the deferred callback needs, runs the back/front passes.
- **Deferred pose (settled in B0).** The model instance, and with it the armature and the VAO, is **shared by every form that uses the same model id**, so at flush time the bones hold whatever the last form posed. `BobjPoseSnapshot` (new, the BOBJ twin of `ModelPoseSnapshot`) captures the transform and flags of every bone at submit and puts them back around the callback, restoring what it found. `armature.setupMatrices()` and `updateMesh` already run inside `ModelInstance#render`, i.e. inside the callback, so nothing else has to be captured.
- `BOBJModelVAO`: an optional per-vertex color/alpha attribute (a buffer bound to `Attributes.COLOR`) used in place of the constant `glVertexAttrib4f(COLOR, ...)` only when the alpha array exists. Check the format under Iris (the VAO already sets Iris attributes).
- `ModelFormRenderer`/pipeline: classification `SoftOpacityPolicy` with the form alpha and the minimum bone alpha, as for cubic.

## 5. Phases

One phase per request.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **B0** ✅ | **Medium** | Read-only: is the BOBJ VAO per form; can the armature change between submit and flush; Iris attribute format for a per-vertex color; which models and loaders exist (`BOBJModelLoader`, emoticons `_simple`); the draw path of each (`ModelInstance#render`, `ModelFormDrawPipeline`). Fix D-B4 and the pose capture in this file. | The risks above are answered with the code. |
| **B1** ✅ | **High** | (a) Pure refactor: move the private `Replay` record out of `ModelFormSoftDraw` into its own class so both draws share it (cubic output unchanged). (b) `BobjPoseSnapshot`. (c) `BobjSoftDraw`: whole-form BOBJ entry (D-B1) with the live draw skipped, the nearly-opaque rule, the face passes of D-B4 and the same gate; UI/picking/shadow unchanged. | A translucent emoticon no longer hides soft forms behind it, sorts against Trail copies and armor, and two forms sharing one emoticon keep their own poses. |
| **B2** ✅ | **Medium** | Bone alpha without drawing yet: `BOBJBone` gets an alpha, `BOBJModel#applyPose` copies it from the pose (the existing TODO), `BOBJVertexAlpha` (domain) + `tools/check_bobj_soft.py`. | The check passes; no visible change. |
| **B3** ✅ | **High** | Per-vertex alpha in `BOBJModelVAO` (a buffer on the `COLOR` attribute used only when some bone is translucent), classification with the minimum bone alpha, `armorAlpha` for BOBJ limbs, test with and without a shader pack. | One bone translucent, the rest opaque, smooth seams, nothing behind erased. |
| **B4** ✅ | **Low** | Closure: checklist below, docs rows, translations if any string is added. | Checklist verified. |

## 6. Risks and limits

- **Pose at flush time.** The armature is shared (section 8), so skipping `BobjPoseSnapshot` would look right with one emoticon and wrong with two copies or two forms of the same model: test with copies.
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

## 8. B0 findings ✅

Read-only phase; no code changed. What the code says:

1. **One BOBJ model per model id, shared.** `ModelFormRenderer.getModel(form)` returns `BBSModClient.getModels().getModel(id)`; `BOBJModel` holds one `BOBJArmature` and one `BOBJModelVAO`, and there is no `copy()` in 3.0 (the per-form copy of 2.2 was not ported). Every form, Trail copy and model block using `emoticons/x` poses the same armature (`resetPose` + `applyPose` before each draw). A deferred draw therefore needs its own pose captured: `BobjPoseSnapshot` (bone `transform` plus the flags), restored around the callback.
2. **The mesh update is already inside the draw.** `ModelInstance#render` (BOBJ branch) runs `armature.setupMatrices()`, `updateMesh` and `vao.render(...)`, so restoring the bones before the callback is enough. `BOBJModelSimpleVAO` (the `_simple` emoticons) deforms through `processData` with state outside the matrices; it reports no pose reuse, so it recomputes every call and works with the same restore. GPU skinning (>= 2048 vertices, not with Iris) is unaffected.
3. **Face passes exist.** `Replay` (private in `ModelFormSoftDraw`), `SoftFaceReplay` and `SoftFacePolicy` already draw back faces then front faces under the setting `softTransparencyBackfaces`, and `ModelInstance` has `culling`. D-B4 reuses them; B1 extracts `Replay` so the 463-line `ModelFormSoftDraw` does not grow.
4. **The draw callbacks are model-agnostic.** `ModelFormDrawPipeline` builds `MeshDraw` / stamp lambdas over `ModelInstance#render`, which already handles BOBJ with the per-bone textures. Only `ModelFormSoftDraw#submit` is cubic-only (`instanceof Model`), so the BOBJ branch is a second implementation behind the same `Request`.
5. **Bone alpha does not exist for BOBJ.** `BOBJBone` has `noshadingOpacity` and `armorOpacity` but no color; `BOBJModel#applyPose` has `// TODO: bone.color.copy(transform.color)`. Cubic `ModelGroup` has `color.a`. B2 adds it.
6. **Vertex data for the alpha is ready.** `CompiledData` stores `boneIndexData` and `weightData` (4 per vertex, -1 / 0 for unused); `BOBJSkinning` already compacts them into per-vertex bone lists. The alpha is one float per vertex computed on the CPU, whichever path skins the geometry.
7. **Per-vertex color is new for these VAOs.** `BOBJModelVAO#render` and the cubic `ModelVAO` set `Attributes.COLOR` (location 1) as a constant with `glVertexAttrib4f`; none of them uses a color array. Iris reads the entity color from the same slot as far as the code shows (the VAO already sets Iris-only attributes next to it), but this cannot be confirmed without running a pack: B3 tests it and falls back to the form alpha if the pack ignores the array.
8. **Loader and variants.** `BOBJModelLoader` builds `BOBJModel(armature, compiledData, simple)` from the first mesh bound to the first armature (`id.startsWith("emoticons")` and `_simple` pick the simple VAO); emoticon animations come from `actions.bobj` and `emotes/*.bobj`. Models with several Blender objects are merged into one mesh, so the per-object split mentioned as an alternative would also need `loadMeshes`.

**Consequence for the plan.** The inner order (old B2) needed no work, so the phases were regrouped: B1 is the form-level entry with the extraction and the snapshot, B2 the bone alpha data, B3 the per-vertex alpha in the VAO. Decisions D-B1 to D-B7 stand; D-B4 and the deferred pose paragraph were updated above.

## 9. B1 implementation notes ✅

- **`SoftReplay`** (package-private record, new file): the former private `Replay` of `ModelFormSoftDraw` and its factory `replayOf`, moved unchanged (`SoftReplay.of(model, stack, soft)`, `run`, `runStamp`). The cubic code only changed the name; `ModelFormSoftDraw` went from 463 to 410 lines.
- **`BobjPoseSnapshot`** (new): captures, for every bone of the armature, the transform (copy), `orient`, `offset`, `visible` and the two flags; `during(draw)` applies it, runs the draw and restores what it found, like `ModelPoseSnapshot` does for cubic groups. The matrices and the skinned mesh are rebuilt inside `ModelInstance#render`, so nothing else is kept.
- **`BobjSoftDraw`** (new): `submit(request, bobj)`. If the gate asks for post-composite (No shading under Iris) the form goes to that queue with the BBS shader program; otherwise, if it is soft (`SoftOpacityPolicy.isSoft`) it goes to the soft queue with the program of the live path. Key = `SoftFlatDraw.eyeDistanceSq` of the draw root; the spec is `SoftDrawSpec.forAlpha` (depth writes from 0.9 up, as the cubic whole-form entry); an opaque No shading form goes first (render depth -1, writes depth) so soft ones are drawn over it. The faces follow the soft policy through `SoftReplay` (back faces first when the setting asks for it). The gate is the same, so UI, picking, the shadow pass and flushes stay live.
- **`ModelFormSoftDraw#submit`:** a `BOBJModel` is handed to `BobjSoftDraw` right after the limb list of the previous form is cleared; the cubic path is untouched.
- **Verified:** compiles (`compileClientJava`), the soft opacity, No shading, shadow dither and soft armor checks pass. Not tested in game (no BOBJ-specific automated check exists in this phase; the pure alpha check comes with B2).
- **To check in game (subset of the B4 list):** an emoticon at alpha 0.5 in front of and behind another soft form; two copies (Trail) or two forms of the same emoticon in different poses (the snapshot case); alpha 0.95 and 1 with No shading on; the form editor preview and picking unchanged; with and without a shader pack.
- **Not done yet:** per-bone alpha (B2, B3); armor alpha for BOBJ limbs is still the form alpha.

## 10. B2 implementation notes ✅

- **`BOBJBone#alpha`** (main, default 1, reset by `reset()`): the alpha of the bone. `BOBJModel#applyPose` copies it from the color alpha of the pose transform, which replaces the old `// TODO: bone.color.copy(...)`; only the alpha is used (a per-vertex tint has no path). `BobjPoseSnapshot` captures and restores it with the rest of the bone state, so a deferred draw sees the alpha of its own pose.
- **`BOBJVertexAlpha`** (main, `bobj` package, pure Java): `boneAlphas(armature, into)` lists the bone alphas by bone index (reusing the array), `isNeutral` says whether any work is needed, `of` gives the alpha of one vertex as `sum(weight * alpha(bone)) / sum(weight)` (weights are normalized because tiny ones are dropped on load; a vertex with no bone, or a bone index outside the list, stays opaque; the result is clamped to 0..1), and `fill` fills a per-vertex array and returns the lowest alpha of the mesh. The lowest vertex alpha, not the lowest bone alpha, is what B3 will give the gate: a translucent bone that deforms no vertex must not turn the form soft.
- **Check:** `tools/check_bobj_soft.py` runs `tools/checks/BobjSoftCheck.java` (needs the full class path, like the skinning check; run after `./gradlew compileClientJava`): opaque bones keep the mesh opaque, one bone, two bones mixed by weight, weights that do not add up to one, a translucent bone that deforms nothing, no bone, an index outside the list, clamping, the bone list from a small armature, and `reset()`. It passes.
- **Visible effect:** none yet. The alpha set on a BOBJ bone in the pose editor now reaches the bone but nothing reads it until B3 (per-vertex alpha in `BOBJModelVAO`, classification and armor).

## 11. B3 implementation notes ✅

- **Per-vertex color in `BOBJModelVAO`.** A color buffer (4 unsigned bytes per vertex, normalized) is bound to `Attributes.COLOR` in the VAO setup but only **enabled** for a draw that has translucent bones; every other draw keeps the constant `glVertexAttrib4f` it had, so a model without translucent bones draws exactly as before. `render` calls `updateVertexAlpha()` (bone alphas of the pose the armature has at that moment, vertex alphas recomputed only when a bone alpha changed) and, when active, `uploadColors`: tint of the draw, alpha of the draw times the alpha of the vertex, re-uploaded only when the bone alphas or the draw color change. Bone picking (a stencil map) keeps the plain color. The simple VAO (`_simple`) inherits all of it.
- **Gate (`BobjSoftDraw`).** The alpha the gate decides with is the alpha of the form times `updateVertexAlpha()`: the lowest alpha of the visible vertices. Vertices at alpha ~0 are drawn, not skipped, and in a draw that writes depth they would punch holes in what is behind, so a mesh with hidden vertices counts as translucent (`BOBJVertexAlpha.gateAlpha`, 0.5 at most): the form takes the soft path and does not write depth. A translucent bone that deforms no vertex changes nothing. In the form editor, previews and picking, where nothing is deferred, the per-vertex alpha is drawn live.
- **Armor.** For a BOBJ rig the limb of an armor slot is the nearest bone, from the anchor up, that deforms the mesh (`BOBJModel#boneDeformsMesh`), and its `alpha` is the limb alpha of `SoftArmorPolicy.armorAlpha`, as for a cubic limb. The armor flags still count on the anchor and its parents.
- **Check:** `tools/check_bobj_soft.py` extended with `lowestVisible` and `gateAlpha` (hidden vertices ignored, hidden zone counts as translucent and never writes depth); it passes, as do the soft opacity, No shading, shadow dither and soft armor checks. Compiles (`compileClientJava`).
- **Limits.** (1) A mesh with some translucent bone is one soft entry: its opaque vertices do not write depth either (below 0.9 gate alpha), unlike a cubic form, whose opaque limbs stay on the live path; they still hide what was drawn before them, but a soft draw sorted nearer than the form's center can show over them. (2) Inner order is the face passes of B1, approximate for concave overlaps. (3) The per-vertex alpha is linear between vertices: a sharp bone edge needs geometry there. (4) Under a shader pack the color array relies on the pack reading the entity color from the same attribute slot as the constant did; not verified without running a pack: if a pack ignores it, the translucent bone is drawn with the form alpha only.
- **To check in game:** one bone at alpha 0.3 with the rest opaque (smooth seam, nothing behind erased); a bone at alpha 0 (hole-free, rest opaque); two bones overlapping a zone; animating the alpha (no flicker); two forms of the same emoticon with different bone alphas; armor on the rig with the armor toggles; form editor preview and picking; with and without a shader pack.

## 12. B4 closure ✅

All phases are implemented. Checks that pass after `./gradlew compileClientJava`: `tools/check_bobj_soft.py` (new), `check_soft_opacity.py`, `check_noshading.py`, `check_shadow_dither.py`, `check_item_use_poses.py`, `check_soft_armor.py`. No string was added (no UI), so there is nothing to translate.

**Behavior, as shipped**
- A BOBJ (emoticon) form with alpha below 1 is **one soft entry**, sorted by the distance of its draw root against every other soft form, Trail copy and armor; it no longer writes depth over what is behind it. The pose of the draw is captured at submit and restored around the deferred draw, so two forms or copies of the same emoticon keep their own poses.
- Inside the entry the faces follow the soft policy (back faces first when `softTransparencyBackfaces` asks for it); from 0.9 up it is one depth-writing draw.
- The color alpha of a bone in the pose reaches the mesh through the vertex weights (`sum(weight * alpha) / sum(weight)`), smooth at the seams. A form with a translucent bone takes the soft path as a whole; a bone at alpha 0 hides its zone without punching holes. Armor on the rig uses the alpha of the nearest deforming bone.
- Models without translucent bones draw exactly as before (the color array is only enabled when needed). UI, picking, the shadow pass and bone picking keep their paths.

**Known limits**
- Inner order for concave overlaps (an arm in front of the torso of the same emoticon) is approximate: one mesh, one sort key.
- A form with a translucent bone is soft as a whole: its opaque vertices do not write depth below a 0.9 gate alpha, unlike a cubic form whose opaque limbs stay live.
- Alpha is linear between vertices; a sharp bone edge needs geometry there.
- Under a shader pack the per-vertex color depends on the pack reading the entity color from the same attribute slot as the constant (not verified without a pack); if it does not, the translucent bone shows the form alpha only.
- No shading per bone is not supported for BOBJ (the form flag applies to all of it); held items and head items follow the form alpha.

**In-game checklist.** The ten points of section 7, with these additions: two forms of the same emoticon in different poses (the snapshot), a bone at alpha 0 with the rest opaque, and the form editor preview with a translucent bone.

## 13. Fixes after the first in-game tests

- **Alpha 0 erased what was behind the form.** A fully transparent form fell to the live path, whose invisible fragments still wrote depth (the model shader only discards by the alpha of the texture). `ModelFormSoftDraw#submit` now draws nothing when the form alpha is hidden (`SoftOpacityPolicy.classify`) outside previews and picking, for BOBJ and cubic models alike; a cubic form whose bones are all hidden does the same in `deferBones` (it used to return `false` and draw the whole mesh live). The editor preview and picking keep the mesh so an invisible form can still be seen and selected there.
- **One-sided soft draws vanished from inside.** With `soft_transparency_backfaces` off (shaders) or a model with culling on (no shaders), back faces are culled, and a camera inside a soft limb only sees back faces of it. `SoftFacePolicy.decide(..., cameraInside)` turns a one-sided draw into a two-sided one while the camera is inside the limb (pure rule, `SoftInside.contains`, covered in `check_soft_opacity.py`). Cubic: each unit knows whether the camera is inside the box of its bone's cubes (`Unit#inside`) and gets its own `SoftReplay`. BOBJ: one mesh, so the bones the camera is inside of (rest-pose box of the vertices each bone dominates, carried by the bone matrix of the pose, `BOBJModelVAO#bonesAround`) get a back-faces-only pass first, drawn with a bone filter over the existing bone ranges (`setBoneFilter`, shared with the per-bone textures), and the usual front-face pass follows; the other limbs keep their back faces culled. The box is a conservative test (the camera may count as inside a limb it is only near, margin 0.02).
- **Not changed:** the setting still only applies with a shader pack, a model with culling on is one-sided without one, and the double-alpha triangles seen when looking at a limb from inside another were not diagnosed (they persist with any alpha); see the discussion about drawing the mesh in zones sorted by distance.
- **A limb made of several bones.** Inside an upper arm the continuation of the tube (the forearm) is made of the vertices of another bone, whose own box does not contain the camera, so its faces stayed culled. `BOBJModelVAO#bonesAround` now also counts the parent and the children of the bones the camera is inside of (`withNeighbors`, one level each way). Face normals were considered and not used: whether a back face belongs to the tube the camera is in cannot be told from its normal alone, and testing it per triangle needs the skinned vertices on the CPU every frame. Limit: with the camera inside a bone with many neighbors (the torso) the back faces of those neighbors are drawn too, as in a two-sided draw.
- **Chains of bones.** One level was not enough (the hand, below the forearm, stayed culled): `withNeighbors` now also follows a chain with no branch, down into the only child of a bone and up through a parent whose only child it is, so the camera inside the upper arm reaches the forearm and the hand without spreading from the torso (many children) to the whole body. If a part of a limb is still culled from inside, the cause is not known yet: candidates are a bone that branches mid-limb, a camera outside the box of every bone (the box is the rest-pose box of the vertices each bone dominates), or faces clipped by the near plane. An exact alternative would decide it per pixel (the nearest face of the mesh is a back face), at the cost of a depth/stencil pass.

## 14. Skin layers and the armor of the emoticons

- **The base of the skin goes first.** The emoticon files mix the triangles of the base and of the outer layer of the skin. The mesh is one draw that writes depth, so a translucent pixel of a sleeve drawn before the arm left the arm undrawn and the world showed through. `BOBJSkinLayers.baseFirst` sorts the triangles when the model loads, after the disk cache, and only for a mesh with as many triangles in each layer of the 64x64 layout.
- **Far faces of the outer layer first.** With no culling the outer layer is drawn in two passes, far faces and then near ones, limb by limb (`BOBJModelVAO.drawLayers`); in one pass the far triangles that came later in the file were missing behind the near ones. A draw that already culls, or a culling chosen per material, keeps its single pass. Limit: where a sleeve goes into the jacket (the wide arms of steve) the order between both stays approximate.
- **The same for the cubic models.** `ModelInstance.renderLimbs` draws the model three times over: its base, then the far and the near faces of its outer layer (`OuterLayerPasses`, shared with the emoticons). `ModelOuterLayers` finds the layer: a cube that wraps another one of its limb, its parent or a sibling. It stays in one draw with culling on, with two-sided groups, in picks, outlines, glints and the shadow pass, on the CPU path, in a model with an order of its own (Mine-imator), and when the bound texture is known to have no translucent pixel (`Texture.isWithoutTranslucency`). Not covered: the `_3d` skins, whose layer is many small cubes.
- **Imported scenes (FBX, glTF).** They have no layer to look for, so `SceneModel.render` goes by the texture: the primitives with no translucent pixel are drawn first, then the far faces of the translucent two-sided ones and then their near faces. A mirrored node turns its winding around. In a pass of the soft queue the culling is the one of the pass (`SoftFaceReplay.isSorting`): a two-sided material used to turn it off and was drawn whole in both passes, more opaque than the form asked for. Limits: a body and a translucent part that share a material are one primitive and are not told apart, and the order between translucent parts that cross stays approximate.
- **Black armor.** `EmoticonArmor` draws after the body turned the lightmap off. It now turns the lightmap and the overlay on for its own draw.
- **Translucent armor.** It follows the opacity only where the form or the bone asks for it (`SoftArmorPolicy.armorAlpha`, per bone and mixed by the weights), where it used to fade with any translucent bone. A translucent piece goes to the soft queue with its pose: its far faces before the body and its near ones after it, or one entry that writes depth from 0.9 up.
- **Not done:** the glint of enchanted armor and the Glint modifier do not reach this armor.
- **To check in game:** a skin with translucent sleeves on the four emoticons, with an arm bent; a helmet and a full set, dyed leather and a trim; the armor toggles of the form and of a limb at alpha 0.5; with and without a shader pack.
