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
