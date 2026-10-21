# 26.1 fixes merged into 26.2

Resolve seven conflicts while retaining native 26.2 geometry submission, render targets and reverse-Z depth conventions. Preserve per-bone materials, intrinsic subtitle rasterization, aspect-preserving screen layouts, persistent overlay geometry and quad-compatible deferred GUI curves/envelopes. Reuse the existing Tesselator, DepthConvention, ShaderDrawScope and HudGuiRenderer adapters; do not change Gradle configuration.

Compile main/client, adapt imported API signatures and regression fixtures, organize modified Java imports, check conflict markers and localization parity, then verify representative client/GPU behavior with shaders disabled and enabled. Leave the merge uncommitted until requested.

## Verification

- Resolved all seven conflicts. Retained native render-target ownership, PrimitiveTopology/Tesselator submission and DepthConvention projections/clears, while preserving the incoming screen canvas and deferred GUI mesh fixes.
- Adapted the per-material CPU cubic renderer to the existing 26.2 Tesselator. Shared model draw scopes and per-bone material restoration remain intact. The removed interface shadows setting was not restored.
- Updated client fixtures for explicit GPU texture formats, per-target blend state and Gui overlay ownership. Java 25 fixture compilation and pure material persistence/UV/interpolation checks passed.
- Full Gradle build passed. Modified Java imports were organized, localization parity passed, and no Gradle configuration or translation keys were changed by the adaptation.
- Client checks passed for 720p/1080p/1440p/4K HUD rendering, landscape/Shorts/square/ultrawide transitions, subtitle intrinsic raster stability, framebuffer child gizmo matrices, replay sections, model palette layout, overlay geometry persistence, scroll animation isolation and text editing.
- CPU/VAO per-bone cubic materials, weighted BOBJ/scene material overrides, actual Mithai texture loading, Pose/Limbs controls, interpolation geometry/layering and translated export overlays passed with shaders disabled and the Complementary pipeline loaded. Reviewed interpolation and portrait export captures; no OpenGL errors or fixture failures were reported in the final client run.

Evidence is in ignored build/merge-26.2-check. Coverage is representative client/GPU regression testing rather than exhaustive world/shader-pack compatibility. Leave the merge uncommitted until requested.
