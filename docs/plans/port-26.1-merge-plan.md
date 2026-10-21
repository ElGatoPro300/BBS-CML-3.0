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
