# Soft transparency and Iris improvements — port blueprint (2.2 → 3.0)

> **Status:** **Signed off; S0 ✅, S1 ✅, S2 ✅, S3 ✅, S4a ✅, S4b ✅, S4c ✅, S5 ✅, S5b ✅ (S5b-0 to S5b-5)**, S6 ✅, S7 ✅**. All phases implemented; in-game verification pending. Phases **S0–S7**.
> Related: [iris-sodium-alignment-plan.md](iris-sodium-alignment-plan.md) (Iris gates, hygiene only), [master_color_masks_plan.md](master_color_masks_plan.md) (paint / glow / tint / grade passes and their Iris deferral), [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (Trail copies), [code-organization.md](code-organization.md), [../plans/cml2-to-cml3-port-roadmap.md](../plans/cml2-to-cml3-port-roadmap.md) (rows "Shader / opacity / gamma world prefs" and "Soft transparency backfaces / noshading opaque").
> Functional spec (2.2, read only): `docs/SOFT_OPACITY_FLAT_FORMS.md`, `SOFT_LIMB_BONE_SORT.md`, `LIMB_TRANSPARENCY.md`, `SOFT_OPACITY_FABULOUS.md` and `utils/iris/ShaderOpacityPatch.java` in BBS-CML-EDITION.

## 1. Problem (the reported bug)

A soft (alpha < 1) form, for example a Trail copy, placed in front of a 100 % opaque form makes the opaque form behind it disappear, and nearby copies hide each other.

**Cause in 3.0** (checked in `ModelFormWorldDraw`, `ModelFormDrawPipeline`, `CubicVAORenderer`): the alpha of a form only reaches the vertex color. The draw is the ordinary one, in the middle of the entity pass: depth test on, **depth write on**, blend on, in whatever order the callers happen to draw. So a translucent mesh stamps depth over its whole silhouette; anything drawn **afterwards** that is behind it fails the depth test and is never seen. Trail copies are drawn oldest first and the original last, so the original (and the other copies) vanish behind the nearer soft ones. There is no queue, no sort, no depth policy, and nothing in `src/` mentions post-deferred drawing (`ShaderOpacityPatch` does not exist in 3.0). With Iris there is a second effect: the entity gbuffer pass runs before translucent terrain, fluids and clouds, so soft actors also erase those.

This is not Trail-specific: any soft form, any bone with alpha < 1, and soft Billboard / Block / Structure forms have the same flaw. Trail makes it visible because it creates many overlapping soft meshes.

## 2. How 2.2 solves it (summary of the investigation)

One idea, split over a very large class:

1. **Gate by effective alpha** (`ShaderOpacityPatch.shouldDelayUntilPostDeferred`): soft means `0.001 < alpha < 0.999`, never in the shadow pass, never in UI / inventory / model-block preview (`FormRenderingContext.isLocalPreview`). For a model the alpha used by the gate is `form alpha x min(bone alpha)` (`LIMB_TRANSPARENCY.md`), while the vertices still multiply `form x bone` once.
2. **Do not draw live; enqueue a `Runnable`** with the projection / model-view matrices and fog captured at enqueue time, a **sort key** and a **depth-write flag**.
3. **Flush later**, when the world around it already exists: Iris → `AFTER_TRANSLUCENT` (after fluids; pack clouds already composed); vanilla Fancy → `LAST` (after clouds); vanilla Fabulous → into the translucent framebuffer before the combine; a frame-end safety net.
4. **Sort**: lower `renderDepth` first (film entity order), inside the same depth the farthest first (`distanceSq`, or a look-axis depth in film).
5. **Isolate each entry** (`runEntry`): set matrices (Iris camera or identity for the BBS model shader), depth mask, fog; after it restore blend, color mask, lightmap, shader color, depth mask. Entries must not leak GL state into the next one (this was the cause of the "dark soft limbs" regressions in 2.2).
6. **Per-bone soft** (`limbOnlySoft`): each soft bone is its own entry (sorted back to front). With several soft bones: color pass with depth write off, then a depth-only stamp (color mask off) so fog / overlays still see them.
7. **Flat and block forms** join the same queue with a granularity that matches their cost: Billboard = the face (look-ray hit key), Block = the form, Structure = per block (far to near) plus a solid depth stamp, Extruded = the form. Label and Shape stay live on purpose (a deferred try was reverted: shared text provider state leaked).
8. **Shadow pass**: soft forms are real shadow casters through a Bayer 4x4 **dither discard** in the pack's shadow shader, driven by a `bbs_is_shadow_form` uniform and a per-pack GLSL patch (Complementary, BSL, Photon, Bliss), plus a `shader_shadow_opacity` curve variable. The older pack patches (alpha test, `separateEntityDraws`, properties rewrite) were turned off because they leaked light shafts.
9. **Settings** (category `shader_curves`): `iris_opacity_fix`, `soft_transparency_backfaces`, `noshading_opaque_forms`, `shader_shadow_dither`, `shader_shadow_opacity`.
10. **Accepted limits**: Fabulous without shaders can wash soft-through-soft; no OIT; interpenetrating soft meshes can still sort wrong.

### 2.1 What is wrong with the 2.2 code (do not copy)

| 2.2 problem | 3.0 answer |
|---|---|
| `ShaderOpacityPatch` is 1353 lines and mixes queue, flush scheduling, Iris depth stash for paint, pack name detection, GLSL patching and uniform upload; everything is `static` mutable state | Split by responsibility (see §4); the queue is an **instance** owned by the client, not a static. |
| The same gate / matrix / sort / depth code is repeated inside `ModelFormRenderer` (~3800 lines), `BillboardFormRenderer`, `BlockFormRenderer`, `StructureFormRenderer`, `ItemFormRenderer` | One `SoftDrawPlan` built by one helper; renderers only provide "how to draw me" as a callback. |
| Legacy settings kept "invisible for migration" (`complementaryOpacityFix`, `bslOpacityFix`, `opacity_patches_default_on_migrated`); `isActive()` consults them | None of it is ported; no migration (same rule as X2). |
| `shouldSuppressDepthWrite`, `shouldApplyPackGlslPatches`, `patchPropertiesContents`, `applyAlphaTestOverrides`, `applySeparateEntityDraws` are dead / no-ops | Not ported. |
| Pack GLSL patching is one big `if (contains(...))` chain with string `replace` | Table of small `PackShadowPatch` entries (detect + apply + test sample), one file each or one registry. |
| Depth stash / paint overlay depth sync (≈400 lines) lives in the same class | Belongs to the color-pass executor ([master_color_masks_plan.md](master_color_masks_plan.md)), not to soft opacity. Out of this blueprint unless S5 needs a hook. |
| `LIVE_DEPTH_WRITE_ALPHA = 0.999F` and other magic numbers scattered | One domain `SoftOpacityPolicy`. |

## 3. Decisions

| # | Decision | Recommendation |
|---|---|---|
| S-D1 | **Queue + sort + flush, not "turn depth write off".** Switching depth write off for soft draws alone would stop the disappearing, but gives wrong soft-over-soft order, lets soft actors erase fluids / clouds under Iris and has no per-bone story. The 2.2 model is proven; port its behaviour, not its code. | Port the model. |
| S-D2 | **Domain / adapter split.** Alpha thresholds, effective alpha, sort keys and the comparator are pure Java (no `net.minecraft.*`), testable like the Trail harness. The queue, GL state, matrices, flush events and shaders are client adapters. | As described. |
| S-D3 | **No mutable global state.** The queue and its phase flags live in one `SoftDrawQueue` owned by `BBSModClient` (same pattern as `getTextures()`); renderers receive it through the render context or a getter, not a `static` field. Per-frame reset is called from the world-render events. | Instance, one per client. |
| S-D4 | **One entry point for renderers.** A renderer asks `SoftDrawGate.classify(context, alpha)` → `LIVE | DEFER | SKIP`. On `DEFER` it hands a `SoftDrawPlan` (sort key, depth write, after-fluids, matrix mode Iris/BBS, draw callback) to the queue and returns without drawing. Nothing else about the policy is known by the renderer. | As described. |
| S-D5 | **Iris gates only through `BBSRendering`** (alignment-plan rule). Flush timing for Iris vs vanilla Fancy vs Fabulous is one adapter class (`SoftFlushScheduler`), the only one that knows the three targets. | As described. |
| S-D6 | **Trail copies are not special.** A copy is a form drawn with a lower alpha; the same gate handles it. The copy's instance index may be used as a tie-break key (older copies first) when two entries have the same distance. | As described. |
| S-D7 | **Settings** are a small group, default on: one master "Iris improvements" toggle (the soft queue and its Iris behaviour; replaces 2.2 `iris_opacity_fix`), `soft_transparency_backfaces`, `shader_shadow_dither`, `shader_shadow_opacity`, `noshading_opaque_forms`. All strings in `UIKeys` + language JSON. | Confirm names / grouping (§8). |
| S-D8 | **Ports of pack GLSL patches only for the shadow dither.** The other 2.2 pack rewrites stay dead. | As described. |
| S-D9 | **Fabulous without shaders keeps the 2.2 accepted limitation** (documented; no new compositor). | Accept. |
| S-D10 | **Label and Shape stay live** until a concrete bug is filed (2.2 evidence). | Accept. |

## 4. Design

### 4.1 Domain (`mchorse.bbs_mod.rendering.soft` — name to confirm; pure Java)

| Type | Responsibility |
|---|---|
| `SoftOpacityPolicy` | Constants (`MIN_VISIBLE = 0.001`, `LIVE_DEPTH_WRITE = 0.999`); `classify(alpha)` → `HIDDEN | SOFT | OPAQUE`; `effectiveAlpha(formAlpha, minBoneAlpha)`; "depth write for this alpha". |
| `SoftSortKey` | Value: `renderDepth`, `distanceSq`, `tieBreak`. Static helpers for the keys 2.2 uses: length² on the draw root; `(point − camera) · look`; look-ray ∩ quad (clamped) for billboards. |
| `SoftSortOrder` | The comparator: `renderDepth` ascending, then `distanceSq` descending, then `tieBreak`. One place, unit-tested. |
| `SoftDrawPlan` (domain part) | Immutable data: key, `depthWrite`, `afterFluids`, matrix mode (`IRIS_CAMERA`/`BBS_BAKED`). The draw callback is an adapter field, so the type is split (`SoftDrawSpec` in domain, the callback in the adapter record). |

### 4.2 Adapter (`mchorse.bbs_mod.client.rendering.soft` — client only)

| Type | Responsibility |
|---|---|
| `SoftDrawQueue` | Holds entries of the frame; `submit(plan, draw)`, `drainAfterFluids()`, `drainAll()`; frame begin / end reset. No GL knowledge. |
| `SoftDrawGate` | Context checks the policy cannot know: shadow pass, `isLocalPreview`, picking, flushing-in-progress, setting on/off. Returns the classification. |
| `SoftEntryRunner` | The `runEntry` equivalent: captures matrices / fog at submit, sets them for the entry, depth mask, colour mask, blend, lightmap; always restores (try/finally). One class, ≤ 150 lines. |
| `SoftFlushScheduler` | Hooks the world events and decides **when / where** to flush: Iris after translucent terrain; vanilla Fancy at `LAST`; Fabulous translucent framebuffer before the combine; frame-end safety net. Uses `BBSRendering` gates only. |
| `SoftBoneSubmitter` (S3) | Collects soft bones of a model, one entry per bone, multi-bone depth-stamp policy. |
| `SoftShadowDither` (S6) | Uniform `bbs_is_shadow_form` upload and the shadow GLSL patch registry (`PackShadowPatch` implementations). |

Renderers (`ModelFormWorldDraw`, `BillboardFormRenderer`, `BlockFormRenderer`, …) keep their draw code and gain only the three lines "classify → build plan → submit → return".

### 4.3 Where it plugs in the current 3.0 code

- **Gate and callback:** `ModelFormWorldDraw#render3D` (before `renderModel`) and `ModelFormDrawPipeline#renderGeometry` (the matrix copy and colour pass). The colour effects (`ModelSurfaceColorPass`, `ModelColorEffectsPass`, glow) already set `depthMask(false)`; the deferred callback must run the same passes, so S2 reuses `renderGeometry` as the callback instead of a second draw path.
- **Settings:** `BBSSettings` + the settings overlay panel; the client listeners that reload shaders live in `BBSModClient` (the 2.2 `IrisUtils.reloadShaders()` callback for the dither toggle).
- **GLSL:** `JcppProcessorMixin` already routes `ShaderCurves.processSource`; the dither patch is one more pure `String → String` step in that chain, in its own class.
- **World events:** `BBSModClient` already registers `WorldRenderEvents.AFTER_ENTITIES`; `AFTER_TRANSLUCENT` and `LAST` are added by `SoftFlushScheduler` (one registration method), not inline.

## 5. Phases

Each phase is one request: implement, stop, wait for commit and in-game verification (project rule). Phases are ordered so that the reported bug is fixed as early as possible (**S2**) and every phase leaves the game working.

| Phase | Name | Content | Fixes / delivers | Reasoning |
|---|---|---|---|---|
| **S0** ✅ | Domain + settings + harness | `SoftOpacityPolicy`, `SoftSortKey`, `SoftSortOrder`, the immutable plan spec, a plain-Java check harness (like the Trail ones). `BBSSettings` entries (master "Iris improvements", backfaces, dither, shadow opacity, noshading-opaque) with `UIKeys` + language files and the settings panel rows. No renderer change. | Foundation, testable math. | Low |
| **S1** ✅ | Queue core + flush | `SoftDrawQueue`, `SoftEntryRunner`, `SoftFlushScheduler` with the three flush targets, frame reset, state isolation, `SoftDrawGate`. A debug-only self test draws nothing visible but proves the flush order. Nothing is enqueued by a form yet. | Infrastructure. | High |
| **S2** ✅ | Whole-form soft ModelForm (and Trail copies) | `ModelFormWorldDraw` classifies; soft → plan + `renderGeometry` callback; Iris camera vs BBS matrices; depth write on for the single draw; skip live draw; preview / UI / shadow / picking stay live. Sort key = length² on the draw root (+ film look-axis depth). Trail copies use the same path with the instance index as tie-break. | **The reported bug** (opaque form behind a soft copy; copies hiding each other); soft actors no longer erase fluids / clouds. | Extra |
| **S3** ✅ | Per-bone soft | `effectiveAlpha = form x min(bone)`; limb-only soft (form opaque, some bones soft): opaque bones live, each soft bone a separate entry; multi soft = colour without depth write then depth stamp; hide bones at alpha ≤ 0.001 from the stamp; backfaces setting (`soft_transparency_backfaces`). | Correct soft bones, soft-vs-soft in one actor. | High |
| **S4a** ✅ | Extruded + Billboard | Same contract; Billboard sort key = look-ray hit on the face, no depth write for flats. | Flats and extruded sorted with models. | Medium |
| **S4b** ✅ | Block + Item | Form-level key; glass morph does not punch holes; inventory GUI stays live. | Soft block / item forms. | Medium |
| **S4c** ✅ | Structure | Translucent blocks as a separate layer (VAO cache version bump), soft Structure = per-block back-to-front colour + solid depth stamp, leaves / cutout fixes. Largest phase; may be split in two. | Soft Structure (glass, leaves). | High |
| **S5** ✅ (colour effects) / **S5b** pending (noshading) | Colour effects and noshading | Paint / glow / tint / grade overlays for soft forms follow the deferred path (coordination with [master_color_masks_plan.md](master_color_masks_plan.md)); `noshading_opaque_forms` and per-limb noshading (`PoseTransform` field + UI + serialization). | Overlays correct on soft forms; Iris lighting trade-off. | High |
| **S6** ✅ | Shadow casters (Iris) | `bbs_is_shadow_form` uniform, Bayer dither GLSL patch via a `PackShadowPatch` registry (Complementary, BSL, Photon, Bliss), `shader_shadow_dither` toggle with shader reload, `shader_shadow_opacity` curve variable, shadow-pass behaviour of `BBSRendering.shouldSkipFormInShadowPass`. | Soft forms cast dithered shadows. | High |
| **S7** ✅ | Hardening + docs | Fabulous limitation documented, `how-to` note for form-renderer authors ("how to add a renderer to the soft queue"), smoke checklist run, README / roadmap rows closed, dead-flag audit. | Closure. | Low |

### 5.1 Reasoning level per phase

The last column of the table is the suggested level: **Low** (mechanical, small), **Medium** (clear pattern from an earlier phase), **High** (GL state, timing or cross-system risk), **Extra** (only S2: the central change, where a wrong design costs every later phase).

## 6. Risks and mitigations

| Risk | Mitigation |
|---|---|
| GL state leaks between entries (2.2 "dark soft limbs") | `SoftEntryRunner` restores everything in `finally`; no entry may use the shared text / consumer provider (Label and Shape stay live). |
| Iris `beginTranslucents` flush throws on an unbalanced pose stack | Flush only at `AFTER_TRANSLUCENT` / `LAST`; never push / pop the model-view stack during flush (set / restore). |
| Trail copies enqueue many entries per frame | Entries are small records; sort once per flush; measure with 30+ copies before closing S2. |
| Preview / UI / model block editor draws nothing | `SoftDrawGate` skips deferral for local preview, exactly like the 2.2 contract; checklist item. |
| Fabulous wash | Accepted (S-D9). |
| Pack updates break a dither patch | Each `PackShadowPatch` detects its anchor and returns the source unchanged when absent; documented sample per pack. |
| Colour passes assume live draw | S5 is separate and after S2–S4; until then the existing behaviour for soft forms with paint / glow is verified, not changed. |
| 2.2 quirks copied by accident | Every phase starts from the 2.2 doc rule it ports and states which quirk it deliberately does not carry. |

## 7. Verification (per phase, in game)

Without shaders (Fancy and Fabulous) and with Iris (at least Complementary and BSL; Photon / Bliss for S6), Sodium on:

- Soft Trail copy in front of an opaque form: the opaque form stays visible; copies sort correctly among themselves.
- Soft form in front of / behind water, lava, clouds, other actors: no erasing.
- Opaque forms: unchanged output (depth, lighting).
- Form editor, model-block preview, inventory GUI: still drawn (no queue).
- Shadow pass: no crash, no queue entries (S6: dithered casters).
- Film replay and live; 30+ Trail copies frame time.
- Language switch for new settings (en_us / es_es).

## 8. Open points for the user

1. **Where the settings live and their names:** proposal is the "Iris improvements" master toggle plus the four sub-options listed in S-D7, in the existing shader category of the settings panel. Fine, or another grouping?
2. **Languages:** AGENTS.md asks for all supported languages for each new key; the previous preview work relaxed this (en_us fallback). Which rule applies to S0?
3. **Scope of S4/S5:** do Block / Item / Structure and the colour-effect overlays go in this blueprint run, or only after the ModelForm + Trail result (S0–S3) is verified in game? (Recommended: stop after S3, then decide.)
4. **Package names** `rendering.soft` (domain) and `client.rendering.soft` (adapter), or a different tree?

## 9. S0 implementation notes ✅

- **Domain** (`mchorse.bbs_mod.rendering.soft`, `src/main`, no engine imports): `SoftOpacityPolicy` (thresholds `0.001` / `0.999`, `classify`, `effectiveAlpha`, `minVisibleBoneAlpha` that ignores fully transparent bones, depth and after-fluids rules), `SoftClass`, `SoftMatrixMode`, `SoftSortKey` (record with look depth and the look-ray / face key for billboards), `SoftSortOrder` (the single comparator), `SoftDrawSpec`.
- **Settings:** new category `iris_improvements` (icon `LIGHT`) in `BBSSettings`: `irisImprovements` (master, `enabled`), `softTransparencyBackfaces`, `noshadingOpaqueForms`, `shaderShadowDither`, `shaderShadowOpacity`. **Nothing reads them yet**: they are wired in S2 (master), S3 (backfaces), S5 (noshading) and S6 (dither, shadow opacity), so until then they have no effect.
- **Languages:** the master toggle, the category title and tooltip are written in `en_us` and `es_es` (other languages fall back to English, the relaxed rule). The four sub-options reuse the 2.2 project translations (same wording, new key prefix) in the 19 languages that had them; `az_az` and `he_il` fall back to English. `organize_lang.py` was run; `--parity` reports only the four master keys missing in the other languages, on purpose.
- **Check:** `tools/checks/SoftOpacityCheck.java` (run with `python tools/check_soft_opacity.py` after `compileJava`) covers the policy, the order (render depth, farthest first, tie-break) and the face key (ray hit, clamped, parallel). ALL OK.
- **Not changed:** no renderer, queue or GL code.

## 10. S1 implementation notes ✅

- **Domain:** `SoftBatch<T>` (`rendering.soft`): the frame's entries as plain data, `drain()` returns them once, back to front by `SoftSortOrder`, and equal keys keep submit order. Covered by `SoftOpacityCheck` (ALL OK).
- **Adapter** (`mchorse.bbs_mod.client.rendering.soft`): `SoftDrawQueue` (keeps entries, captures projection, model-view and fog at `submit`, `isFlushing`), `SoftFogSnapshot`, `SoftDrawEntry`, `SoftEntryRunner` (sets the captured matrices, fog, depth mask, blend; always restores colour mask, blend, shader colour, depth mask, fog, lightmap/overlay, matrices in `finally`; model-view is set, never pushed), `SoftFlushScheduler` (Iris: after translucent terrain; Fancy: `LAST` on the main framebuffer; Fabulous: after translucent terrain into the translucent framebuffer, leftovers at `LAST`; frame end as safety net), `SoftDrawGate#shouldDefer(alpha, preview, picking)` (false for previews, picking, a flush in progress, non-soft alpha, the master setting off, outside a world render and in the Iris shadow pass), and `SoftTransparency`, the holder built once in `BBSModClient#getSoftTransparency()`.
- **Hooks:** `BBSRendering#onWorldRenderBegin/End` call the scheduler (frame reset and safety flush); `register()` is called next to `BBSRendering.setup()`.
- **Decision change:** the gate returns a boolean (defer or not), not `LIVE | DEFER | SKIP`: hidden alpha keeps drawing live as before (invisible), so nothing changes for it.
- **Not done on purpose:** no form submits yet (S2), so the queue is always empty and nothing visible changes. `afterFluids` stays on the spec for S5; all entries flush together at the points above. The `BBS_BAKED` mode only resets the model-view to identity; the 2.2 `beginDeferredTranslucentModelPass` equivalent (BBS model shader state) is decided in S2 when the first real draw exists.
- **Verified:** `compileJava` and `compileClientJava` pass; not run in game.

## 11. S2 implementation notes ✅

- **What is deferred:** only the model **mesh** draw (`ModelSurfaceColorPass.render`, so the colour-effect passes travel with it) in `ModelFormDrawPipeline#renderGeometry`. Everything that needs the live pose stays live: the outline capture, the bone-matrix capture used by body parts, items and armor. Body parts are drawn by their own renderers as before.
- **Gate:** `ModelFormSoftDraw#tryDefer` (new, next to the pipeline) asks `SoftDrawGate#shouldDefer(color.a, ui, picking)`; soft means `0.001 < alpha < 0.999`, in a world render, not the Iris shadow pass, not a UI / form editor / inventory draw, not picking, the master setting on. Alpha here is the form alpha only; bone alpha joins in S3.
- **Shared model instance (a 2.2 flaw not carried over):** forms and Trail copies of the same model share one `ModelInstance` and each resets and poses it before drawing, so a draw replayed later would use the last pose. `ModelPoseSnapshot` copies the pose of every group (current transform, colour, lighting, visible, orient, offset) at enqueue and puts it back for the replay, restoring the previous pose afterwards.
- **Replay:** the entry sets what the live path had set: the 12 shader texture slots, the model's culling, lightmap and overlay. Matrices and fog are the ones captured at submit, so the replay is identical in the Iris and in the BBS shader path (`SoftMatrixMode` was removed as unnecessary: the 3.0 draw is fully defined by projection, model-view and stack). Shape keys are copied at enqueue; the colour effects are an immutable record.
- **Sort key:** render depth 0 and the squared eye-space distance of the draw root (`modelView x stack`), farther first, then submit order. Trail copies need no special key: they are ordinary forms at different positions.
- **Not deferred (stay live, as before):** BOBJ and scene models (their pose is not snapshotted yet), items and armor of a soft model, forms inside the form editor, model block preview and inventory, picking and the shadow pass. A BOBJ model with a soft alpha therefore still shows the old behaviour; a snapshot for BOBJ bones is the follow-up if needed.
- **Verification:** `compileJava` and `compileClientJava` pass and the domain check is ALL OK; **not run in game**. This branch is based on `master`, which has no Trail; the Trail case is verified after this work is merged with `feature/modifiers-and-variables`. Test with any soft form (Color alpha below 100 %) in front of an opaque one, with and without Iris, and with the setting off (identical to before).

## 12. S3 implementation notes ✅

- **Domain:** `SoftOpacityPolicy#classifyBone(formAlpha, boneAlpha)` (the product, the value the vertices end up with), `boneColorWritesDepth` / `needsDepthStamp` (one soft bone writes depth with its colour; two or more draw colour without depth and add a depth-only stamp), `SoftFaceMode` + `SoftFacePolicy#decide(iris, backfaces, modelCulling)` (Iris follows `soft_transparency_backfaces`, no shaders follows the model's culling option). Covered by `SoftOpacityCheck`.
- **Adapter (`ModelFormSoftDraw#submit`):** an opaque form with soft bones draws its opaque bones live (soft and fully transparent bones hidden for that pass, so an alpha-0 bone no longer occludes) and queues **one entry per soft bone**, sorted by the eye-space distance of the bone pivot (`CubicRenderer#collectPivotFrames`). With several soft bones: colour entries without depth write, then one depth-only stamp entry (colour mask off) placed right after the nearest bone (same distance, tie-break 1). A soft form (S2) is still one whole entry; form soft + bones soft: the form path wins and bone alpha multiplies in the vertices.
- **Pose per entry:** `ModelPoseSnapshot#restrictVisible` derives a snapshot that draws only one bone (or only the soft ones) from the pose captured once per draw, so N soft bones cost one copy of the pose plus N light derivations.
- **Faces:** the whole-form and the bone replays go through `SoftFaceReplay`: two-sided = back faces then front faces; one-sided = back culled; the winding is flipped for mirrored transforms. This replaces the plain model-culling replay of S2 (soft forms now follow the `soft_transparency_backfaces` setting under Iris, which is therefore wired from this phase).
- **Gate:** `SoftDrawGate#canDefer(preview, picking)` is the frame-level part, so an opaque form pays one check before looking at its bones.
- **Not done:** film look-axis depth key for soft bones (2.2 used it for film entities because relative stacks flip z signs; the eye-space distance here is correct for the draw as submitted, to be revisited only if a film shows wrong soft-vs-soft order); per-bone noshading (S5); BOBJ and scene models.
- **Verified:** `compileJava` and `compileClientJava` pass; domain check ALL OK; not run in game. Test: a form at 100 % with one bone at 50 % in front of another actor, clouds and water; two soft bones overlapping (colour of the far one must stay); a bone at 0 % must not occlude; Iris with backfaces on and off; no shaders with model culling on and off.

## 13. S4a implementation notes ✅

- **2.2 logic reused:** the soft contract of `SOFT_OPACITY_FLAT_FORMS.md` Phase A (billboard: one entry for the face, sort by where the **look ray** reaches the finite face, clamped to it, pulled `0.05` toward the camera so a nearly coplanar soft mesh paints first; **no depth write** for flats; extruded: one entry like a model) and the idea of `SoftFlatFaceSort`. The 2.2 class does two triangle tests and keeps static scratch vectors; here the face is a parallelogram (clamped ray hit, `SoftSortKey#faceDistanceSq`), pure Java and covered by `SoftOpacityCheck`. The film "look axis" variant is not ported (see S3 notes).
- **One comparable metric:** the face key is the squared eye-space distance of the hit point, so a billboard and a model root sort against each other (2.2 mixed a look depth and a squared length in the same queue for some film cases).
- **Adapter:** `SoftFlatDraw#tryDefer(alpha, ui, picking, depthWrite, distance, draw)` is the entry point for any form that is one self-contained draw: it asks the gate, captures the 12 shader texture slots (`SoftTextureState`, now shared with `ModelFormSoftDraw`) and the cull flag, and queues the draw. The shader, lightmap, overlay and blend are set by the draw itself, as live, which keeps the **Iris entity program and the BBS shader** exactly as the live path chooses them.
- **Billboard** (`BillboardFormRenderer`, also `VideoFormRenderer`, which extends it): `renderQuad` now builds a self-contained `drawQuad` from copies (quad and UV coordinates are shared statics, the matrix stack belongs to the caller). The UI (`renderInUI`), picking and the shadow pass stay live. **Extruded** (`ExtrudedFormRenderer`): same pattern, depth write like a model.
- **Not done:** `FramebufferFormRenderer` has a copy of the billboard code and still draws live (it can use the same two calls later); Label and Shape stay live by decision S-D10; 2.2's grade / noshading overlays for billboards belong to S5.
- **Verified:** `compileJava` / `compileClientJava` pass, domain check ALL OK, no unused imports; not run in game. Test (Iris on and off): a billboard with Color alpha below 100 % in front of a model with soft bones and in front of walls; a soft extruded item; the opaque versions must look the same as before; form editor preview and the shadow pass unchanged.

## 14. S4b implementation notes ✅

- **2.2 contract followed** (`SOFT_OPACITY_FLAT_FORMS.md` Phase C, Block part): world path only, form-level sort key, depth write on, the draw itself is replayed later; picking, the form editor and the inventory GUI stay live; the opaque path is unchanged.
- **Block and Item** (`BlockFormRenderer`, `ItemFormRenderer`): `render3D` builds the tint (form colour times context colour) once and sends the draw through `SoftFlatDraw#tryDefer`. The block key is the eye-space distance of its **center**, the item key that of its origin. The draw was moved to `drawBlock` / `drawItem`; the live and picking paths run the same code as before.
- **Shared consumer provider (the 2.2 lesson):** the vanilla render layers set their own GL state and the provider's hijack runnables are global, so the queued replay sets its hijack, draws, and clears it in a `finally`, and its hijack also resets blend, shader colour and depth mask for each layer (2.2 re-asserts the depth mask inside the layer hook for the same reason). The queued draw never leaves a runnable behind for the next entry. Crumbling layers are not treated specially (no block breaking on forms).
- **Not done:** the 2.2 paint, glow, tint and grade overlays on soft blocks and items belong to S5; `StructureForm` is S4c.
- **Verified:** compiles, domain check ALL OK, no unused imports; not run in game. Test with and without Iris: a block form (stone, glass, chest) and an item form at Color alpha below 100 % in front of a soft model and walls; an opaque block must look as before; picking a soft block still selects it; the form editor preview shows it.

## 15. S4c implementation notes ✅

- **2.2 contract followed** (`SOFT_OPACITY_FLAT_FORMS.md` Phase C, Structure part): a soft structure is **one queue entry sorted by the form**, and inside it the colour is drawn **per block back to front with depth write off** (so a solid block never hides another block of the same structure), then a **solid depth stamp** keeps the world and later forms hidden behind it; cutout and solid layers are drawn with the entity **translucent** layer (the 2.2 fix for "leaves vanish / go black when soft"). Opaque structures are untouched.
- **What is different from 2.2 because 3.0 bakes differently:** 3.0 replays CPU-baked buffers per render layer (no VAO, no `VAO_CACHE_VERSION`), and keeps translucent blocks in their own layer already, so the 2.2 "translucent layer split" was not needed. To sort per block, `BakedStructure` now splits each layer into **runs of quads that belong to one block cell** at bake time (`BlockGroup`; a quad belongs to the cell its center is in, nudged against its normal; layers that are not quads become one group). `renderSoft` sorts the groups by eye-space distance of the cell center (farther first, then layer order so solids precede cutouts and glass) and replays only their vertex ranges; with `stamp` it replays the non-translucent groups unsorted. Sorting is per block, not per face (2.2 decision).
- **Adapter:** `StructureSoftDraw` (new, `forms.structure`) runs the three steps with a hijack hook that sets blend, default blend function, white shader colour and the depth mask for every layer (the layers set their own state when they start), draws the block entities in between (their own layer state, tinted as before), and always restores colour mask, substitute and hooks in `finally`. `StructureFormRenderer#deferSoft` copies the stack, sorts the entry by the center of the structure and hands the draw to `SoftFlatDraw`; picking, the UI preview and the opaque case keep the old path.
- **Cost:** the sort and the per-frame replay only exist while the structure is soft; groups are computed once per bake (one pass over the vertices).
- **Limits (as in 2.2, accepted):** blocks are sorted by their centers, so very large blocks or interpenetrating shapes can still sort wrong; block entities are not sorted among the blocks; the 2.2 paint / glow / tint / grade overlays on soft structures belong to S5.
- **Verified:** compiles, no unused imports; not run in game. Test (Iris on and off): a structure with stone, glass, leaves and a chest at Color alpha 50 %: no block vanishes, solid blocks do not hide each other, glass and leaves stay visible, a soft form behind it is hidden by the solid parts and visible through nothing else; opaque structure identical to before; structure picker and UI preview unchanged.

## 16. S5 implementation notes ✅ (colour effects) and the S5b split

- **Finding that changes the scope:** the 2.2 overlay system (paint, glow, tint and grade as extra deferred overlay passes, `isIrisWorldPaintDeferral`, `ModelVAORenderer.submitPaintOverlay`) **does not exist in 3.0**: the 3.0 colour effects are `ModelSurfaceColorPass` / `MaskedModelColorPass` / `ModelColorEffectsPass`, which grade the texture offscreen and draw the geometry once, and the glow halo (`ModelGlowRenderer`) is captured during the world render and composed at `BBSRendering#onWorldRenderEnd` (`finishWorld`). So there is nothing to defer separately: a soft draw replays the **whole colour pass** from the queue.
- **Checked by reading the code:** the replay of a soft model runs inside the world render (rendering world on, not offscreen), so glow captures reach `finishWorld`, which runs after the queue's safety flush; the colour pass is self-contained (`ColorEffects` is an immutable record, the texture is rebound from the captured slots), so paint, grade, mask and glow behave on a soft model as on an opaque one, in both shader paths.
- **Fix made:** the two-sided face replay (S3) used to wrap the whole mesh draw, so a soft model with colour effects would have run the offscreen grade and the glow capture **twice** (double halo, double cost). The face passes now wrap only the geometry (`ModelFormSoftDraw.MeshDraw#wrap`, applied inside the colour pass); the effects run once.
- **S5b, not done: noshading.** In 2.2 "No Shading" is a whole feature that does not exist in 3.0: the form property `noshadingOpacity` (general form panel toggle), the per-limb `PoseTransform.noshadingOpacity` (pose editor and film limb keyframes, serialization, BOBJ bones), the `noshading_opaque_forms` setting behaviour, and a renderer path that draws the form with the BBS model shader instead of the pack lighting in the Iris world pass (`needsIrisNoshadingOpacityDeferral`). It is a data-format and UI feature of its own, not a part of transparency sorting, so it is held back until it is decided how it should look in 3.0 (see the open question). The `noshading_opaque_forms` setting added in S0 stays inert until then.
- **Verified:** compiles; not run in game. Test: a soft model with a paint, a glow and a grade effect (Iris on and off): one halo (not two), colours as the opaque form, two-sided shells still correct.


## 17. S5b plan — "No Shading" (not implemented; awaiting sign-off)

### 17.1 What it is in 2.2

An opt-in switch that makes a form (or a limb) look **unlit by the shader pack**: no pack lighting, no pack shadows, "vanilla unshaded" colours. It only matters **with Iris**: without shaders the BBS model shader already draws unlit. Under Iris the form is **withheld from the pack gbuffer pass** and redrawn **after the pack has composed the frame**, with the BBS model shader (`BBSPrograms::getModel`) instead of the pack entity program (`needsIrisNoshadingOpacityDeferral`: Iris world pass, not the shadow pass, alpha > 0.001, and either `noshading_opaque_forms` is on or the alpha is below 100 %).

Where it lives in 2.2 (to be re-organised, not copied):

| Piece | 2.2 location |
|---|---|
| Form flag `noshadingOpacity` (hidden `ValueBoolean "noshading_opacity"`) | `Form`; set at runtime from the **colour keyframe** flag (`Keyframe#isNoshadingOpacity`, key `noshading_opacity`) in `FormProperties` |
| Limb flag | `PoseTransform.noshadingOpacity` (copy, lerp at 0.5, equals, serialize), `ModelGroup`, `BOBJBone`, `Model#applyPose`, `FormProperties` pose merge |
| UI | toggle in `UIGeneralFormPanel`, the colour keyframe factory, `UITransformKeyframeFactory` and `UIPoseEditor` (with an "apply to children / category" context menu); three strings in 22 languages |
| Gate | `BBSRendering#needsIrisNoshadingOpacityDeferral` + setting `noshading_opaque_forms` |
| Render | each renderer builds a deferred draw and calls `ModelVAORenderer.submitDeferredTranslucentModel`; a **paint-overlay queue** is flushed before the hand is rendered (Iris, after composite) and at world render end, with identity model-view, captured matrices, the BBS model shader, blend, depth test and a **depth sync/stash** (`syncPaintOverlayDepth`, `stashIrisOpaqueDepthForPaint`, about 400 lines in `ShaderOpacityPatch`) because the composited framebuffer has no usable scene depth |
| Per limb | `limbOnlySoft` also triggers for a noshading limb: only that bone goes to the BBS queue, the other soft bones stay on the Iris post-deferred path |

### 17.2 What 3.0 has today and what is missing

- Has: `BBSPrograms.getModel()`, `BBSRendering.isIrisShadersEnabled()` / `isIrisShadowPass()`, the soft queue and its per-bone machinery (S1–S4), the inert setting `noshading_opaque_forms`. (The billboard / extruded `shading` property is a different, unrelated switch.)
- Missing: the form flag and its colour-keyframe carrier, the limb flag, the UI, the languages, the post-composite queue, the depth source after composite, and the renderer paths. There is no paint-overlay queue in 3.0 (its colour effects are drawn in the model pass), so the post-composite queue is **new infrastructure**.

### 17.3 Design

- **N-D1 One flag, one policy.** A pure domain `NoshadingPolicy`: `needsPostComposite(alpha, formFlag, anyBoneFlag, allowOpaque, irisWorldPass, shadowPass)`, the 2.2 rules, unit-tested like the soft policy.
- **N-D2 A second queue, same shape.** `PostCompositeQueue` (adapter, owned by `SoftTransparency`) reuses `SoftBatch`, `SoftSortOrder` and `SoftEntryRunner`; only the **flush point** and the **program** differ. `SoftFlushScheduler` gets a second hook: Iris, after the pack composite and before the hand (the injection 2.2 uses in `GameRenderer`), plus the world-end safety net.
- **N-D3 The depth question (the real risk).** After the pack composite the main framebuffer depth is not the scene depth. Options: (a) a minimal stash of Iris opaque depth taken when translucents begin, owned by an adapter class with no static state; (b) depth test off and accept wrong occlusion; (c) ask Iris for its depth texture through `IrisUtils`. Decided after a short in-game spike; (a) is the expected answer.
- **N-D4 Staged renderers.** ModelForm first (form flag, then per limb), then Billboard / Extruded / Block / Item / Structure through a noshading variant of `SoftFlatDraw`. Label, Shape and Framebuffer later.
- **N-D5 No migration, same data keys** as 2.2 (`noshading_opacity` in the form, the colour keyframe and the pose transform), so 2.2 films keep working.

### 17.4 Phases

| Phase | Content | Reasoning |
|---|---|---|
| **S5b-0** ✅ | Data and domain: `Form.noshadingOpacity` (hidden), colour keyframe flag + `FormProperties` runtime value, `PoseTransform` field (copy / lerp / equals / serialize), `ModelGroup` + `BOBJBone` + `Model#applyPose`; `NoshadingPolicy` + check; wire the `noshading_opaque_forms` setting. No rendering change. | Medium |
| **S5b-1** ✅ | UI and languages: general form panel toggle, colour keyframe and transform keyframe toggles, pose editor toggle with "apply to children / category"; three strings (en_us and es_es written; the others reuse the 2.2 translations). | Medium |
| **S5b-2** ✅ | Post-composite queue + depth spike: `PostCompositeQueue`, the second flush hook, the BBS-program runner, and the depth source chosen after a short in-game check; a debug-only test draw. No form uses it yet. | **Extra** |
| **S5b-3** ✅ | ModelForm: form-level noshading (skip the Iris draw, enqueue the BBS draw), then per-limb noshading on the S3 per-bone path. | High |
| **S5b-4** ✅ | Billboard, Extruded, Block, Item, Structure through the noshading variant of `SoftFlatDraw`. | Medium |
| **S5b-5** ✅ | Docs, checklist, 2.2 film compatibility check. | Low |

### 17.5 Risks

| Risk | Mitigation |
|---|---|
| Depth after composite (occlusion, z-fighting of thin meshes) | The S5b-2 spike decides before any form uses the queue; thin flats keep depth test off as in 2.2. |
| Fog: the BBS shader needs the enqueue-time fog | `SoftFogSnapshot` already captures it; the BBS shader fog handling is checked in the spike. |
| Iris versions inject the hand differently | One injection point in one adapter; the gate stays in `BBSRendering`. |
| Data format growth in films | Same keys and defaults as 2.2; the flag is only written when true. |

### 17.6 Decisions taken (all of S5b implemented; see sections 18 to 23)

1. **All form types, form and limbs:** the same set as 2.2 (Model with limbs, Billboard, Extruded, Block, Item, Structure; Label, Shape and Framebuffer are added at the end of S5b-4 with the same two lines).
2. **The colour keyframe carries the form flag**, as in 2.2.
3. **Depth after composite:** the user does not want the spike now, and the hidden 2.2 depth track/property (removed for its bugs) is **out of scope** and is not ported. What S5b-2 needs is only the scene depth for occlusion of the noshading draws, which is internal and invisible to the user. Without the spike the plan is: implement the **minimal stash** (option a, the approach 2.2 shipped for this queue) in one isolated adapter class, with a single switch to fall back to depth test off (option b) if it misbehaves in a test.

## 18. S5b-0 implementation notes ✅

- **Data (same keys and defaults as 2.2, so 2.2 films keep working):** `Form.noshadingOpacity` (hidden `ValueBoolean "noshading_opacity"`, never edited as a property); `Keyframe#isNoshadingOpacity` with key `noshading_opacity` (written only when true, reset on read, copied by `copy` and `copyOverExtra`); `FormProperties` syncs the form runtime flag from the **colour track** keyframe (true and false, and cleared when no keyframe applies, for the form track and for `.../color` body part tracks); `PoseTransform.noshadingOpacity` (identity, the three lerps at 0.5, equals, hash, copy, add as OR, serialization only when true); `ModelGroup.noshadingOpacity` (reset), `Model#applyPose` and `BOBJBone` + `BOBJModel#applyPose` carry it to the bones.
- **Domain:** `NoshadingPolicy#needsPostComposite(alpha, flag, allowOpaque, irisWorld, shadowPass)` (2.2 rules: flag, Iris world pass, never in the shadow pass, alpha above the minimum, and 100 % only if `noshading_opaque_forms` allows it) and `effectiveFlag(form, anyLimb)`. The setting is read by the renderer helper in S5b-3, which passes it as `allowOpaque`.
- **Check:** `tools/checks/NoshadingCheck.java` (`python tools/check_noshading.py`, needs `compileJava`; its classpath also takes the Minecraft common jar for `MapType`) covers the policy and the pose flag (equals, copy, add, lerp, serialization): ALL OK.
- **Differences from 2.2 on purpose:** 3.0 has no paint/glow fields in `PoseTransform` and no pose merge in `FormProperties`, so only the flag is added there; the pose-track merge of the flag happens through `PoseTransform#add`. No rendering or UI changed.
- **Verified:** `compileJava` and `compileClientJava` pass; both checks ALL OK; not run in game.

## 19. S5b-1 implementation notes ✅

- **Where the toggle is** (label "No shading (shaders)", one tooltip): the general form panel (`UIGeneralFormPanel`, edits the hidden `Form.noshadingOpacity`); the **colour keyframe** of a form track (new `UIFormColorKeyframeFactory`, registered as a property factory for the property name `color`, applies to the selected keyframes like the other keyframe controls); the **limb** keyframe (`UIPoseTransformKeyframeFactory`, under colour and lighting, hidden for mob forms like them); and the **pose editor** (`UIPoseEditor`, under colour and lighting, with the "apply to children" context menu; `UIModelPoseEditor` and `UIPoseKeyframeFactory` override `setNoshadingOpacity` for undo and keyframe editing exactly like lighting).
- **Property factories made safer:** `UIKeyframeFactory#createPanel` now falls back to the type factory when a property factory declines a keyframe (the `color` factory only takes `Color` keyframes, so another property that happens to be named `color` keeps its old panel).
- **Languages:** `noshading_shaders` reuses the 2.2 project translation in the 20 languages that had it (`az_az` falls back to English); the tooltip is written for `en_us` and `es_es` only, because the 2.2 text promised a redraw "after paint overlays", which does not exist in 3.0; the other languages show the English tooltip. `organize_lang.py` run; `--parity` reports only these intended gaps (plus the S0 master keys).
- **Not done:** the toggles have no visible effect yet (S5b-3 and S5b-4); `UITransformKeyframeFactory` (plain transforms) has no toggle because 3.0 limb tracks use the pose transform factory.
- **Verified:** `compileClientJava` passes, no unused imports; not run in game. Test: toggle in the general panel, in a colour keyframe (select two keyframes and toggle), in a limb keyframe and in the pose editor (apply to children); save, reload and undo.

## 20. S5b-2 implementation notes ✅

- **What exists now:** a second queue, `SoftTransparency#getPostComposite()` (same `SoftDrawQueue` / `SoftBatch` / `SoftEntryRunner` as the soft queue, so the same capture of matrices and fog, sorting and state isolation), flushed by `SoftFlushScheduler#onBeforeHand` and, as a safety net, at world render end. The hook is one new injection in `GameRendererMixin` at the read of `GameRenderer#renderHand` inside `renderWorld` (order 900, the point 2.2 uses): with Iris the pack has composed the frame there and the hand is not drawn yet. `SoftDrawGate#shouldDeferPostComposite(alpha, flag, preview, picking)` is the single decision (it applies `NoshadingPolicy`, the `noshading_opaque_forms` setting and the frame context). **No form submits to it yet** (S5b-3); there is no debug draw, since S5b-3 exercises the queue with real forms.
- **Depth (decision N-D3, simplified from the plan):** the planned per-frame *stash* of the opaque depth was needed in 2.2 only to survive another mod (AAA Particles) pasting a cleared depth before the hand; Iris keeps its own depth textures until the next frame. So no stash and no per-frame copy: at flush time `PostCompositeDepth` copies the pack's scene depth (`IrisDepthBridge#sceneDepth`: the live depth, else the opaque-only one) into the depth attachment of the target framebuffer, and the entries are depth-tested against it. If it cannot be restored (no pack, different size, Iris internals changed) the entries are drawn **without a depth test**. All Iris classes are in `utils.iris.IrisDepthBridge` plus a new `renderTargets` accessor in the existing pipeline accessor mixin.
- **Plan B switch:** developer setting `post_composite_depth` (default on; en_us and es_es): off draws without a depth test, for the case the restored depth misbehaves in a test.
- **Not carried from 2.2 on purpose:** the AAA Particles depth paste, the beginTranslucents stash, the paint-overlay queue sort and the framebuffer-restore logic for the old overlay passes.
- **Risk to check first in game:** the new mixin injection must apply at startup (a wrong target would fail at launch, not silently); then, once S5b-3 lands, a no shading form behind a wall must be hidden and one in front visible.
- **Verified:** `compileJava` and `compileClientJava` pass, no unused imports, `organize_lang.py` run; not run in game.

## 21. S5b-3 implementation notes ✅

- **Where:** `ModelFormSoftDraw` (now a single `submit(Request)`; `Request` carries the live program, the BBS model program, the form flag and two factories that build the mesh draw and the depth stamp for the program they are given). `ModelFormDrawPipeline` passes `form.noshadingOpacity` and `BBSPrograms::getModel`.
- **Rules (2.2 behaviour, reorganised):** with Iris, outside previews, picking and the shadow pass, a form or limb with the flag and an alpha that `NoshadingPolicy` accepts leaves the pack pass and goes to the **post-composite queue** with the BBS model shader.
  - A **soft form** with the flag is one entry (faces by the soft policy).
  - An **opaque form** sorts its bones: limbs without the flag stay live (or go to the soft queue when soft, as in S3); **opaque flagged limbs go together in one entry** drawn first (render depth -1, with depth write); **soft flagged limbs one entry each**, sorted by the limb, with the depth-only stamp when there are several (the S3 rules, on the other queue). A form flag makes every limb flagged.
  - Fully transparent limbs are hidden as in S3. If no limb is left for the live path, the live draw is skipped (it also saves a colour pass).
- **Replays:** an opaque no shading entry keeps the model's own culling like the live path (`SoftFaceReplay#runPlain`); soft entries use the two-sided / one-sided policy. Pose, textures, lightmap and overlay are restored as for soft entries, so forms sharing a model do not leak poses.
- **Gate:** `SoftDrawGate#canDeferPostComposite` is now also false without a shader pack and in the shadow pass, so an opaque form without the flag pays nothing extra when the soft setting is off.
- **Independence:** no shading does not depend on the "Iris improvements" master toggle (that one governs only the soft queue); it depends on `noshading_opaque_forms` for 100 % opacity, as in 2.2.
- **Not done / to watch:** the colour effect masks are written for the pack programs; their behaviour with the BBS program on a no shading form is checked in game. Items and armor of a no shading model are still drawn live (lit by the pack). BOBJ and scene models keep their old path. Other form types are S5b-4.
- **Verified:** `compileClientJava` passes, no unused imports; not run in game. Test (Iris on): a model with the form toggle on (looks unlit by the pack, no pack shadows on it, hidden behind a wall, visible in front of it); a model with a single limb toggled; the same at 50 % opacity and with two soft limbs; `noshading_opaque_forms` off (100 % forms go back to the pack); the form editor preview and picking unchanged; toggling off restores the pack look.

## 22. S5b-4 implementation notes ✅

- **One entry point:** `SoftFlatDraw#tryDeferPostComposite(alpha, flag, ui, picking, depthWrite, depthTest, distance, draw)` sends a self-contained draw to the post-composite queue when the gate (the `NoshadingPolicy`, the setting and the Iris world context) says so; the renderer builds that draw with the BBS model shader. `SoftDrawSpec` got a `depthTest` component (3-argument constructor kept, default true) and `SoftEntryRunner` honours it, so zero-thickness flats can be drawn without a depth test as 2.2 does. `SoftDrawMode` (live / soft / no shading) replaces the boolean of `drawBlock` and `drawItem`.
- **Per form:** **Billboard** (and Video) and **Framebuffer**: the quad with the entity-model vertex format and `BBSPrograms::getModel`, no depth write and no depth test; **Extruded**: the model program, depth write and test on; **Block** and **Item**: the same vanilla-layer draw, whose hijack hook sets the BBS model shader after each layer starts (the picking path already does this with its program); **Structure**: the sorted, depth-stamped draw of S4c with the BBS model shader, whatever the opacity.
- **Framebuffer form** also got the soft path (it is a copy of the billboard code and had been left out in S4a): its quads are copied, it is sorted by the face key and drawn back to front when its alpha is below 100 % (this is what Trail copies of such a form need).
- **Order:** No shading takes precedence over the soft queue for the same form.
- **Not done, on purpose:** **Label** (text provider, decision S-D10 for the soft queue as well) and **Shape** (the form does not exist in 3.0); the **block entities of a No shading structure** keep the pack render layers (other vertex formats than the BBS shader) and are drawn live, lit by the pack; items and armor held by a No shading model stay live (S5b-3). Opaque No shading structures pay the soft cost (sorting per block) because the same replay is reused.
- **Verified:** `compileJava` and `compileClientJava` pass, no unused imports, domain check ALL OK; not run in game. Test (Iris on): the toggle on a billboard, an extruded item, a block, an item, a structure and a framebuffer form at 100 % and at 50 %: unlit by the pack, hidden behind walls (billboards and framebuffers do not depth test, so they can show through walls: that is the 2.2 trade-off), correct order against a soft model; with `post_composite_depth` off nothing is hidden by depth.

## 23. S5b-5 closure ✅

### 23.1 2.2 film compatibility (checked by reading both code bases)

| Data | 2.2 key | 3.0 key | Same |
|---|---|---|---|
| Form flag | `noshading_opacity` (hidden `ValueBoolean` on `Form`) | same | yes |
| Colour keyframe flag | `noshading_opacity` (only when true) | same | yes |
| Limb flag in a pose / pose keyframe | `noshading_opacity` (only when true) | same | yes |
| Settings | `shader_curves.noshading_opaque_forms`, `soft_transparency_backfaces`, `shader_shadow_dither`, `shader_shadow_opacity` | `iris_improvements.*` | **no**: the category is new, a user setting from 2.2 is not carried over (no migration, by decision) |

### 23.2 In-game checklist (everything implemented so far, S0 to S5b)

Run each with Iris off, Iris on (Complementary or BSL), and Sodium on; compare against the same scene on `master`.

1. **Startup:** the game starts (the new `GameRenderer` injection applies); settings screen shows the "Iris improvements" category and the developer setting.
2. **Reported bug (soft form in front of an opaque one):** the opaque form behind stays visible; two soft forms sort correctly; water, lava and clouds are not erased.
3. **Soft limbs:** one soft limb, two overlapping soft limbs (far one stays), an alpha-0 limb does not occlude.
4. **Faces:** `soft_transparency_backfaces` on and off (Iris), and model culling on and off (no shaders).
5. **Flats and blocks:** billboard, video, framebuffer, extruded, block, item and structure at 50 %: visible, ordered, not vanishing; structure with glass and leaves; opaque versions unchanged.
6. **Colour effects on soft models:** paint, glow (one halo), grade, mask.
7. **No shading (Iris):** form toggle, limb toggle, colour keyframe toggle, pose editor "apply to children"; at 100 % and 50 %; `noshading_opaque_forms` off; hidden behind walls; `post_composite_depth` off; film save and reload; 2.2 film opens with the flag kept.
8. **Must not change:** form editor preview, model block preview, inventory GUI, picking, shadow pass, opaque forms without the flag, performance with 30 or more soft entries.
9. **After merging with `feature/modifiers-and-variables`:** Trail copies at partial opacity in front of an opaque form (the original report), and the nested-Trail case.

### 23.3 Known limits (carried to the user-facing notes)

BOBJ and scene models are not queued (soft or No shading); Label is not queued; items and armor of a model, and the block entities of a structure, keep the pack render path; Fabulous graphics without shaders can wash soft-through-soft (accepted, S-D9); film look-axis depth keys are not ported; the masks of the colour effects with the BBS program on a No shading form are unchecked.

### 23.4 Where the main blueprint resumes

S0 to S5 and S5b are implemented (not yet verified in game). **Remaining in the main plan: S6 (shadow casters with dither) and S7 (hardening and docs).** Resume at **S6** once S0 to S5b have been tried in game, because S6 builds on the Iris behaviour verified there.

## 24. S6 implementation notes ✅

- **What it does:** with Iris and the setting `shader_shadow_dither` on, a translucent BBS form casts a gradual shadow: the shadow program of the pack discards the fragments of a BBS caster whose vertex alpha is below a Bayer 4x4 threshold of their pixel (so 50 % opacity casts about half of the pixels). Vanilla casters (terrain, glass, entities) are untouched.
- **Domain** (`mchorse.bbs_mod.rendering.shadow`, pure Java): `ShadowDitherSource` (the dither block, the `bbs_is_shadow_form` uniform declaration, the idempotence marker), `PackShadowPatch` (one rewrite of one pack; unchanged source when it does not recognise the pack or lacks an anchor, so an updated pack just loses the dither), `PackShadowPatches` (the registry: Complementary, BSL, Photon vertex, Photon fragment, Bliss; the first match wins). The 2.2 `if` chain became that table, and to add a pack you add a class there and a sample to the check.
- **Adapter:** `ShadowDitherProcessor` (`utils.iris`) applies the registry while the setting is on, chained after `ShaderCurves.processSource` in `JcppProcessorMixin`; `IrisUtils#reloadShaders` and a setting callback in `BBSModClient` re-read the pack when the setting changes.
- **The uniform, reorganised from 2.2:** 2.2 uploaded `bbs_is_shadow_form` from about ten call sites (`beginShadowForm` / `endShadowForm` / `uploadShadowFormUniform` in every renderer and in the VAO classes). 3.0 does it in two places: `FormRenderer#render` marks the form (and its body parts) as active in `ShadowCasters` while the Iris shadow pass draws it, and a small mixin on `GlStateManager#_glUseProgram` (see section 26) uploads the uniform to every program bound in the shadow pass (1 while a form is active, 0 otherwise, so a program kept from a form draw never leaks 1 into the terrain). This covers VAO models and the layer-based forms alike, and any form added later.
- **Not ported on purpose:** `shader_shadow_opacity` (the setting added in S0 and its strings are **removed**). In 2.2 it only fed a curve variable that was created by code gated behind `shouldApplyPackGlslPatches()`, which is hard-wired to false (the pack GLSL rewrites other than the dither were turned off for leaking light shafts), so the setting did nothing; the 3.0 `ShaderCurves` has no such variable either. The other disabled 2.2 pack patches (alpha-test overrides, `separateEntityDraws`, properties rewrite) stay unported.
- **Known 2.2 caveat kept in the setting text:** in some pack versions the dither can leak light shafts through terrain or leaves; the setting stays opt-in-able (default on as in 2.2) and reloads the pack when toggled.
- **Verified:** `compileJava` and `compileClientJava` pass; `tools/checks/ShadowDitherCheck.java` (`python tools/check_shadow_dither.py`) passes with a sample per pack (patched once, idempotent, declares what it reads, unknown pack unchanged, missing anchor unchanged); not run in game. Test with Complementary, BSL, Photon and Bliss: a 50 % form casts a dithered shadow, a 100 % form a solid one, terrain and glass shadows unchanged, toggling the setting reloads the pack, a 100 % form without the dither is as before.

## 25. S7 closure ✅

- **Docs:** [how-to-soft-transparency.md](how-to-soft-transparency.md) (how to make a renderer use the queues, the model path, the settings, how to add a shader pack to the shadow patches, the anti-patterns); the Fabulous limit is in section 23.3 and decision S-D9; the checklist is section 23.2.
- **Features marked in the planning documents** that listed them: the port roadmap (row "Soft transparency backfaces / noshading opaque" now ✅, row "Shader / opacity / gamma world prefs" now 🟨 with what is in and what is not), `master_color_masks_plan.md` (the Iris deferral item, test rows 17, 18 and 20 and the final test item, with the note that in-game verification is pending), `iris-sodium-alignment-plan.md` (note that the queues exist and the general pass executor is still deferred) and the architecture README. The feature gap study and the bootstrap plan do not list these features. `.cursor/rules/PROJECT-STRUCTURE.mdc` and `.agents/rules/project-structure.md` are filled only when the developer asks.
- **Dead-flag audit:** removed `SoftDrawSpec.afterFluids` and `SoftOpacityPolicy.flushesAfterFluids` (never read: every entry of a queue flushes at the same points), `SoftMatrixMode` (S2), the `shader_shadow_opacity` setting (S6, inert in 2.2). Kept on purpose: the 3-argument and 2-argument convenience constructors of `SoftDrawSpec`.
- **Not done and why:** BOBJ and scene models, Label, items and armor of a model, block entities of a No shading structure, the film look-axis sort key, Fabulous without shaders (all in 23.3). Each is a separate, optional follow-up.
- **Verified:** `compileJava` and `compileClientJava` pass; the three checks ALL OK; **nothing has been run in game yet**.

## 26. Fixes after the first in-game test

1. **Shadow dither did nothing with shaders.** Cause (read from the Iris 1.8.8 bytecode): `ExtendedShader#bind`, the program Iris uses in its passes, overrides `ShaderProgram#bind` **without calling super**, so the S6 mixin on `ShaderProgram#bind` never ran for it. The hook moved to `GlStateManager#_glUseProgram` (`GlStateManagerMixin`), which both binds call; the uniform is uploaded to the program that was just made current while the Iris shadow pass runs. (2.2 avoided this by reading `GL_CURRENT_PROGRAM` after its own bind; this keeps the single-hook design.)
2. **Inner side of a soft limb discarded.** Cause: a soft form was one entry whose colour **wrote depth** (the 2.2 rule "no X-ray"), so the first translucent surface drawn hid the ones behind it in the same form, depending on bone order (the arm face against the body seen through the body). A soft form now draws its colour **without depth write and then a depth-only stamp** (the S3 rule for several soft limbs, which 2.2 also used for its later per-bone sort); the faces are still back first, then front. Order inside the form is the bone order, so two overlapping translucent surfaces may blend in a different order than their depth, but none is discarded. (By code reading, 2.2 had the same self-hiding for a form-wide alpha; it was not visible in 2.2 captures I can check.)
3. **Hotbar GL state.** Two contributors found, the cause of the black soft items is **not confirmed**: (a) a queue flush left the lightmap and the overlay enabled, unlike the live pipeline; the flush now switches them off at its end; (b) `ModelBlockItemRenderer` drew the form and left the pipeline's end state (blend off, depth test off, lightmap and overlay off) to the pass that asked for the item. It now draws inside `RenderStateGuard` (blend and its function, depth test, mask and function, culling, colour mask, shader colour are put back). To tell whether the black items come from this branch, compare with `master` and with the soft setting off (`iris_improvements.enabled`).

## 27. Fixes after the second in-game test

1. **A 99 % form drew back limbs over front limbs.** Cause: fix 2 of section 26 made every soft form draw its colour without depth write, so the order between limbs became the bone order; at 99 % the surfaces are practically opaque and any wrong order shows. A form with an effective alpha of **0.9 or more** (`SoftOpacityPolicy.NEARLY_OPAQUE`) goes back to **one entry that writes depth** (the nearest surface wins in any order, and nothing behind its own front surface could be seen anyway). Below 0.9 the form goes through the **limb-by-limb sort** of S3 (colour without depth write, bones sorted by pivot, a depth-only stamp), so the inner surfaces stay visible; this also makes per-limb No shading work on a soft form. Residual: below 0.9, overlapping limbs sort by pivot, which is approximate (same limit as 2.2).
2. **Chat, F3, stars, sun halo and the pause screen drawn black.** Cause: `RenderStateGuard` (section 26) put back blend, depth and culling with **raw `GL11.glEnable/glDisable`**, so Minecraft's `GlStateManager` cache kept saying blend was on while OpenGL had it off; every later `RenderSystem.enableBlend()` was then skipped and everything that needs blend drew opaque. It now goes only through `RenderSystem`, like `RenderPassState`. (`/time set day` hid it because the stars and halo were the visible symptom; the HUD ones depend on the item being drawn.) Rule added to the how-to: never write GL state with raw `GL11` calls in the form pipeline.

## 28. Fix after the third in-game test: limb order seen from above

- **Cause:** the sort key of a limb was the eye-space distance of its **pivot** (the joint). In a player-type model the head pivots at the neck and the torso right below it, so from above (or any angle where the joints are nearly in line with the eye) the two keys are almost equal and swap with the angle, and the torso was drawn over the head and the arm. 2.2 used the translation of the limb "mesh matrix", which is the same joint-like point; it was not a measured difference in the head case, only the same weak key.
- **Fix:** the key is now the **center of the box around the cubes of the limb**, moved by the limb's own matrix (a `CubicMatrixRenderer` pass, the matrix the limb's vertices are multiplied by) and then to eye space. The head center is well above the torso center, so from above the head is nearer and the torso is drawn first. A limb with no cubes (a mesh) still uses its pivot.
- **Limits that remain** (sorting is per limb, not per face): two limbs whose boxes interpenetrate or wrap each other, and the faces of two adjacent limbs that touch, can still swap with the angle; below 90 % opacity only (a form at 90 % or more writes depth and has no order problem). If a case remains after this, the next step would be sorting by face inside the soft entries, which costs a sort per frame; it is not done.
- **Verified:** compiles; not run in game. Test the same model from above, below and the sides at 50 % and at 89 %.

## 29. Cube-by-cube sorting of soft limbs

- **Why it was cheap:** each limb has one VAO of plain triangles (no index buffer), written once by `CubicVAOBuilderRenderer`: the cubes in order, then all the meshes. So a cube is a contiguous vertex range and drawing it is `glDrawArrays(first, count)`.
- **What was added:** `ModelVAO` keeps the **pieces** of its limb (one per cube that has quads, then one for all the meshes together): the vertex range and the center of the box around the real vertices (so a rotated cube is handled). `ModelVAORenderer#render` and `ModelVAO#render` take an optional piece. The piece to draw travels the way `visible` already does: `ModelGroup.piece` (-1 = all), restored by `ModelPoseSnapshot` (new `onlyPiece`), read by `CubicVAORenderer`.
- **Sorting:** in `ModelFormSoftDraw`, a soft limb with **more than one piece** becomes one queue entry per piece, each keyed by the eye-space distance of its center (moved by the limb's matrix). Limbs with one piece, or with only meshes, stay one unit as before (key: center of the box of their cubes, else the pivot). Meshes are one piece: **triangles of a mesh are never sorted among themselves**.
- **Cost controls:** at most **8 pieces per limb** (256 until 2026-12-27; a limb with more is one entry, with its pieces in order in one draw, without affecting the others) and a per-form budget set by the setting `iris_improvements.soft_sort_pieces` (default 1024, range 0 to 8192; 0 turns cube sorting off; limbs after it are sorted whole); and cube sorting is **off when the form's colour effects are not neutral** (paint, glow, grade repeat their pass per entry). A form at 90 % or more is still one depth-writing entry; a limb that is not soft is untouched; BOBJ and scene models are not queued.
- **Verified:** compiles, no unused imports; not run in game. Test: a player-type model with jacket and sleeves layers at 50 %, a model with many cubes (check FPS), a form with a colour effect (must behave like before), a mesh model (must look as before).

## 30. Soft structure form: alpha 0 and darkening

1. **Alpha 0 showed the solid blocks opaque.** Cause: a fully transparent structure was not "soft" (`HIDDEN`), so it took the live path, whose solid layers do not blend and ignore the vertex alpha. 2.2 returns early when the form alpha is 0.001 or less (not for picking or the shadow pass); `StructureFormRenderer#render3D` now does the same.
2. **Slight opacity made the structure darker.** Cause (by comparing the layers, not measured): the soft replay drew **every** block through the entity translucent layer, which shades by the face normal on top of the shade the baked vertex colours already carry (a second shading), and under Iris uses a different pack program than the opaque structure. 2.2 drew the solid blocks with the same program as the opaque ones and used the entity translucent layer only for the special blocks. Now `BakedStructure#softTarget` picks the layer: **solid blocks keep the opaque structure's layer** (entity cutout under Iris, terrain solid without it), so their lighting is the same and only the alpha changes; cutout (leaves) and translucent (glass) blocks use the entity translucent layer, as 2.2 does (the terrain cutout layer would discard them below half opacity). Because the sorted order crosses layers, the buffer is drawn each time the layer changes.
3. **Limits:** leaves and glass still go through the entity translucent layer, so they can look a little darker than the opaque structure (as in 2.2); the entity cutout layer discards fragments below 10 % alpha, so the solid blocks vanish a little before 0 (the alpha-0 rule hides the rest). Not run in game.

### 30.1 Follow-up: cutout blocks (leaves)

Leaves still looked darker because the cutout layers went through the entity translucent layer (second shading). `BakedStructure#softTarget` now keeps their lighting too: **with Iris** solid and cutout blocks use the entity cutout layer of the opaque structure; **without Iris** solids keep the terrain solid layer and cutout blocks use the terrain translucent layer (the terrain cutout layer discards them below half opacity); only translucent blocks (glass) use the entity translucent layer. The terrain translucent layer without shaders is the unverified part: 2.2 reports that terrain translucent can vanish in its soft pass, so if leaves disappear without shaders, that mapping is the one to change.

### 30.2 Follow-up: the form editor preview (not F7)

The preview draws a structure through `renderInUI`, which never reached the queue (previews are not deferred) and had no alpha rule, so a soft structure drew opaque and alpha 0 hid only the leaves. `renderInUI` now classifies the form alpha: **opaque** keeps the old draw; **soft** is drawn at once with the same sorted-blocks-plus-stamp replay the queue uses (`StructureSoftDraw`), since there is no world render to flush a queue; **hidden** is not drawn. Not run in game: the depth state of the preview framebuffer is the thing to look at if a soft structure shows wrong there.
