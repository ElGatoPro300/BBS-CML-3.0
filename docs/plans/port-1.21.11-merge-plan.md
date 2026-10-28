# 1.21.4 merge into 1.21.11

Resolve forty conflicted files without replacing 1.21.11 graphics and entity
adapters with obsolete 1.21.4 APIs. Preserve replay actions, actor presentation,
procedural player poses, HUD clips, property editing and outline stability.
Use existing ImmediateDraw, GuiQuadMesh, ShaderDrawScope, FormRenderCommands,
WorldRenderScope and RenderPassState; adapt imported HUD scopes and painters to
the 1.21.11 deferred GUI and GPU projection contract. Keep persistence on the
version's ReadView/WriteView contract. No Gradle changes or CML 2.x imports.

Resolve conflicts, compile main and client, then fix API mismatches in merged
files. Organize every changed Java file's imports and check localization parity.
Verify an isolated client and representative affected rendering with and without
shaders; document any testing limitations. Leave the merge uncommitted.

## Implementation and verification

- Resolved all forty merge conflicts while preserving the 1.21.11 native
  render queues, GPU projection buffers and deferred GUI contract.
- Adapted entity persistence to ReadView/WriteView and updated entity, player,
  damage, sound, riding, camera, model and item rendering APIs.
- Registered the actor animation tracked-data handler through Fabric.
- Added ActionEntityData for native entity persistence, HudGuiRenderer for
  isolated deferred HUD painting and GuiRendererMixin for its render target.
- Added PixelReadScope to isolate CPU selection reads from native screenshot
  pixel-pack buffers and layout; this fixes a reproducible native selection crash.
- Kept scene effects before screen overlays. Scene-copy sampling explicitly
  isolates the native sampler so mipmap requirements cannot black out the image.
- Organized all adapted Java imports. Localization parity passed for all 44
  checked files; no translation keys were introduced or changed by this port.
- Full Gradle build passed. No Gradle configuration changes were made.
- Ran an isolated client against a copied verification world. Checked item
  component round trips, HUD snapshots, bobbing channels, eating, offhand shield,
  gliding, sleeping and scoped mob poses; actor pickup remainder, inventory drop,
  use, damage/death and projectile entity loading also passed.
- Inspected film captures with shaders disabled and BSL enabled, including HUD,
  bossbar divisions, subtitles, outlines and active color effects/letterbox.
  Evidence lives in ignored build/port-12111 (logs, verification text and PNGs).

The fixture is an in-memory film; server film lookup messages for port_hud_check
are expected because that fixture is not saved. This is representative regression
coverage, not exhaustive testing of every shader pack, clip option or gameplay
interaction. Other port branches were not changed. Leave the merge uncommitted
until the developer requests its commit.


## Follow-up parity merge (2026-10-28)

The developer authorized the merge commit and propagation through the newer
version branches. Preserve the 1.21.11 render-pipeline, immutable GPU projection
slice and deferred GUI adapters. No Gradle changes are required.

Framebuffer children enter ModelOutlineRenderer.renderTarget in the existing
scoped offscreen path. The composite's geometry is built separately for outline
capture and ImmediateDraw submission; no obsolete BufferRenderer or ShaderProgramKey
is restored. Picking keeps its native target and index contract.

Subtitles keep master raster padding and placement while rendering glyphs through
HudGuiRenderer with raster dimensions. The blur uniform keeps the version's raw
GL program binding and uses the shared radius/raster constants. Bone checkmark
alpha remains in the submitted vertex color; the deferred GUI pipeline owns
blending instead of obsolete immediate RenderSystem blend calls.

The modern regression fixtures isolate pixel-pack buffers and submit pending
title-screen GUI commands before clearing diagnostic targets. MergeCommonUiClientCheck
uses the real deferred GUI painter for opacity, filtering, nested channel folding
and undo snapshots. The original data/selection assertions are reused, not replaced
with implementation-only mocks. Other 1.21.4-specific fixtures remain historical;
modern runs use the adapted screen/outline fixtures and the combined GUI fixture.

Full build and remapping pass. Follow-up native results are recorded in
build/merge12111/results.json; archive and bone-mark persistence checks run there
as standalone Java checks. Global locale gaps predate this merge and are tracked
separately from the five newly merged keys, which exist across all supported locales.

### Cached framebuffer bindings

The native outline regression check exposed a cached framebuffer binding left behind when a raw GL deletion released the currently bound framebuffer. Reusing its numeric ID caused Minecraft to skip a necessary bind. `Framebuffer.delete()` now uses `GlStateManager._glDeleteFramebuffers`; outline depth copying also uses the cached binding entry point so read bindings remain synchronized. The check retains its binding and pixel assertions.

The retained-layer mask draw now enters `ShaderDrawScope`, matching retained model rendering. Minecraft 1.21.11 stores projection and dynamic transforms in uniform buffers; setting legacy individual uniforms alone does not bind those blocks. The scope also preserves samplers and the destination target.

Native outline checks pass all 32 parent/internal/nested/world/UI combinations across vanilla and Complementary r5.9.3. GUI checks preserve 30% / 100% checkmark brightness (76 / 255), nullable undo, marked-bone state, independent body-part folding, persistence, and rendering all 22 locales. GUI pixel readback uses the actual window surface dimensions and scale because Minecraft converts deferred scissors using that window.

Pose layout resize/scroll checks, repeated clipboard probing, and bundled asset export/import checks also pass in the native 1.21.11 client. Standalone film archive and bone mark persistence checks pass. Full build/remap and formatting checks are required before the authorized merge commit. Global localization parity still reports the unchanged pre-existing gaps (9 keys in most locales, 16 in az_az/he_il); all five incoming keys are supplied in every locale.
