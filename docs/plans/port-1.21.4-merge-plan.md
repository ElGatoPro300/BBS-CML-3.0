# Master merge into 1.21.4

Resolve the eighteen conflicted files while preserving master replay actions,
HUD composition, empty-buffer guards, gizmo layout, and scoped rendering state.
Keep the 1.21.4 adapters: shader keys, ProjectionType, entity render states,
server-world damage and ActionResult item use. Do not change Gradle or other
branches. No implementation is imported from CML 2.2.

Compilation also exposes moved player animation APIs. Use a client biped render
state adapter for procedural poses and extend the existing scoped mob pose
context for consumption hooks. Wings use vanilla ElytraFlightController updates.
Record client-only distanceMoved through Recorder rather than importing client
entities into main replay classes. Boss sprites use packed vertex tint and atlas
UV cropping because DrawContext no longer exposes global shader color.

ActorEntityRenderer keeps its render-state contract and carries the actor into
the replay presentation adapter. Shadow radius uses the state overload and
depth testing restores the caller's state. HUD render scopes capture and restore
the projection type as well as the matrix. Screen clips use the master shared
composition paths with version-specific projection calls.

Resolve conflicts first, then compile to locate silently merged API mismatches.
Verify import order, localization parity and isolated client startup and affected
rendering with shaders disabled and enabled. Leave the merge ready for review;
do not commit it unless requested.

Validation completed on the isolated 1.21.4 client (Iris 1.8.8, Sodium 0.6.13):
- Main and client compilation, JAR remapping and access-widener validation pass.
- Recorded eating, offhand shield, gliding and sleeping biped states pass.
- Actor pickup, exact item remainder, inventory drops, damage/death and projectile
  NBT loading pass with the server-world APIs.
- Item component serialization and explicit hand-bobbing capture pass.
- HUD, boss sprite tint/progress, subtitles, model/mob forms and outlines render
  without GL errors with shaders disabled and with BSL v10.1.3. Captures inspected.
- Vanilla render layers rebind the main framebuffer in this version; the existing
  RenderLayer hook now restores the scoped HUD surface around each layer draw.
  HUD matrix stacks and projection are restored on scope exit.
- Elytra fallback texture uses the equipment/wings location; wings do not enter
  the humanoid armor pass in UI previews.
- Import ordering and localization key parity pass; no translation keys changed.

Runtime fixtures, logs and captures are under build/port-1214 and are not shipped.
These are representative port checks, not exhaustive coverage of every shader
pack, multiplayer server or replay action. Other branches and Gradle are unchanged.


## Follow-up merge of the nine master fixes (2026-10-28)

The merge direction is master into 1.21.4. The target retains Minecraft 1.21.4,
its mappings, Java release and renderer adapters; build.gradle and
gradle.properties are unchanged relative to the target branch.

The explicit conflicts were UISubtitleRenderer and ScreenClipResolutionCheck.
Subtitle raster dimensions and maximum blur padding come from master, while
ProjectionType.ORTHOGRAPHIC and HudRenderScope.bindSurface retain the 1.21.4
rendering contract. The fixture keeps both the framebuffer gizmo matrix checks
and the fractional-shadow pixel stability checks.

New fixtures from master use the 1.21.4 projection, framebuffer constructor,
clear and fog APIs. No assertions are removed to make the port pass. The checks
run in build/merge1214/run, isolated from user worlds and settings. Temporary
Gradle init configuration and fixture binaries stay under ignored build output.

Compilation and remapping pass. The archive and persisted bone-mark checks
pass. Native screen-overlay checks pass at multiple resolutions, including
306 shadow changes without shaders and with Complementary; framebuffer outlines
pass for nested parent/child targets in world and UI scopes in both modes.
Further fixture results are recorded in build/merge1214/results.json.

The five localization keys introduced by the merge exist in every supported
locale. Global language parity still reports the same pre-existing gaps as
before the merge (nine keys in most locales, sixteen in Azerbaijani and Hebrew).
Those existing localization gaps are not silently treated as a passing global
parity check.

The merge remains staged for review until a merge commit is requested. The newer
branches still need this merge propagated in order: 1.21.4 -> 1.21.11 -> 26.1 ->
26.2 -> 26.3. The 1.20.4 and 1.20.1 branches already contain master 01936aa89.

The bone-filter GPU fixture declares its native test surface through the existing
HudRenderScope hook and restores the GUI model-view depth after scope entry.
Without this 1.21.4 fixture adaptation, font layers rebind the main target and the
brightness readback measures unrelated pixels. With the actual test surface,
unchecked checkmarks measure 76/255 and checked checkmarks 255/255; the original
30-percent assertions remain unchanged. Filtering and controls render across all
22 locales. No production opacity workaround or relaxed assertion is introduced.

All eleven follow-up checks passed: FilmProjectCheck, PoseBoneMarksCheck,
ScreenClipResolutionCheck, FramebufferOutlineClientCheck,
FormNullableUndoClientCheck, TextureBrowserLiveCheck, PoseBoneFilterClientCheck,
BodyPartTrackCollapseCheck, PoseEditorLayoutCheck, ClipboardClientCheck and
FilmProjectAssetsClientCheck. Imports and staged whitespace checks pass.

## Master 3eeb77968 into 1.21.4 (2026-12-01)

Resolve the three conflicts in CubicTextureRenderer, BOBJModelVAO and
FramebufferEmission by retaining the 1.21.4 texture binding and upload-state
adapters alongside master's limb glint fade and PBR format handling. The new
soft item glint layer uses SOFT_ARMOR_GLINT_KEY, matching the existing 1.21.4
armor layer rather than the older supplier-based shader phase constructor.

Build, remapping and access-widener validation pass. GlintCheck,
GlintAlphaMaskCheck, FilmProjectCheck and the client SelectionCatalogCheck pass.
An isolated 1.21.4 world checks framebuffer allocation, clearing and texture-unit
restoration, the new linear-space blur, shared bloom pyramid, DoF and native soft
item glint shader selection. The rendering checks pass without shaders and with
Complementary Reimagined; the blurred test pixel is 182/255 in both modes, with
no OpenGL errors. Temporary fixture sources and logs are retained under
build/master-1214-validation, outside the shipped sources.

All nine added translation keys exist in all 22 locales, placeholder checks and
global key parity pass, and no non-English value is an English fallback copy
(excluding the technical names LabPBR and SEUS). These are structural checks;
they do not establish a full visual or linguistic review of all 22 languages.

Gradle configuration and the other branches are unchanged. Leave this merge
staged until a commit is requested, then propagate it in order from 1.21.4 to
1.21.11, 26.1, 26.2 and 26.3.
