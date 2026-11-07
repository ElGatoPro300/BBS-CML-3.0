# Complete SNB integration into BBS CML 3.0

Status: implementation complete; follow-up verification limits are listed at the end.

## Problem and evidence

The native scene pipeline loads FBX, glTF/GLB and SNB, but does not yet provide the complete behavior of `open-source/BBS-SNB-Addon-1.21.1`. Extend the native pipeline using the addon as a behavioral reference. Preserve its attribution for any adapted assets or substantial source-derived work.

The shared library is configured by `run/config/bbs/storage.json`. The screenshot's apparent model is available at:

`C:/Users/PC/AppData/Roaming/ModrinthApp/profiles/Animaciones/config/bbs/assets/models/emoticons/Fortnite_Vi_Arctic/model.fbx`

Read-only inspection on 2026-11-06 found three material primitives, 164 nodes, three skins, two morph partitions and no animation clips. The body, head and face-accessory primitives resolve to their correspondingly named materials and diffuse/normal images. This establishes that the importer finds those associations; it does not establish visual correctness of UVs, normals, transparency or shader output. Body and face-accessory materials also reference emissive images which the native material reader currently ignores. All three imported diffuse factors are 0.8 per RGB component.

Existing scene checks pass with this model. The earlier review also established that the scene render branch ignores `originalMaterials`, FBX specular connections are not read, and unreferenced companion images are not included by the dependency collector.

## Phase 0: impact

- Domain: scene materials, format parsing, resource dependencies, material settings and animation retargeting math.
- Client adapters: material draw passes, Iris texture binding, armor equipment rendering, model editor controls, track presentation and preview scheduling.
- Reuse: `ModelScene`, `SceneMaterialImages`, `SceneImportPlan`, `SceneRig`, `BoneTextures`, the Value system, `FormProperties`, `ReplayChannelSheetBuilder`, and existing model draw/soft/outline pipelines.
- This is an architectural change across more than five files. Keep each implementation increment compilable and independently reviewable.
- Regression exposure: shared model instances, per-form isolation, existing bone textures, deferred transparency, outlines, picking, Iris shadows/PBR, resource reload, actor playback and localization.
- No Gradle configuration changes. No model-library edits during development without a specific need; use temporary copies for destructive or export checks.

## Phase 1: implementation blueprint

### 1. Imported material correctness

Extend `ModelScene.Material`, `FbxSceneReader`, `FbxMeshReader`, `GltfSceneReader`, `SceneMaterialImages`, `SceneImportPlan` and `SceneTextureCache`.

Preserve material-slot associations, UV selection and transformations supported by the reference implementation, diffuse factors, transparency, normal maps, specular/roughness/metalness and emission. Define explicit conversion contracts for source map packing rather than treating all auxiliary images as interchangeable. Keep referenced images and supported companion conventions in import and reload dependency tracking. Validate the Fortnite sample against its source texture layout before attributing the screenshot to any one cause.

### 2. Native material values and persistence

Extend `ModelForm` with Value-backed material settings, using a focused material Value group if existing generic groups do not cover the necessary dynamic entries. Keep persistent choices separate from sampled runtime values. Scope overrides to each form, with explicit fallback to original materials and explicit interaction with bone texture overrides.

Support loading relevant addon-era texture configuration and form/track identifiers through a compatibility reader or aliases. Read old configuration without rewriting source files. Handle duplicate material names deterministically and preserve literal imported names as data.

### 3. Rendering and PBR

Extend `ModelInstance`, `SceneModel`, `ModelFormDrawPipeline` and the Iris adapter. Extract a focused scene material draw collaborator if needed to keep the scene renderer within responsibility limits.

Proposed contracts:

- A material descriptor query exposes stable material identifiers, imported names and default textures to UI adapters.
- An immutable per-draw material request carries form material values, bone overrides, the global-texture/original-material choice and PBR intensities.
- Texture resolution is a pure operation with documented precedence and no mutation of the shared model.
- GPU bindings and cull/blend state are scoped to each draw and restored after success or failure.

Honor global texture replacement and individual material settings in ordinary, deferred, outline, picking and shadow draws. Use existing Iris tracking for per-material normal/specular maps. Preserve meaningful diffuse/transparency rendering without shader packs; PBR appearance depends on the active pack's supported conventions.

### 4. Editor and timeline

Extend `UIModelFormPanel` through a focused material-controls collaborator. Extend `FormProperties`, `ReplayChannelSheetBuilder` and the animation-state track builder where needed, using native property discovery rather than duplicating channel construction.

Expose material textures and normal/specular intensities with undo/redo, form-state keyframes, replay tracks, save/reload and instance isolation. Reuse `UIKeys`/`IKey`; translate every changed key into all supported locales and check placeholder parity and actual target-language wording.

### 5. Remaining addon behavior

