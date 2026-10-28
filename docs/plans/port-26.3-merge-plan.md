# 26.2 fixes merged into 26.3

Resolve six conflicts while preserving native RenderPearl bindings, BBS uniform blocks, reverse-Z projection/depth handling and platform input codes. Retain per-bone materials, intrinsic subtitle rasterization, aspect-preserving screen layouts, persistent overlay geometry and quad-compatible deferred GUI curves/envelopes. Extend existing adapters; do not change Gradle configuration.

Compile main/client, adapt automatically merged API signatures and regression fixtures, organize modified Java imports, check conflict markers and localization parity, then verify representative client/GPU behavior with shaders disabled and enabled. Leave the merge uncommitted until requested.

## Verification

- Resolved all six conflicts. Kept RenderPearl program/pipeline types, BBS uniform blocks, reverse-Z projections and InputCodes for SDL-backed input. Intrinsic subtitle sizing and blur compensation now use the native subtitle block.
- Adapted the material renderer and deferred GUI triangle adapter to the native pipeline and VertexConsumer contracts, including UV3. The obsolete interface shadows setting remains removed.
- GPU material testing reproduced a first-draw failure: resolving a cold pipeline's vertex array unbound the explicit shader program, dropping the first cubic material. ImmediateDraw now reselects that program before geometry submission. The isolated cold-start material test and the full client run passed after this correction.
- Adapted fixtures to RenderPearl GL/GPU types, explicit color/depth target formats and platform input constants. Pure material persistence, inheritance, UV and interpolation checks passed.
- Full Gradle build passed. Modified Java imports were organized and localization key parity passed; no translation keys or Gradle configuration were changed by the adaptation.
- Final client/GPU checks passed with shaders disabled and the Complementary pipeline loaded: CPU/VAO per-bone cubic materials, weighted BOBJ/scene overrides, actual Mithai assets, Pose/Limbs controls, screen overlays at 720p through 4K, portrait/square/ultrawide transitions, stable subtitle rasters, replay sections, model palette layout, overlay persistence, scroll isolation, text input, interpolation geometry/layering and translated export overlays. Reviewed material, interpolation and portrait export captures. No fixture failures or OpenGL errors were reported in the final run.

Evidence is in ignored build/merge-26.3-check. This is representative client/GPU coverage rather than exhaustive world or shader-pack compatibility testing. Leave the merge uncommitted until requested.

## Master parity follow-up (2026-10-28)

The user approved verified merge commits through this final branch, superseding the earlier uncommitted instruction. Retain RenderPearl programs and pipelines, BBSUniforms for subtitle blur/size, native geometry, reverse-Z depth and platform input. Merge framebuffer child outline isolation, supplier-based composite mask capture, ShaderDrawScope uniform binding and cached framebuffer lifetime fixes. Preserve fixed subtitle raster padding, bundled archive assets and the common UI changes. No tracked Gradle changes. Verification evidence lives in ignored build/merge263.

Full build/remap, import organization and language parity pass. Standalone film archive and bone mark persistence checks pass. Native screen checks pass from 720p through 4K, including framebuffer gizmo transforms and 306 fractional shadow variations per mode with vanilla and Complementary.

All 32 parent/internal/nested/world/UI outline combinations pass across vanilla and Complementary; reviewed the nested world shader capture showing both independent contours. No target-binding or OpenGL assertion failures occurred.

Combined native GUI checks pass with checkmark brightness 76/255, nullable undo/redo, marked-bone filtering, nested body-part folding, persistence and 22 rendered locales. The full verified chain can now be committed. These are representative client/GPU checks, not exhaustive world/shader compatibility certification.
