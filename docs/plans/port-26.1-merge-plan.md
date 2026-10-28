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