- Extend `BOBJModelLoader` with focused armor-sidecar and default-animation collaborators: Emoticons Steve/Alex/Bend armor attachment, equipment visibility, textures, leather tint and matching joint bending.
- Add a pure Mixamo retargeting processor and a client/library adapter for discovering and caching the shared animation folder. Preserve the addon's relevant mappings and timing behavior.
- Review `Animator` and model view configuration for imported-model head look behavior, including quaternion handling and pitch/yaw conventions.
- Complete parity for SNB smooth/flat shading, skeletal weights, morphs and Blockbench round trips. Keep the existing Blockbench plugin distributable available with required attribution.
- Review model load deduplication and morph-card rendering; implement bounded thumbnail work and cache invalidation through focused collaborators if the native path lacks the reference behavior.
- Review the reference mixin inventory so no user-visible behavior is omitted merely because it was implemented as a compatibility hook in the addon. Multi-fork bootstrap machinery itself is replaced by native 3.0 calls.

## Phase 2: decisions for review

Proposed architecture: integrate natively into BBS 3.0, preserving the current Domain/Adapter split and existing form/bone behavior.

Proposed rendering target: support the full workflows both without shader packs and with Iris/Sodium; validate PBR with an installed compatible pack.

Proposed precedence and migration details must be checked against the addon before implementation. Preserve existing form texture and bone texture semantics, provide material defaults and per-form/per-track overrides, and avoid silently converting sampled track values into persisted choices.

The located Fortnite sample is the proposed primary regression asset. Confirm that it is the model shown in the screenshot. Its exact visible material defect still requires visual comparison; the current structural check does not reproduce or explain it conclusively.

## Phase 3: delivery sequence

1. Material-slot/UV diagnostics and import/dependency correctness.
2. Native material values, compatibility reads and rendering integration.
3. Material editor, replay and form-state tracks.
4. Armor, Mixamo, head look, SNB/Blockbench parity and preview performance.
5. Full regression and in-game validation; final inventory of implemented and unverified behavior.

All five steps belong to the requested scope. An intermediate build passing is not completion of the port.

## Phase 4: verification

- Compile main and client Java after each significant increment.
- Extend meaningful existing scene fixtures for multi-material assignment, UVs, source map channels, transparency and resource collection. Check the real Fortnite model numerically and visually.
- Verify two forms sharing one model can use different material choices; check duplication, save/reload, undo/redo, timeline scrubbing, state blending and missing-texture fallback.
- Check armor slots, empty equipment, leather tint and bending on supported Steve/Alex/Bend models; test a real Mixamo clip on the target rigs.
- Open many imported-model cards and inspect cache scheduling, invalidation and reload behavior.
- Run `python tools/organize_imports.py` for changed Java, localization JSON/parity/placeholder checks and `python tools/organize_lang.py --parity`.
- Run the client and test the Fortnite material case, editor, timeline, language switching and armor with shaders disabled and with Iris/Sodium enabled. Report any unavailable visual test explicitly.
- Preserve unrelated changes and do not claim complete parity until the reference feature inventory and validation are both accounted for.


## Implementation record (2026-11-07)

The native port now includes source-aware FBX/glTF/SNB materials, map conversion and dependencies; per-form material values and legacy config reads; isolated global/per-material/bone overrides; PBR uniforms for Iris; emission without a shader pack; material editor and replay channels; legacy cubic/OBJ material splitting; Emoticon armor sidecars and joint bending; stock Emoticon animation remapping for SNB rigs; Mixamo scene retargeting/cache; head look; smooth shading; shape/morph preservation; model-load deduplication; and a bounded model-card preview cache. The existing Blockbench S&B plugin remains in the source tree. Addon license text and required asset/source attribution are packaged with the changes.

Verification completed:

- `gradlew build` succeeded after the implementation changes; the final Java sources were organized with `tools/organize_imports.py`.
- Domain fixtures passed for imported FBX material slots, source factors and map packing, glTF emissive strength, PBR companion dependencies, normals, shading across material seams, legacy animation axes with save/reload and timing/handle preservation, Mixamo sampling, stock Emoticon axis remapping, and per-form material persistence.
- Client fixtures passed for original/global/per-material material selection, legacy embedded multi-material models, save/undo/redo and replay tracks, the Fortnite model, four Steve/Alex armor rigs, visible model-card scheduling, language switching in all 22 supported locales, and Iris shader compilation/uniform restoration.
- A dedicated in-world run drew the Fortnite sample with shaders disabled and with Iris using the installed LabPBR-compatible pack. The imported model's scene/accessor/skin/morph checks passed.
- Translation parity passed for all 44 client and main language files.

No further unimplemented code path was identified in this review. Remaining manual verification: no real Mixamo clip was present in the user's model library, so the retargeter was exercised with synthetic clips but not a production clip. The external Blockbench application round-trip was not run. Empty armor slots and dyed leather armor are implemented in the render path, but their appearance was not captured in the client fixture. Form-state blending and replay scrubbing also need an in-editor session to verify their full user workflow. These are validation gaps rather than known build failures.
