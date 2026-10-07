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
