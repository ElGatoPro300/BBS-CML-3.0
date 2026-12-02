# 1.21.11 fixes merged into 26.1

Resolve eleven merge conflicts while preserving the native 26.1 adapters and Mojang names. Retain per-bone materials, intrinsic subtitle rasterization, aspect-preserving screen layouts, persistent overlay geometry and deferred GUI curves/envelopes. Reuse ShaderDrawScope, ImmediateDraw, HudGuiRenderer and the existing GUI mesh adapter; no new rendering subsystem or Gradle changes.

Adapt imported client classes and regression fixtures to the exact APIs in the local 26.1 dependencies. Compile main and client, organize changed Java imports, check conflict markers and localization parity, then run representative GPU/UI checks with shaders disabled and enabled. Keep the merge uncommitted until requested.

## Verification

- Resolved all eleven conflicts and adapted automatically merged signatures to native PoseStack, GlProgram, VertexConsumer, GuiGraphicsExtractor and RenderTarget APIs.
- Preserved the shared ShaderDrawScope for per-bone model materials and quad-compatible deferred GUI triangles/strips for curves and clip envelopes. The obsolete interface shadows setting remains removed.
- Adapted the imported client fixtures to Java 25, native APIs and Fabric screen extraction. The screen resolution fixture owns an isolated flush action so pending title-screen geometry cannot contaminate HUD pixel measurements.
- Full Gradle build passed. Import organization and localization key parity passed; no translation keys or Gradle configuration were changed by the adaptation.
- Pure material persistence, inheritance, UV and interpolation checks passed. Client checks passed for CPU/VAO cubic models, weighted BOBJ/scene models, actual Mithai material loading, Pose/Limbs editing, screen resolution/format changes, intrinsic subtitle raster stability, replay sections, palette layout, overlay geometry persistence, scroll animations and text input.
- GPU checks with shaders disabled and the Complementary pipeline loaded passed for screen clips, panel/scroll isolation, per-bone materials, interpolation curves and export overlays. Reviewed interpolation and translated portrait export captures. Logs and temporary fixtures are in ignored build/merge-26.1-check.

These are representative client/GPU checks rather than an exhaustive world or shader-pack compatibility test. Leave the merge uncommitted until requested.

## Master parity follow-up (2026-10-28)

The user approved committing each verified merge and continuing the hierarchy 1.21.4 -> 1.21.11 -> 26.1 -> 26.2 -> 26.3. That approval supersedes earlier instructions in this plan to leave the merge uncommitted.

Reuse the existing native adapters rather than introducing another rendering backend. Resolve export snapshots with ProviderProjectAssets and the native Minecraft dispatcher. Framebuffer composites retain native pipelines, MeshData ownership, PoseStack geometry, isolated child outline targets and supplier-based outline capture. Retained outline layers use ShaderDrawScope for projection/dynamic uniform blocks. Framebuffer deletion and outline depth copy keep Minecraft's cached bindings synchronized. Subtitles retain fixed raster padding with the native deferred GUI painter.

Preserve the target Gradle setup and Minecraft 26.1/Java 25 APIs. Validate full build/remap, standalone archive and bone mark checks, native screen/shadow stability, framebuffer outline combinations with and without Complementary shaders, and combined native GUI state/opacity checks. Temporary launch configuration, logs, classpaths and captures live under ignored build/merge261. Historical fixtures retain their original-version APIs unless selected for this port.

Verification completed: full build/remap and all five selected fixtures pass. Screen checks include 720p through 4K, 306 fractional shadow changes per shader mode, and projected framebuffer gizmos. All 32 outline combinations pass across vanilla/Complementary. Native GUI checks report checkmark brightness 76/255 and pass undo, filtering, folding, persistence and 22 rendered locales. Language parity and import organization pass. Complementary logs an unknown BIOME_SULFUR_CAVES expression, but its pipeline loads and both shader checks pass; this is not an exhaustive shader-pack compatibility test.


## Hierarchical merge from 1.21.11 at 5b6f5ccbd (2026-12-01)

### Scope and adaptation

Resolve the 33 conflicted files in the already-open merge, retaining the native 26.1 adapters and importing the behavior of the 1.21.11 fixes and upstream master changes. Reuse ShaderDrawScope, ImmediateDraw, the native scene backend, existing form passes and domain project/archive utilities. No second rendering backend, copied legacy monolith or Gradle configuration changes are required.

Cubic and weighted model draws keep the actual program vertex format and per-limb glint fading. Native masked soft-item layers retain their mask sampler, while retained structures bind the layer's texture and sampler. Structure buffers use the native moving-block layers to avoid applying entity shading over baked shading; Iris pipeline destruction invalidates cached structure lighting. Framebuffer forms preserve isolated fill state, camera-relative content lighting, native lit/unlit composites and PBR format selection. Depth effects resolve the native render target explicitly, and secondary world views keep their deferred draws and Iris eligibility scoped to that view.

Adapt Mojang names and the 26.1 contracts for TextureAndSampler, GlDevice framebuffer lookup, packed color masks, particle codecs, multiblock placement, Iris program setup and native pipeline builders. Server action session tracking remains separate from playback damage control. Preserve the target branch's deferred GUI extraction and existing scene-render backend contract. Imported historical client fixtures retain their source-version APIs; selected tests are adapted temporarily under ignored build/merge261-validation.

### Validation

Full build and launch configuration passed. Java imports were organized across changed files. Localization key parity passed; incoming translations are preserved from the source merge, with no new translation text authored here. Structural parity does not constitute a complete linguistic or in-client review of every locale.

Runtime checks passed with Minecraft 26.1, Java 25, Iris 1.10.9 and Sodium 0.8.9:
- Glint masks retain transparent texels in UV/Form mappings, with native and shader-pack programs, including shared cubic draws.
- Explicit scene-depth copies match the live source, preserve the caller target, reject depthless sources, and distinguish terrain/actors. Impact silhouettes, DOF and underwater fog pass with shaders enabled and disabled.
- Procedural PBR normal/specular maps, material updates and neutral resets pass under Iris.
- One live structure renderer survives shaders enabled -> disabled -> enabled and a pack reload: baked shading is rebuilt, GPU buffers are replaced and unchanged caches are reused.
- All 32 framebuffer outline combinations pass across native and Complementary modes, including nested targets, world/UI scopes and both arm previews.
- Standalone glint policy, alpha-mask transformation, film archive round trips/rollback and projected-sphere checks pass. ProjectedSphereCheck covers 3672 surface samples.
The temporary outline fixture uses the current Outline modifier API rather than the removed form outline properties. Client fixtures run in disposable build directories and are retained there with their logs. Complementary logs its existing unknown BIOME_SULFUR_CAVES expression while its pipeline and selected checks pass. These checks are representative rather than exhaustive compatibility tests.

Leave this merge staged and uncommitted for user review.
