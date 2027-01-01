# Native POV rebuild

## Authorization and reference

Work branch: `feature/bbs-pov-again`.

The developer authorized the native rebuild on 2026-11-12 and confirmed:

- Use a new native save format; importing addon POV saves is not required.
- Use `open-source/BBS-POV-1.0.1-cml3-src` as the functional reference.
- Consult `feature/bbs-pov-native` for technical lessons, without merging its implementation wholesale.

The addon manifest and Gradle properties identify the local reference as 1.0.1-cml3,
targeting Minecraft 1.21.1 and BBS 3.0-beta-7. Its README retains older FS/version
references, so behavior must be checked against source and in-game observations.
The target currently uses Minecraft 1.21.1 and BBS 3.0-beta-8.

## Phase 0: impact and boundaries

This is Phase C feature work on existing replay, camera, HUD and recording systems,
followed by Phase D verification. Rendering requires vanilla and Iris checks.

Reuse `ValueGroup`, `KeyframeChannel`, `FormProperties`, `HotbarContent` and existing
replay copying/serialization. Later extend `FilmPovController`, `FilmRecordingSession`,
the camera registries and `FilmDockLayout`; do not add a second HUD or dock engine.

The first increment affects more than five files including documentation and checks.
Keep its runtime effect limited to a new replay data group and timeline shifting.
Existing films load with empty POV tracks. Do not populate implicit tick-zero keys:
constructing a recorder must not create authored animation.

New data classes have no engine imports, recorders or renderer state. Item snapshots
use strings, as the existing native HUD does; Minecraft item conversion belongs to
adapters. Existing `Value` and keyframe infrastructure still has transitive engine
dependencies; this increment does not claim to make that infrastructure standalone.

## Blueprint and delivery order

1. **Replay data foundation:** add `ReplayPov`, `PovHandTracks` and `PovHudTracks`
   in `film.replays.pov`. Attach them through `Replay.pov`. Reuse native HUD content
   for its property tracks; add POV presentation, cursor and inventory tracks.
   Keep base hand forms and dynamic limb/bodypart properties in existing Value types.
   `PovTrackGroup` centralizes channel construction/registration for the two groups.
2. **Camera:** introduce the native camera clip and a shared camera source resolver.
   Extend the existing editor first-person mode. Resolve missing/deleted sources
   safely, overlapping clips deterministically, and restore normal camera state.
3. **Hands:** record/sample hand state, render scoped hand passes, restore temporary
   player/render state in `finally`, and verify vanilla/Iris depth interactions.
4. **HUD and recording:** connect recorded HUD snapshots to editable overrides,
   complete selective recording and timeline editing without duplicate channels.
5. **POV editor:** mount Hotbar, Hand, Bodypart and Actions sections in the shared
   dock; use native property editors, undo and localized labels in every locale.
6. **Actions and extras:** inventory/GUI, chat, menus, effects, sounds and other
   reference behavior. Inventory actual reference features before each subsystem.
7. **Release verification:** complete client/export/shader regression checks and
   remove experimental gates only after the relevant workflow is verified.

First-increment public contracts:

- `Replay.pov`: per-replay native persistent data, default inactive.
- `ReplayPov(String id)`: owns camera defaults, hand and HUD groups.
- `ReplayPov.shift(float ticks)`: shifts owned animation channels once, including
  nested HUD property tracks and dynamic form properties; static values do not move.
- `PovHandTracks(String id)` and `PovHudTracks(String id)`: constructors create
  registered, empty channels. They do not record, draw, access Minecraft or set defaults
  by inserting keys. Empty tracks mean the runtime uses its explicit fallback.

Camera defaults preserve normal view unless POV is explicitly enabled. Hand arm
visibility and item visibility remain separate concepts. Item snapshots are opaque
serialized data, never natural-language UI defaults.

## Risks and verification

- Reordering/deleting replay sources: prefer stable replay IDs when implementing
  camera selection; inspect existing source contracts before extending them.
- Seeking/export: samples must derive from film time rather than wall time.
- Replay copy/shift: ensure nested tracks neither alias nor shift twice.
- Existing addon coexistence: do not claim support until tested; avoid shared IDs.
- Preserve the author's attribution and MIT notice from the local reference.
- No Gradle changes, mass branch cherry-picks or new mutable global render state.

For increment 1, compile/build, organize every changed Java file and run a focused
fixture for empty/default data, save round trips, deep copies and fractional shifts.
Run the fixture in the Fabric client too, exercising real Replay construction and
old-film loading. Compilation/fixture success is distinct from manual editor testing.
No UI strings are introduced in this increment.

## Continuing implementation contracts (2026-11-12)

The developer requested continued implementation of all stages in this session.
Camera, hand playback, capture and UI are authorized together; verify each compiled
increment before extending the next. Preserve the current addon behavior as the reference.

- `PovCameraClip` extends the existing `EntityClip`: its selector automatically
  participates in `ReplayReferences.remap` on reorder/delete. This existing native
  reference contract is preferable to introducing a second stable-ID mechanism.
- `PovCameraClientClip` resolves camera math through `PovCameraRig`; only the highest
  enabled overlapping POV clip affects the camera. Disabled/missing sources do nothing.
- `PovPlaybackFrame` resolves film/replay/entity/time from the active camera context
  or the editor's existing first-person mode. No persistent global active-frame slot.
- `PovCapture` owns capture in a recorder/editor take. `PovRecording` merges only
  recorded channel ranges and preserves authored form/presentation tracks.
- `PovHandPlayback` executes scoped vanilla hand calls through an invoker; temporary
  item-use/player state must be restored even if drawing fails. Existing vanilla/Iris
  hand hooks remain the integration point. Custom model arms/depth require separate
  verification before being declared implemented.
- `UIPovReplaySection` mounts in existing replay properties. `UIPovCameraClip` uses
  the native clip properties/undo path. All added labels must be translated in every locale.
- `PovHudRenderer` uses the existing HUD surface/painter and replay snapshots;
  avoid an independent hotbar implementation.
- `ItemSnapshotKeyframeFactory` retains engine-independent item strings and discrete
  interpolation while `UIItemSnapshotKeyframeFactory` presents the normal item picker.
  The existing `HotbarContent` constructor retains its original behavior; a factory
  overload lets POV use typed snapshots without changing existing HUD clip saves.

Risk areas: actor-source visibility, temporary hand state, overlapping clip ordering,
paused interpolation, capture range merging, shader/offscreen passes and localization.
These require runtime checks, rather than treating a successful build as visual parity.

## Progress

- Planning: confirmed source and save compatibility decisions.
- Increment 1: implemented and verified on 2026-11-12. `gradlew.bat build` passed.
  `python tools/check_pov_replay.py` reported PASS inside the Fabric client with
  Iris/Sodium loaded and shaders disabled. The fixture verified new replay defaults,
  save/load, fractional interpolation, independent copies, nested/dynamic channel
  shifting and old replay loading. The result marker is
  `build/PovReplayCheck/result.txt`; the captured run is `build/pov-replay-check.log`.
  A startup resource-loading shutdown race in the first fixture run was corrected
  by waiting for the splash overlay to finish; the final client run exited cleanly.
- Native camera clip: implemented, including first/back/front perspectives, offset,
  FOV, head following and independent hand/HUD/crosshair flags. Reuses native index
  remapping for replay reorder/delete. Highest enabled overlapping POV clip wins.
- Hand playback/capture: implemented for vanilla items, swing/equip progress, use
  animation, handedness and bobbing. Temporary inventory/use state is restored after
  drawing. Iris classifies recorded items into solid/translucent passes.
- Model arms: native configured first-person slots are reused, with authored pose,
  texture, color and dynamic form-property sampling scoped to the draw. Initializing
  the animator before an arm-only draw and restoring shared group visibility were
  necessary to avoid silently falling back to vanilla arms or leaking visibility.
- HUD: native recorded snapshots plus animated overrides, layout, visibility and
  crosshair rendering. There is still one persistent `bbs:hud` recording track.
- Recording: opt in through replay properties > POV > Record POV. Supports the
  existing in-editor and outside recording paths. Only captured channels replace
  their take interval. The editor commits movement and POV in one replay undo scope.
- Editor: POV section in existing replay properties, a POV replay timeline category,
  native clip inspector and item-picker inspectors. No second dock/layout system.
  Empty old replays do not add POV sheets to the combined timeline. Turning capture
  off does not disable preview of existing POV animation.
- Localization: eight added keys in all 22 locales. Runtime resolution/language
  switching passed in all locales; English, Spanish and Chinese controls were rendered
  and inspected. Strings are translated rather than English fallback copies.

Verification performed:

- `gradlew.bat build`: passed after integrating the camera, capture, HUD, model-arm
  adapter and typed item inspectors.
- `python tools/check_pov_replay.py`: PASS for persistence, independent copies,
  fractional shifts/sampling, legacy replay loading, clip overlap, source remapping,
  recording-run reduction, bounded take merging and language switching.
- `python tools/check_pov_ui.py`: PASS for control bindings, item-picker selection
  and nonblank offscreen UI rendering. Images: `build/PovUiClientCheck/*.png`.
- `python tools/check_pov_world.py`: PASS in an actual temporary world, without
  shaders and with Complementary Reimagined r5.9.3 IRLights on Iris. Captured enchanted
  opaque and translucent blocks, disabled hands, third-person actor visibility,
  scoped player state, a tinted native model arm and returning to normal player hands.
  Images: `build/PovWorldClientCheck/*.png`. The tinted model arm was also checked
  with shaders (`iris-custom-arm.png`). Normal playback stop restores the real
  player's sword/HUD (`stopped.png`).
- A diagnostic 1280x720 surface was captured using the existing world-export window
  session. Visual inspection found compositor artifacts after resizing with Iris,
  also present in the scene-only probe with POV hands/HUD disabled. These captures
  (`export-1280x720.png`, `export-scene-only.png`) are diagnostics, not export parity
  passes. Resolution/temporal-target handling needs investigation before export sign-off.
- Imports organized on every changed Java file; language parity passed.

## Native port verification status

### Master integration blueprint

Integrate master 9694ab967 into the dedicated POV branch through the existing
in-progress merge. Preserve its impact-frame pre/post depth capture and the POV
world/replay depth scopes in BBSRendering.renderCoolStuff. Terrain capture runs
before replay drawing, with both paths retaining their scoped framebuffer state.
Update ReplayChannelSheetBuilder for master's permanent category tabs and All
category, removing the obsolete replay-tabs switch. All includes enabled/authored
POV sheets while the four POV categories retain their filtered channels. Native
clip locking and pending-key interpolation remain shared by POV clips/editors.
Verify compilation, All/POV categories, locking and inherited key extras in the
actual client, impact effects with POV depth under vanilla/Iris, and full existing
UI/data/world/export regressions. Preserve both branches' localized strings and
run the import and language checks. No Gradle changes are required.

The integration resolves the explicit BBSRendering conflict and the obsolete
tabsEnabled/ReplayCategory.POV fallback left by the automatic merge. All now
includes authored/enabled POV channels, with overlay authoring menus available
there too. Dedicated Hands/HUD/Bodyparts/Actions filtering remains intact. Actual
client checks pass All coverage, inherited pending color interpolation/no-shading
extras, and locked POV clip move/delete protection followed by unlocked deletion.
The new impact shader paints actual POV frames with terrain/scene depth textures
under vanilla and Iris. Full prior world/export/audio checks also pass.
Logs are build/pov-master-ui.log, build/pov-master-data.log and
build/pov-master-world.log. All merged locale files pass key parity.

### Moving-emitter reconstruction blueprint

Use an optional per-birth EmissionTransform sampler on the existing isolated
VanillaParticleEmitter. It supplies owned position, rotation, velocity, spread and
size for the exact integer source tick after the normal frequency/filter gate.
Ordinary form emitters keep their existing synchronization path. PovParticleRuntime
installs/releases the sampler, and a focused PovParticleEmissionTransform adapter
shares transform math between the current configuration sample and historical
births. Actor position/yaw use sourceTick + clip.tick - sourceOffset, including
bursts and trimmed clips. World/view samples retain their native coordinate rules.
Keep configured scale distinct from per-birth scale so animated transforms do not
reset live particles. Preserve native seeding, aging, scope isolation and budgets.
No persistence, localization or Gradle changes are needed. The addon remains a
behavioral reference, with no copied renderer or second simulation engine.

Verify exact native particle state for sequential playback versus direct, reverse
and fractional seeks with moving/rotating/scaling actor/world/view emitters,
trimmed/moved clips, bursts, seed repeatability, paused edits and ordinary forms.
Run these checks after resource/world startup and with vanilla/Iris active, then
run existing UI/data/world/export regressions and the final build.

Paused edits to an earlier trajectory key can leave the destination transform
unchanged. Subscribe to the existing Value post-notifications for the source
replay and clip, mark the owned simulation dirty, and detach on clear/source or
actor replacement. BaseValue gains removal of one specific post-callback to retain
the existing UI listeners and avoid keeping retired particle runtimes alive.
Verify an exact stationary-marker trail independently of the sampler, followed
by historical paused edits with unchanged end positions and callback cleanup.

### Moving-emitter reconstruction verification

Each emission now samples its clip transform, velocity, spread, size and actor
position/yaw at its own source-local birth tick. The independent stationary-marker
check retains distinct historical positions instead of collapsing the trail onto
the destination. Editing an earlier transform or actor key while paused also
rebuilds the trail when the destination position is unchanged. Retiring the
runtime detaches its own callbacks and preserves the other source listeners.
Detaching during an active notification also leaves later listeners running.

Actual native flame/crit/block-marker particles match continuous playback exactly
for actor/world/view emitters, including translation, rotation, nonuniform/negative
scale, particle size, 220-tick direct/reverse/fractional seeks, trimmed/moved clips,
bursts, deterministic seed replacement and save/load. These checks pass with both
vanilla and Iris active. The existing ordinary particle-form, isolated-queue,
item-use visibility, impact depth, hand/editor and H.264/AAC export checks also
pass. Log is build/pov-moving-world.log. This resolves the last identified
functional port gap for the supported Minecraft 1.21.1 scope. Particle budgets
remain documented runtime policies. Other versions/packs are additional
compatibility coverage.

Final native UI/data checks and ./gradlew build pass. Logs are
build/pov-moving-ui.log, build/pov-moving-data.log and build/pov-moving-build.log.
The JAR includes the birth-transform sampler and excludes fixture classes.

The native port covers the reference workflows on the current Minecraft 1.21.1
branch. The implementation uses the approved new format. The checks below record
the tested behavior and bounded runtime policies.

- The current reference has nine visual action families: GUI, menu, camera shake,
  particles, boss bars, status effects, toasts, chat and screen effects. Recorded
  hurt/death shake, boss bars and status HUD now have native replay tracks.
  The native visual-action clip lane now supports recorded/hand-authored chat and
  notifications and pause/death/sleep menus in the shared action dock. GUI capture/
  native rendering covers 33 inventory/creative/registered container types, including
  merchant components, inventory effect sidebar, actor preview and enchanting-book
  animation, books, mounts and game-mode selection. Screen effects and particles
  now have native capture, editable clips and playback. Notifications now include
  all 43 reference templates, rich source text, native preset selection and wrapped
  cards. Command completion capture/playback now includes the actual native rows,
  selection, scroll, ghost suffix, syntax colors, tooltips and usage/error messages.
  History respects chat width, height and opacity options, clamps wrapped-line scrolling and preserves native message indicators.
  Camera shake, boss bars and status effects use replay-owned keyframe tracks.
  The POV Actions/HUD timeline menu creates and removes authored boss/status rows
  through native undo. Boss color and segmentation use localized choice controls.
- Head-bone camera, configured Cubic/BOBJ first-person arms and model-arm attachments
  are implemented, as are root camera-space standalone bodyparts. Hand-bone
  gizmos/picking now share the native form editor's first-person scene. Cubic and
  BOBJ mesh picking, pose origins, undo/redo and orbit fallback pass in the client.
  Selective world/replay hand depth now executes in
  vanilla and both Iris hand passes, with scoped restoration and owned resources. The current CML
  reference contains no MobForm-specific Java path; native fallback rendering stays
  in place rather than treating an unimplemented reference feature as port scope.
- Native Hands, HUD, Bodyparts and Actions keyframe categories share the existing
  dock. HUD component transforms, inventory grid and cursor presentation/editing
  are implemented, as is full inventory/container/creative GUI reconstruction.
  The dedicated held-item viewport now shares mesh picking, gizmos and undo with
  the native form editor. Main/off edits preserve independent selected replays,
  their source ticks and the other hand. Its preview uses resting hand placement.
  The reference uses BBS's existing playback/video/
  perspective bindings. Native input locking and remapped bindings already pass.
- Actual editor replay-record and video-record buttons pass. A stopped take retains
  authored item poses and supports complete native undo/redo. The 80,000-tick
  persisted timeline passes random/reverse seeks, expiry, shifts and take merging.
  Film export produces exactly 20 H.264 frames for 20 ticks at 20 FPS. Decoded AAC
  verifies two overlapping clips at their authored starts and gains. F4 game-loopback
  export also passes stream, duration and non-silent audio checks.
- Addon coexistence and parity on other Minecraft branches are unverified. This
  implementation targets the current 1.21.1 branch and does not import addon saves.

Particle capture/simulation keeps the bounds documented in its implementation
section. Shader checks cover vanilla and Iris 1.8.8 with the configured
Complementary pack. Other packs and Minecraft versions require their own checks.

## Hurt/death camera increment

Scope: continue the authorized camera/action work with recorded damage tilt. The
reference `CameraShakeRecorder` captures hurt time, maximum hurt time, hit yaw and
death time; `CameraShakeApplier` applies vanilla hurt/death rotations. The existing
native `GameRendererMixin` already repeats the live-entity formula but has no
recorded inputs. The earlier Iris hand hook clears the entire matrix, which would
also erase recorded tilt. Reuse the existing camera hooks and take merge rather
than introducing a second camera or a gameplay damage action.

Contracts and boundaries:

- `ReplayPov.camera` owns `PovCameraTracks` with four empty-by-default native channels
  and selective-capture exclusions. The existing walker handles copy, save and shift.
- `PovCameraTracks.sample(float tick)` returns an immutable `PovHurtSample` using
  discrete timer inputs and elapsed replay time. No look-ahead damage interpolation,
  wall-clock accumulator, retained sample cache or game imports. Exact fractional
  keys and shifts must work. Hurt timers decay to zero; death tilt caps at twenty ticks.
- `PovHurtSample.hurtRoll(float strength)` / `deathRoll()` centralize the math;
  `PovCameraShake` applies the resulting rotations to client matrices. The existing
  live-camera fallback uses the same math. Recorded POV always suppresses the real
  player's hurt tilt, including when playback shake is muted.
- `PovCapture` records the four inputs into the existing take buffer and respects
  `camera.disabled_tracks`. Existing bounded merging and replay undo scopes apply.
- `PovCameraClip.cameraShake` and the existing replay toggle independently mute
  playback. Both have standard localized inspector controls; four tracks appear
  in the existing POV keyframe category. No new dock or private editor is added.
- `GameRendererMixin` resolves the current replay frame in the vanilla hurt hook.
  Iris uses that same hook. Remove the obsolete unconditional hand matrix reset;
  suppress live bobbing at its original hook while native hand bobbing remains scoped.
  Damage-shake switches do not mute locomotion bobbing, matching the reference's
  separation of baked damage shake from walking movement.

Affected areas: two pure camera data classes, one matrix adapter, replay/clip data,
capture, two renderer mixins, existing replay/clip/timeline inspectors, five labels
in all 22 languages, and the three existing client fixtures. No Gradle changes.

Verification target: empty/legacy defaults, deterministic sub-tick sampling and
seeks, fractional shifts, save/copy independence, take merge, live capture exclusions,
native inspector bindings, all-language resolution, and actual GameRenderer hurt
matrices with shaders off/on. The dedicated addon-style action clips and the prior
Iris export-resolution issue remain outside this increment's completion claim.

Verification on 2026-11-12:

- `gradlew.bat build`: passed; the current 1.21.1 JAR includes this increment.
- `check_pov_replay.py`: PASS, including hurt/death math, no pre-roll, fractional
  exact-key sampling and shifts, deterministic seeks, save/load independence and
  bounded camera-track merging. All eleven POV labels resolve in all 22 locales.
- `check_pov_ui.py`: PASS for replay and clip shake bindings. Rendered and inspected
  English, Spanish and Chinese controls, including the new toggles.
- `check_pov_world.py`: PASS with shaders disabled and enabled using Complementary
  Reimagined r5.9.3 IRLights. Calls the actual mixed-in GameRenderer hurt hook and
  checks its matrix against recorded input while the real player has different hurt
  state. Checks both mute switches, cursor-based rather than live-delta sampling,
  capture of live hurt inputs and a disabled camera recording track. Inspected
  `hurt-vanilla.png` and `hurt-iris.png`; hands, scene tilt and native HUD render.
- Imports, whitespace checks, JSON formatting and language parity passed. The
  existing export-resize diagnostic remains unresolved; this is not F4 sign-off.

## Completion work: head camera and HUD presentation

The developer requested completion of the port on 2026-11-12 under the same native
format and reference decisions. Continue the existing blueprint in dependency order;
the entire addon must not be declared finished merely because one increment passes.

This increment connects previously persisted presentation tracks to native adapters:

- `TrackerTransforms.resolve` centralizes the anchored bone-matrix sequence from
  `TrackerClientClip`; both the existing tracker and POV use it. `PovHeadCamera`
  samples the model's configured head bone, falls back deterministically to a named
  head and leaves the eye camera intact while models load or have no head.
- `PovCameraRig` shares positioning, perspective collision and offsets for the
  timeline and editor. New clip/replay head-bone controls use standard undo paths.
  The reference is behavioral only; do not merge its private tracker implementation.
- `PovHudTracks` adds native inventory/cursor surfaces and normalized cursor position
  tracks. `PovCapture` records inventory visibility, cursor/item/position and the
  existing 27 slots, excluding the CML editor's own screen. Capture exclusions and
  bounded merging still apply. This inventory presentation is not a substitute for
  recreating the reference's crafting/container/creative GUI action family.
- `PovInventoryRenderer` paints the recorded inventory grid/hotbar and pointer/carried
  item through `HudSurfaceRenderer`, without opening screens or changing real slots.
- `HotbarPainter` accepts an optional component pass; existing consumers retain the
  default behavior. `PovHudTransforms` samples the global and component transform
  channels inside scoped draw matrices. New surfaces use existing layout channels.
- `PovTimelineSheets` exposes inventory item pickers, cursor coordinates/visibility,
  component transforms and inventory surface tracks. Reuse existing labels; translate
  six new labels in all 22 locales. No Gradle or private dock changes.

Risks to verify: async model loading, transformed head orientation/scale/anchors,
large world coordinates, cursor scaling in other resolutions, state restoration,
native HUD rendering with shaders off/on, and editor bindings/language switching.
Data fixtures, rendered UI and actual-world fixtures remain the verification path.

The next part of the same authorized increment adds status/boss overlays:

- `PovOverlayTracks` owns dynamic `ValueList` rows keyed by effect registry ID or
  boss UUID. Row identity, visibility, status duration/amplifier/ambient/icon and
  native `BossBarContent` animation serialize through Values; no manual runtime data
  containers become persistent state. Layouts reuse native HUD surfaces.
- `PovOverlayCapture` belongs to the existing take buffer. Capture switches preserve
  authored tracks when a family is excluded. Absent previously recorded sources get
  visibility-off samples. Merge matches source identity rather than mutable row order.
- `PovTrackSampling` centralizes discrete sampling/timer math for hurt and status
  effects. Empty/pre-roll/expired/removed effects are inactive; negative duration
  means infinite. The frame cursor determines all sampling.
- `PovOverlayRenderer` resolves vanilla status sprites and reuses the native boss
  bar painter. Playback draws presentation only and never applies gameplay effects
  or inserts boss bars into the real HUD. Recording uses a read-only boss-bar accessor.
- The existing POV timeline exposes captured rows and surface channels; recording
  toggles use standard replay undo and two new translated labels in all locales.

This overlay increment did not implement the reference's status inventory sidebar.
The later visual clip increments below add chat/notifications/menus; GUI, particles
and screen effects remain open. No native HUD overlay is counted as their implementation.

Hands/editor continuation:

- `ArmBoneVisibilityScope` owns Cubic visibility and skinned BOBJ alpha separately,
  restoring both after the arm draw. Four built-in BOBJ model configurations gain
  native first-person slots. No addon namespace, mixin callback or mutable global
  active-arm hook is required.
- The model renderer draws bodyparts anchored to the selected arm hierarchy through
  its existing bodypart renderer. Other-arm/root parts are not drawn in that pass.
  Scoped POV form properties also apply to child forms.
- Fix the hand palette's target: the replay list's original picker always wrote
  `Replay.form`, regardless of the supplied `ValueForm`. A target selector overload
  now writes `pov.hand.baseForm`, preserving actor forms and copying hands separately
  for each selected replay. Handle an already-open palette without dereferencing null.
- Append four POV categories without changing existing category ordinals. They use
  the shared tab strip and dock. `PovTimelineSheets` prepares editable native bodypart
  property tracks; `PovKeyframeInsertion` keeps insertion within the chosen family,
  preventing new categories from falling through to player movement recording.
- `HotbarAnimationSampler` accepts a bounded history source while preserving its
  existing authored-HUD constructor. POV now reuses native damage feedback and
  pickup pulses, preserving recorded pulse metadata rather than discarding it.
  Optional heart/absorption flash tracks override the corresponding heart rows;
  their labels are translated in every supported language.

Current verification on 2026-11-12:

- Data fixture passed dynamic source-identity merging, status expiration/infinite
  duration, removed/pre-roll effects, persistence, fractional shifts and independent
  copies. All 21 translated POV control labels resolve in all 22 locales. Shared
  HUD history checks cover damage age, previous health and sub-tick pickup pulses.
- World fixture passed without shaders and with Complementary Reimagined on Iris:
  posed head rotation, inventory/cursor/items, HUD component motion, captured status
  icons/boss bars, Cubic arm attachments, BOBJ slots and restoration of bone alpha.
  Live player effects/boss bars remain untouched. Images include `custom-arm.png`,
  `bobj-arm-vanilla.png`, `bobj-arm-iris.png` and `inventory-head-*.png`.
- UI fixture passed rendered English/Spanish/Chinese controls, the real palette
  callback with multi-replay selection and four filtered POV categories. Bodypart
  insertion retains native transform bindings and does not record player position.
- The earlier Iris export-resolution diagnostic remains outside this sign-off.

## Native visual clip lane and chat (2026-11-13)

The authorized actions stage now uses `ReplayPov.actions`, a separate native
`Clips` collection with an extensible registry. These clips describe presentation;
they do not execute gameplay actions. Reuse the existing action dock and inspector
instead of building a parallel timeline. Switching replay category must switch the
collection and factory together.

`PovVisualClip.sourceTick(float)` maps replay time to source-local channels.
Moving a clip moves only its interval; trimming/splitting adjust `sourceOffset`.
The shared keyframe editor must use the same mapping, including key navigation.
`PovVisualMerge.merge` replaces recorded families only inside the take, preserving
authored clips and outside fragments. Generic channel merging skips clip collections.

`PovChatClip` stores immutable rich message snapshots, input, focus, cursor,
selection and scrolling. A take-owned capture reads the real HUD through accessors.
Its renderer uses replay time for fading and the caret, without opening a chat screen
or sending messages/commands. A typed message editor preserves unchanged rich lines.
Native HUD layout/envelopes provide composition. Data, actual world and UI checks
passed; rendered captures show the recorded input/history in vanilla and Iris.
Suggestion popups and exact vanilla chat configuration parity remain open.

The notification increment uses the same clip contract:

- `PovToastClip`: pure native channels for title, description, item and progress,
  plus serialized vanilla texture/type identifiers and native HUD layout.
- `PovToastCapture`: take-owned polling of visible/queued notifications through
  read-only accessors; no global event queue or playback calls to live ToastManager.
  Capture advancement, recipe, tutorial and system content rather than substituting
  invented presets. Preserve component-bearing item snapshots with the native codec.
- `PovToastRenderer`: draw the saved notification with vanilla sprites/item rendering
  and replay-time slide animation; no unlocks, sounds or real notification insertion.
- Reuse a common native visual keyframe inspector for layout and content sheets.
  Capture exclusions and bounded merging apply to notifications independently.

Verification passed native save/copy/trim/merge checks, actual capture of all four
notification families and vanilla/Iris rendering with saved text, recipe icons and
tutorial progress. UI checks render both visual clip timelines in English, Spanish
and Chinese and exercise the real shared action dock's factory/inspector switching.
All 25 POV control labels resolve in all 22 locales. Notify presentation currently
uses the compact vanilla card; long system text, rich notification styling, queued
notification timing and the addon's preset gallery require further parity work.
The addon is a functional reference only; none of its reflective recorder or
monolithic renderer is copied. The prior Iris resize diagnostic is still unresolved.

## Menu and GUI continuation blueprint (2026-11-13)

The developer again authorized completion of the remaining port. The local addon
defines three recorded menu types: game menu, death and sleep; nested options are
excluded. Reuse `PovVisualClip`, its source-local timeline, bounded take merge and
the shared native action inspector. Do not open a real menu during playback.

- `PovText` and its typed factory/editor preserve native rich/translatable components
  as opaque data, with readable plain text for editing. A client text adapter owns
  Minecraft serialization/resolution and is shared with chat rendering.
- `PovMenuClip` owns menu type, recorded canvas size, title/death message/score,
  sleep/background opacity, normalized cursor and a native list of button tracks.
  Buttons preserve saved geometry, text and enabled state. No callback is serialized.
- `PovMenuCapture` belongs to the take. Read actual vanilla screen widgets and death
  fields through read-only accessors. Closing/changing/resizing a menu closes its
  clip; sleep fading may continue after its screen closes. Capture exclusions must
  leave authored menu clips intact. All capture remains behind Record POV.
- `PovMenuRenderer` uses native button painting with inert callbacks and saved text,
  without setting `currentScreen`, changing game mode, respawning or disconnecting.
  Native HUD surfaces gain an explicit paint-size overload to preserve recorded GUI
  coordinates without duplicating framebuffer/state restoration.
- The native clip inspector exposes button/content/layout channels and localized
  recording controls. Presets preserve Minecraft translation components.

Menu validation passed native serialization/deep copies of dynamic buttons,
source-local splits, sleep wake fading and all 27 POV labels in 22 locales.
Actual client fixtures captured pause/death/sleep screens, verified delayed death
button activation, rendered each menu with vanilla/Iris and confirmed that playback
never installs a real screen. Native menu keyframe controls rendered in English,
Spanish and Chinese. These results do not sign off GUI or encoded F4 output.

GUI work follows the same boundaries: saved screen type, isolated item/property
snapshots and native presentation, never the real player's handler during playback.
Search native screen-provider/handler factories before introducing per-screen
texture implementations. Creative/book/merchant/recipe state needs explicit capture,
not guessed defaults or a generic inventory falsely counted as full GUI parity.

GUI implementation contracts after vanilla source inspection:

- `PovScreenClip` centralizes menu/GUI canvas and pointer fields; existing serialized
  menu paths remain unchanged. `PovGuiClip` stores editable slot/property tracks,
  carried item, level/permissions and opaque native metadata through Values.
- `PovGuiPlayer` is an unticked, unspawned client player with its own inventory,
  recipes and handlers. `PovGuiScope` temporarily supplies it to native widgets,
  restoring the real player, interaction mode, creative tab and shared creative
  preview slots even on rendering failure. No global active-GUI flags are introduced.
- Native screen initializers can emit recipe/creative notifications. Client-thread
  sends and screen navigation are suppressed only while this dedicated GUI player
  is in scope. Network-thread traffic remains unaffected. Native world blur is
  excluded from the offscreen surface. No click/keyboard callbacks are dispatched.
- `HudDrawContext` gives native widgets surface-local tooltip/scissor dimensions;
  vanilla's window-based scissor conversion is incorrect for a differently sized FBO.
  Keep framebuffer restoration in `HudSurfaceRenderer`/`HudRenderScope`.
- Reuse vanilla registered screen providers with isolated handlers, then replay
  captured slots/properties/metadata. Inventory/creative, books, mounts and game-mode
  selection require explicit adapters; game-mode screen rendering itself must not
  be invoked because it can apply a command when Shift is released.
- Runtime screens/caches belong to `ClipContext.runtimeData`, not to persistent clips
  or a static map. The existing `clipData` is cleared per camera frame; GUI runtime
  data must survive those clears and be released on work replacement/shutdown.
  Rebuild when world/source/canvas/structure change. Status/animation channels remain
  separate from structural metadata, avoiding recipe-list duplication every tick.

Verify actual screen capture/rendering and failure restoration, blocked replay-side
network/navigation, editable item/property snapshots, creative shared-state cleanup,
and shader-off/on painting before marking GUI families implemented.

The first GUI increment passed actual capture and vanilla/Iris painting for inventory,
creative inventory, 3-/6-row chests, furnaces/blast furnaces/smokers, anvil, crafting,
merchant, dispenser, crafter, beacon, brewing, enchanting, grindstone, hopper, loom,
shulker, smithing, cartography and stonecutter screens. It preserves item components,
property delegates, text-field selection, recipe settings/known IDs and merchant
offers through native codecs. Nonempty trades, creative search, recorded effects
on the isolated player's inventory sidebar and the replay actor's preview were
exercised. Preview assignment does not execute morph hooks or restart animations.

Client fixtures also exercise packet/navigation interception and exceptional scope
cleanup, including player/mode, shared creative cells and entity-dispatcher rotation/
shadows. Actual film screenshots verify GUI composition in vanilla and Iris, rather
than counting standalone surfaces as playback. A test scheduling issue was fixed:
expensive screenshot loops ran before the GUI activation window, allowing multiple
client ticks to pass without rendering; surface existence is now asserted explicitly.

The data fixture passed GUI copy/save/split behavior and runtime-cache lifetime;
the UI fixture rendered native slot/property/layout inspectors in English, Spanish
and Chinese. All 28 POV control labels resolve across all 22 locales. The shared
surface draw context fixes widget scissor/tooltip bounds independently of the real
window. These GUI checks do not resolve the earlier Iris export resize diagnostic
or sign off encoded F4 output. Book/mount/game-mode adapters are the next GUI step.

Additional GUI blueprint after inspecting the vanilla implementations:

- `PovGuiBooks` owns editable rich page tracks, discrete page/count/signing state,
  title/byline and text selection. `PovGuiBookAdapter` captures native readers/editors
  and reconstructs native book screens from saved contents. Book blink counters use
  the separate animation track. Book page text remains in the typed text editor.
- Generalize the GUI view to `Screen` with an optional isolated handler, retaining
  the same sandbox, canvas, pointer and cache. Rebuild book views on sampled book
  state changes; never finalize a book or send its update packet during playback.
- `PovGuiMountAdapter` uses a detached horse-family entity reconstructed from saved
  NBT and native horse handlers/inventory columns. Keep storage and body equipment
  linked to the isolated entity; do not add it to the world or tick it.
- Capture the game-mode selector's chosen enum through an explicit access widener.
  Paint its native sprites/icons/text in a dedicated inert screen. Never invoke the
  vanilla selector's render/checkForClose/apply path, which can execute a command.
  The existing access-widener resource is extended; Gradle configuration is unchanged.
- Native defaults/headers use Minecraft translation components; added editor page
  controls are translated in all supported BBS locales. Verify rich pages, unsaved
  edits/signing/selection, mount equipment/storage, and mode selection without live
  screen, packet, inventory or world-entity changes, in vanilla and Iris.

Book/mount/mode validation: actual capture and surface rendering now cover 33 GUI
variants in vanilla and Iris, including rich readers, unsaved editing/signing and
selection, lecterns, horse/donkey/llama storage and equipment, and all four F3+F4
selections. Render scopes restore the real client; painting emits no packet or
navigation attempts. The inert mode view never runs the command-capable vanilla
render method. GUI item codecs are cached by serialized snapshot/world, with fresh
stack copies assigned to isolated handlers. Book pages/counts use held samples.
Editor page controls have translations in all 22 locales; the UI fixture exercises
English/Spanish/Chinese switching and page insertion. This closes the listed
book/mount/mode step, not the remaining effects, particles or encoded-export checks.

Risks: paused screen capture, read-only accessor mappings, deep copy of dynamic
buttons, rich text persistence, sleep wake tail, disabled death buttons, resize and
offscreen state with Iris. Verify data plus actual client rendering/editor controls,
with shaders disabled/enabled. The reference supplies behavior, not copied classes.

## Current testing workflow

### Empty offhand and editor-export verification blueprint

The reference explicitly draws a visible empty logical offhand, which vanilla
omits. Reuse HeldItemRenderer's arm invoker from PovHandPlayback for that case,
retaining vanilla item/use/map pathways and the existing physical-arm visibility
hook. Validate both painted arms and independent left visibility in actual vanilla
and Iris frames. No global player or form settings are added.

Exercise Film export through the real dashboard and record-video button after the
paused-recording fixture. A companion fixture owns temporary film/audio assets and
settings restoration. Generate two native WAV tones and overlapping AudioClips,
then decode the resulting H.264/AAC stream to verify frame rate, exact frame count,
duration, clip offsets and relative volumes. This supplements the existing F4
loopback test. Reuse native Film/AudioRenderer/WaveWriter and encoder entry points.
This is client verification with no Gradle or production audio changes planned.

The normal editor export exposed a skipped initial frame. RenderTickCounterMixin
advanced the film clock before its first encoder capture, producing 19 frames for
20 ticks at 20 FPS. Capture the initial scene with zero elapsed time, then advance
the existing deterministic export clock. Verify the complete 20-frame film plus
F4 loopback synchronization, including final PBO delivery.

Both empty physical arms and their independent visibility pass in vanilla/Iris.
The actual movie button now produces 20/20 frames, 1280x720 at 20 FPS, with AAC
48 kHz. Decoded 440/880 Hz amplitudes are 0.050/0.100, with the later tone absent
before its authored start. The actual replay-record button/group overlay passes
capture, authored-pose preservation and complete take undo/redo. F4 produces 27
frames and 1.35 seconds of non-silent loopback AAC, with its audio device restored.
Logs are build/pov-final-world.log and build/pov-final-data.log.

Close the normal editor recording check through its actual replay-record button
and group overlay, with a short countdown and stopped take. Verify POV samples
merge, authored item poses survive, and one native film undo/redo restores both
the earlier and captured POV values. Restore temporary countdown settings.
An 80,000-tick persisted replay also checks reverse/random seeks, expiry timers,
source-local clip shifts and bounded take replacement.

### Held-item viewport editing blueprint

Add main/off item buttons to the hand palette. Each opens a native ItemForm editor
whose editable transform is the corresponding main/off PoseTransform before the
vanilla resting item placement. Reuse the native item picker, mesh stencil, gizmo
controller and form undo stack. Small protected factories on UIFormPalette and
UIFormEditor allow a dedicated inspector containing supported stack/transform
controls. The existing arm preview supplies reference arms without selectable IDs.
The item renderer gains a handed draw entry point sharing its existing geometry,
shader and picking pipeline. Scene matrices and rendered placement share one
function. On completion, copy the edited pose into each selected replay at its
mapped source tick, preserving the other hand and grouping native film undo.
Opening or leaving the palette without edits must not write timeline data.
Verify main/off handed placement, actual mesh selection, gizmo origin/gesture
undo/redo, stack editing, independent selected replays and source-local commits in
native client fixtures with vanilla/Iris rendering. Preview uses the same resting
placement as the hand-model editor. Runtime use/swing animation remains sampled by
the established playback pipeline.

Both physical item sides pass actual stencil picking, shared gizmo origins,
gesture undo/redo and one-shot completion in the UI and active vanilla/Iris world
fixtures. Closing unchanged writes no sample. Multi-selection commits preserve
the other hand and independent poses at each replay's mapped opening cursor.

### Authored status and boss overlay blueprint

Recorded overlay rows already have native timeline channels, but a new film needs
an editor entry point to create them. Extend the existing POV Actions/HUD timeline
context menu with a registry-ID status picker and a boss-row action. A focused
PovOverlayMenus adapter creates source-local samples through BaseValue.edit and
refreshes the existing channel list. The clicked row can be removed with native
undo. Reuse BossBarContent and localized native timeline inspectors. Translate
the new menu and effect-channel labels in every locale. Verify actual context
actions, dynamic row add/remove undo/redo, persistence and deterministic expiry.
No additional clip family or parallel overlay renderer is required.

Actual creation menus, registry picker, source-local activation/expiry and dynamic
row add/remove undo/redo pass. Boss palette and segmentation reuse native localized
options. Effect and boss sheet labels show their editable property first, with
the source/title afterward, so short label columns remain readable. All six new
labels have 22 reviewed locale translations, parity/placeholder checks and native
English/Spanish/Chinese UI renders. Log is build/pov-overlay-ui.log.

### Complete native hand-track editing blueprint

Audit every direct PovHandTracks channel against the existing Hands sheet catalog.
Expose omitted model, paint, item pose, visibility, arm transforms, item-use state,
bobbing, render angles, handedness and depth controls in that same editor. Reuse
existing labels where their meaning matches and translate the additional labels in
every locale. Native property factories provide the model picker and the two stable
serialized item-pose roots, main/off, through the existing pose inspector and undo.
Apply the paint channel through ModelForm's immutable ColorEffects/SurfaceColor,
preserving its masks, glow and unrelated settings and restoring scoped runtime state.
Verify complete sheet coverage, native picker/pose edits and undo, persisted values,
painted Cubic/BOBJ GPU output and runtime restoration in vanilla/Iris. This block
does not sign off held-item mesh picking/gizmos in the dedicated hand viewport.

The audit also found the item-use particle switch had no runtime consumer. Capture
it with the hand-use state and tag consumption particle bursts separately from
unrelated nearby particles. The existing isolated emitter gains an optional birth-
tick predicate. Playback evaluates the replay's switch at each emission's birth,
preserving already emitted particles and deterministic reverse seeks. Expose the
same tagged-emission setting in the native particle inspector. Default ordinary
form emitters retain their current behavior. Verify capture classification,
switching, surviving older particles, unrelated emissions, seeks and paused edits.

The native UI check now passes complete sheet coverage, typed main/off item-pose
editing, model selection and grouped undo/redo. Actual client rendering passes
Cubic paint, BOBJ paint and BOBJ no-shading color metadata with Iris, restoring
the shared form after each draw. Capture distinguishes consumption from unrelated
item particles. Forward playback, reverse seek, paused edits and frequency phase
checks pass. All 22 locale files have matching keys and placeholders, with native
English, Spanish and Chinese client switching checked.

### Native capture-family configuration blueprint

Complete the reference bake-family controls through replay-owned capture options.
Add a damage-shake recording switch, independent of its existing playback switch,
and a single native toggle for all action families. ReplayPov owns the option list,
bulk update and aggregate state. The existing property-section edit callback provides
multi-replay updates and one native undo group. Camera capture obeys the new switch
and existing per-channel masks. Disabling capture preserves earlier authored data.
Translate both labels in all supported locales. Verify bulk/individual UI state,
undo/redo, persistence, selective live capture and unaffected playback controls.

The replay section now exposes both controls. Native bulk/family edits, aggregate
state, grouped undo/redo and persistence pass in the UI fixture. Actual live capture
passes with all action families disabled, shake capture independent of playback,
and earlier authored camera samples retained. The two labels switch in all 22
languages, and vanilla/Iris world/export regression checks pass.

### Native chat history verification blueprint

The final history parity pass reuses the current Minecraft chat width, focused/
unfocused height, text opacity and text-background opacity, as the reference does.
Extract history painting from the chat orchestrator into a focused renderer with
wrapped-line scroll clamping, maximum visible rows and the dual-tone scrollbar.
Capture each native message indicator's color in the pure history line value.
Existing native three-argument line construction and saved rows default to no tag.
Verify indicator persistence and GPU width/height/scrollbar bounds in vanilla/Iris,
restoring all changed test options afterward. Layout continues through HudLayout.

### Native chat assistance blueprint

Extend the existing chat clip with rich input formatting and an immutable command
assistance sample. The sample contains completion rows and tooltips, replacement
start, selection, scroll, ghost suffix, hovered row and usage/error lines. A pure
keyframe factory handles persistence, copying and step sampling. Existing native
keyframe controls edit rows and indexes while preserving untouched imported text.
Localized control and sheet labels are supplied across every supported language.

Client-only read accessors sample the current ChatScreen and its existing suggestor.
Capture never requests completions, sends a packet or changes its parser/window.
The shared rich-text adapter converts styled OrderedText and slices input while
retaining styles. Playback paints detached suggestions, usage/error messages and
ghost text on the existing chat surface with film-time selection and cursor state.
Changing authored input invalidates a mismatched captured syntax sample naturally.

Verify native command capture and selection/scroll, styled input, empty/reset states,
copy/save/trim/seek and disabled chat capture, actual GPU surfaces in vanilla/Iris,
native inspector edits and language switching. The current addon is used to inventory
behavior. Minecraft's current suggestor supplies the recorded content.

Verification passed through actual ChatScreen capture, native typed persistence,
source-local forward/backward seeks, completion inspector edits and undo/redo.
GPU surfaces preserve colored input, selected rows and tooltips in vanilla/Iris.
The inspector switches between English, Spanish and Chinese. All 22 locales have
meaningful new labels and pass JSON/key parity. Samples retain at most 256 rows
around the visible window and ten usage lines. World probes now advance at most
once per rendered frame, while paused-recording checks retain client-tick timing.
The combined world run passes native F4 H.264/AAC export with all 26 frames and
1.3 seconds of non-silent stereo audio. UI, replay and world result markers pass.

### Native first-person form editor blueprint

Verification now covers real Cubic/BOBJ arm-only stencil pixels, a camera accessory,
an arm accessory sharing its parent's cached model, native bone selection and gizmo
origins, pose gesture undo/redo and palette completion. Returning to orbit restores
full-body head picking. The selected bone survives undo/redo through standard editor
UI metadata. Actual vanilla/Iris film pipelines pass with the shared editor fixture.
The world fixture also encodes all 21 H.264 frames and 1.05 seconds of non-silent AAC.
BOBJ picking now respects vertex alpha, and stencil allocation, drawing and the
trackball highlight restore their original framebuffer and viewport.

Complete the reference hand viewport through the existing form editor, outliner,
native stencil picking, gizmo controller and undo handler. No second docking shell,
static active editor or copied addon editor is introduced. A nullable
`IFormPreviewScene` strategy on `UIPickableFormRenderer` supplies camera setup,
visible/stencil rendering and matrix collection; ordinary form editing keeps its
current path. UIForm origin/evaluated-rotation queries resolve through that same
renderer so pose and child-part gizmos use the actual first-person placement.

`ModelFormWorldDraw` gains a context-driven arm overload and shared arm-pose/slot
placement. The existing runtime overload delegates unchanged. Native picker shaders
receive the explicit stencil context. Restore the arm visibility mask before drawing
attachments, including children sharing their parent's cached model. Extract the
existing matrix export loop in ModelFormRenderer so normal and first-person matrix
collection reuse bone/child traversal and preserve evaluated rotation data.

`PovHandPreviewScene` draws both configured FP slots using native resting arm
placement, plus unbound camera-space child parts. Draw and matrix collection share
placement math; preview instances own their state. Reuse the native form palette
for selecting forms and editing independent hand copies across selected replays.
When no explicit hand form exists, editing starts from a copy of the replay body.
An existing localized first-person icon switches this scene and ordinary orbit view.
All labels reuse existing localization keys. Root general transforms retain their
runtime semantics; authored camera offset stays in its native replay timeline.

Affected files: native arm adapter/renderer, pickable renderer and its scene interface,
UIForm origin delegation, hand-scene/configuration adapters, replay palette opener
and properties wiring. Verify Cubic/BOBJ arm-only pixels, arm/child stencil IDs,
matrix agreement with actual placement, bone/child editing, undo/redo, palette
completion and independent selected replay values. Re-run ordinary form viewport
checks and the real vanilla/Iris/world/export fixtures to catch shared-renderer
regressions. The current addon supplies behavior/math only, never its global state.

### Selective hand depth blueprint

The existing world/replay interaction tracks are scaffold-only. Implement four
occlusion modes through the existing hand pathways, preserving default rendering
when both tracks are disabled. This is a client rendering change, not a new save
format or gameplay interaction. The addon is a behavioral reference; its static
framebuffers/flags and monolithic depth manager are not imported.

`PovHandDepth` is owned by the native GameRenderer through the same Host pattern as
outlines/glow. Begin each main-world frame by invalidating captures; free its owned
targets when POV interaction becomes inactive and on renderer close. Capture native
world depth before the shared UI/film world stage and world-plus-replay depth after
it, including submitted native consumers. Exclude shadow/offscreen work. No retained
active replay, global scope pointer or cross-film controller state is introduced.

`PovDepthTarget` owns a depth-only framebuffer/texture; scoped capture reads the
current draw target and viewport rather than assuming the window FBO. `PovHandDepthPass`
uses the existing FullscreenPass, RenderPassState and BBSPrograms resource registry.
One shader selects world, replay-only (full depth nearer than world), both or neither,
maps scene depth into Iris's existing 0.125 clip-Z interval, tracks actual hand writes
and merges saved scene depth afterward. Separate accumulated hand-depth ping-pong
targets preserve solid-hand occlusion in the subsequent translucent Iris pass.

Vanilla scopes surround the native GameRenderer hand call after its depth clear;
Iris scopes surround each complete solid/translucent pass, including its unflushable
hand buffers. Every scope closes in finally. Capture/sampling passes restore native
GL state and color masks; resized export targets get matching fresh snapshots.
The existing client disconnect cleanup also releases this per-view depth storage.
Save final vanilla scene depth immediately before its native hand clear; combine
later world writes with the earlier world/replay snapshots without mistaking prior
Iris hand depth for newly drawn world geometry.
The existing keyframed controls/UI labels remain the public authored API.

Affected adapters: GameRendererMixin Host/lifecycle/vanilla scope, HandRendererMixin
Iris pass scopes, BBSRendering's shared film stage, BBSPrograms shader registration,
three focused depth classes and GLSL resources. Risks: deferred consumers, depth
format conversion, stale captures across frames, Iris hand-depth compression,
translucent hand ordering, framebuffer/viewport changes and non-POV state leaks.
Verify actual GPU occlusion for all four modes, preserved prior hands across passes,
scene/color/state restoration and exception/resize/inactive cleanup; then actual
vanilla/Iris film frames and native F4 resized video/audio export.

The real-film fixture adds an opaque camera-relative replay in front of a red hand
accessory and cycles all four modes, checking actual captured depth and displayed
pixels. This exposed that BaseFilmController only checked replay.enabled when
creating entities: its base live render/update gate must also honor the current
enabled value so disabling a replay does not leave its geometry in the depth pass.

Verified in `build/pov-depth-world-frames.log`: all four real film control combinations
hide/show the red hand accessory correctly in vanilla and Complementary/Iris; the
actual early replay-depth capture contains the occluder. Images for the hidden and
visible cases were inspected. The fixture waits for rendered frames instead of
letting catch-up ticks overlap the separate hands-off/menu checks.

GPU checks cover selective world/replay occlusion, geometry drawn after the replay
stage, the compressed Iris interval, preservation of earlier solid hands, restoration
after a throwing draw, nonzero viewport origins, rejection of stale/different-size
captures, and actual GL object deletion when inactive. The real film enables both
interaction tracks throughout the existing glass/opaque hand, HUD, particle,
GUI/menu, export resize and return-to-window checks. Native F4 encoding still produces
all 21 H.264 frames at 1280-by-720/20 FPS and matched 1.05-second AAC game audio.

This operates on depth-writing visible geometry, like the reference. It does not
reconstruct replay surfaces hidden behind earlier world geometry. Other shader
packs require their own compatibility checks. The final world fixture separately
checks translucent and no-shading model accessories, in addition to opaque depth.

### Rich notification and preset blueprint

The remaining reference notification workflow needs its 27 advancement, eight recipe,
five tutorial and three system templates selectable from the existing inspector.
Extend `PovToastClip` heading/message to the existing pure `PovText` factory, preserving
translation components and formatting. Normalize only the earlier native string
channels when loading them; addon project import remains out of scope. Capture
native styled system lines by rebuilding styled components rather than flattening
codepoints. Prefer the original description captured by narrow public-constructor,
factory and setContent hooks on each native system toast; this preserves translation
keys and logical RTL text before native wrapping. Ordered-only third-party inputs
retain a styled fallback. Keep timers and progress source-local and never enqueue replay toasts.

`PovToastPresets` is a client adapter containing immutable native identifiers and
localized Minecraft component data. It builds preset content, icons and tutorial
keybind components without requiring live advancement/recipe unlocks. Reuse
`UILabelListOverlayPanel` for searchable selection, centralized existing preset
labels, and the existing whole-clip edit/undo operation. Preset application replaces
content channels but preserves authored timing and placement. No raw default English,
parallel picker, mutable global catalog or local-language text baked into presets.

Extend the notification pass with wrapped rich text and a bounded measured surface,
keeping native sprites, source-time motion and authored placement scaling. Measure
once per pass and pass that immutable layout into drawing. Verify all 43 templates,
translation-key presence, remapped tutorial key components, save/trim/shift/copy,
native plain-text upgrades, actual preset UI/undo and long colored GPU text in
vanilla/Iris. The reference remains behavioral input rather than copied renderer code.

Verification includes all 43 catalog entries resolving existing native translation
keys, source-local rich save/load, the earlier native string-channel upgrade without
mutating its input, whole-preset undo/redo and searchable selection. Constructor,
wrapped-factory and content-update capture retain original logical text and styled
translation components. A remapped forward key is resolved by the saved tutorial
component. Actual vanilla/Iris action composition verifies measured FBO dimensions
and visible red/cyan text below the former 32-pixel card boundary; both images were
inspected. Each heading/body is bounded to 32 wrapped lines. Native F4 video/audio
export still passes the combined world checks. Third-party system toasts supplied
only as already ordered glyph runs use a styled fallback; that fallback does not
establish lossless logical RTL reconstruction.

### Native pointer presentation blueprint

Port the reference's custom cursor texture, pixel crop margins and scale into
authored replay HUD tracks, shared by inventory/cursor HUD and visual GUI/menu
painters. Empty texture retains the native raster arrow. `PovCursorMetrics` computes
bounded crop UVs and size as pure math; `PovPointerRenderer` reuses film-time texture
sampling and the existing quad painter. No additional image loader or animation clock.

Pass style/time explicitly from the visual-action orchestrator; legacy standalone
GUI/menu drawing APIs retain default styling. The HUD cursor surface grows to the
sampled pointer bounds and preserves its authored placement/size multiplier. Correct
the new cursor-surface default to a top-left hotspot; serialized authored layouts
retain their own anchor values. Flush native GUI batches before a custom textured
pointer, preserving layering. Existing carried-item drawing remains native.

Expose typed texture/crop/scale sheets in the shared POV HUD timeline and translate
their complete labels in every locale. Verify crop bounds, save/copy/shift, authored
track preservation, native picker labels, actual GPU crop colors/extent, and inherited
pointer styling in real film GUI/menu composition with vanilla and Iris. No importer,
global cursor settings/state or parallel editor is introduced.

The crop channel uses a typed vector factory whose inspector reuses native
left/top/right/bottom labels and `UICropOverlayPanel`. Edit a copied crop and commit
on overlay close through the existing keyframe undo path; infer the preview texture
from the owning HUD sheet. Keep ordinary vector tracks unchanged.

The implemented pointer is inherited by actual recorded GUI/menu film surfaces in
vanilla and Iris. A native 4-by-4 quadrant texture verifies exact cropped green pixels
and transparent bounds, not just surface allocation. The world fixture also passes
native F4 H.264/AAC export with all 21 frames and matched 1.05-second streams.
The typed crop inspector resolves its owning texture and keeps edits isolated until
close; the native editor's pre/post notifications fire once for that commit.
The native undo handler also restores the original crop and reapplies it on redo.
Default crop vectors explicitly initialize all four margins to zero: JOML's no-argument
Vector4f constructor otherwise sets the bottom margin to one. Persistence checks
cover typed channels, independent copies, shifts and preservation across empty takes.
The labels exist in all 22 locales; actual English, Spanish and Chinese client
language switching renders the three timeline labels and crop controls.

### Game-audio export verification blueprint

Add an opt-in game-audio variant of the native F4 fixture, reusing GameAudioCapture
and GameAudioExport unchanged. Enable loopback capture before starting export,
inject one local native note after capture is active, and allow twelve further
encoded frames for a measurable signal. Stop through the configured key and wait
for asynchronous mux completion. Assert the native sound system leaves capture
mode. Keep temporary volume/export settings until final fixture cleanup, after
queued completion notifications have run, then restore them.

ffprobe must find 48 kHz stereo AAC alongside the exact H.264 frame count; decoded
PCM must have a nonzero signal and duration within one video frame of film time.
Write only fixture-owned build artifacts. This validates game-loopback timing and
normal audio-device restoration, not arbitrary editor audio-clip mixing or external
devices. No extra sound engine, network sound packet or persistent setting is added.

`python tools/check_pov_world.py --game-audio` passes through actual native F4
start/stop with Iris and all native POV regression stages active. ffprobe verifies
21 complete video frames at 20 FPS and 48 kHz stereo AAC, both 1.050000 seconds;
decoded audio RMS is 0.007738 (non-silent). Native loopback mode is off afterward,
and final cleanup restores master volume and export preferences after completion
notifications. Log: `build/pov-f4-audio-world.log`. Film-editor audio-clip mixing and
additional device configurations remain separate checks.

### Native F4 workflow verification

Extend the opt-in encoder fixture to dispatch the configured video key through
Minecraft's keyboard handler, then let CML's normal client-tick key consumer start
and stop recording. Do not invoke VideoRecorder.startRecording directly. Preserve
the fixture-owned window rollback; only the key handler enables custom rendering
for encoded runs. Capture the full POV scene before hiding its hands/HUD, wait for
at least eight encoded frames, then request native stop and wait for completion
before restoring settings/window state. Drain queued video presses during failure
cleanup so they cannot restart export after restoring user preferences. Keep the
ffprobe exact-frame-count and decoded-image checks. This checks the world F4 path;
the film editor's export button and audio synchronization remain separate workflows.

The world F4 path passes with all POV input hooks active: actual configured key
press/release dispatch starts and stops CML export, the encoded stream contains all
nine frames at 1280x720/20 FPS, and the decoded first image visibly contains recorded
opaque/translucent held items, HUD, crosshair, chat and notifications. The subsequent
scene-only sample and normal-window restoration also pass. This exercises native
key consumption, framebuffer switching and encoder shutdown, rather than starting
the encoder from the fixture. Log: `build/pov-f4-world.log`.

### Native playback input blueprint

The reference blocks gameplay key presses/text and local attack/use during world
POV playback, while retaining the actual play/video/perspective bindings. Native
visual screens do not install a real menu, so normal client input otherwise remains
active behind them. Integrate this through existing keyboard and movement adapters
and narrow MinecraftClient action hooks, with no retained active-lock flag.

`PovPlaybackInput` resolves the current native POV frame and owning outside film on
demand. Recording and native editor sessions remain interactive. Real UI screens
are exempt for native dashboard handoff. BBS's registered playback/pause/video and
dashboard keys plus Minecraft's perspective binding remain available under current
remappings; avoid hardcoded F4/F5 tests. Key releases always propagate. Suppress
typing and gameplay presses, zero pre-held movement, block attack/use/block-breaking,
and clear live attack/use input/state through the same native item-use accessors.
The recorded hand sample still lives exclusively inside its draw scope.

Verify actual keyboard press/release dispatch, remapped video/perspective keys,
pre-held movement and action cooldowns, tick-time release of live use, stop/unlock,
and recorder/editor exemptions. Reuse the existing world fixture and verify that
paused native recording and export still work. No new serialized fields, bindings,
localization strings, networking commands or mutable global input owner.

The actual-world check passes real keyboard press/release dispatch, remapped video
and perspective controls, pre-held movement suppression, tick-time live-use/key
release, blocked native attack/use cooldowns and swing, outside-recording/native-UI
exemptions and unlock after stopping the film. The full vanilla/Iris/paused-take
regression and eight-frame encoded stream also pass with these hooks active.
Log: `build/pov-input-world-final.log`. Mouse look remains under the native camera
controller; this adds no independent cursor or camera input loop.

### World-controller cleanup correction

`WorldFilmController.shutdown()` only closed its camera context, bypassing the
base shutdown that releases controller-owned POV particles and emits the native
FilmEvents.SHUTDOWN event. Chain base cleanup in finally, preserving camera-context
cleanup even when its shutdown throws. The actual paused-recording fixture checks
that both its normal world controller and recorder emit exactly one shutdown event;
this covers the override chain without installing another global lifecycle owner.

Combined native-world verification passes with the cleanup chain, including all
vanilla/Iris presentation stages, standalone accessories, the real paused take,
exactly two owned shutdown notifications, and ffprobe/FFmpeg verification of all
eight encoded frames. Log: `build/pov-port-combined-world.log`.

### Paused presentation recording blueprint

The addon's client hook continues recording while native books and pause menus
pause singleplayer. Native `BBSModClient` currently skips all `Films.update()` work
when paused, so manually exercising capture adapters does not verify a real take's
duration. Add an explicit paused-recording path at the existing client-tick owner.

Extract Recorder's existing player snapshot/capture routine without changing its
normal update order. `Recorder.updatePausedPov()` advances only its take clock and
captures frozen player/POV inputs for supported native presentation screens, while
POV recording is enabled. Countdown is handled once per client tick. It must not
update other film controllers, world entities, action/audio queues or the server.
`Films.updatePausedRecording()` delegates only to its current recorder; the main
client loop chooses exactly one of normal versus paused update paths. Existing
take merging/undo stays unchanged. No new save fields or UI text.

Exercise a real integrated pause across multiple client ticks with an isolated
outside recorder: pause menu and book durations must grow, other film clocks must
remain fixed, disabling POV must stop paused take advancement, and closing the
screen must resume normal recording. Restore the screen/recorder/controllers on
failure. Native GUI rendering and fabricated capture calls alone are insufficient.

Actual integrated-world verification now passes: a paused menu grows for twelve
client ticks after its countdown, a book grows for eight, the other film's clock
stays fixed, disabling POV freezes the paused take, and normal updates resume once
the screen closes. The merged native menu/book intervals retain their full duration.
This also exercises countdown completion without early capture and normal recording
after resume. Log: `build/pov-paused-capture-world.log`; result marker PASS. The test
uses the actual client-tick owner and never calls `PovCapture.capture` directly.

### Camera-attached bodypart blueprint

The reference gives root bodyparts with an empty bone a camera attachment at
`(0, -0.75, -1.2)`, facing the camera. Native arm rendering currently visits only
bodyparts belonging to the rendered arm bone, so an unbound accessory disappears
when no arm/item is drawn. Retain ordinary bone attachments and add one explicit
post-hands camera-attachment pass.

`PovBodyPartPlayback` samples the same root form and authored property scope as the
arms, filters only empty-bone parts, and calls the existing native bodypart renderer
with an ITEM_FP context after both hand draws. Expose `FormRenderer.renderBodyPart`
as the shared adapter contract instead of duplicating its transform/entity logic;
restore its temporary entity/stack in finally. Use a separate local matrix/context
and a GL state guard. With Iris, run once in the solid hand phase; existing form
material/transparency rendering remains responsible for child forms. No new save
fields, global caches, editor layout or translations are required.

Verify visible standalone block/model attachments with both arm visibility tracks
disabled and empty item tracks, in vanilla and Iris; confirm hidden/removed parts
stop drawing and the parent form's runtime pose/property values remain unchanged.
This step does not implement hand gizmos, picking or world-depth interaction flags.

Actual-world verification passes for standalone native block and BOBJ-model
attachments in vanilla and Iris with both arm-visibility tracks off and empty held
items. The fixture waits for a real world render and checks redstone pixels in the
scene, plus unchanged parent persistent/runtime pose state. The screenshots were
visually checked (`camera-parts-vanilla.png`, `camera-parts-iris.png`). Restoring the
temporary hand root/tracks leaves subsequent native-hand/GUI/effect tests passing.
The export-depth restoration assertion now runs after normal world frames resume;
checking at a fixed tick immediately after costly capture could precede the next
render. Log: `build/pov-camera-parts-world-final.log`. The final fixture extends
this to visible translucent and no-shading BOBJ children, with serialized/runtime
parent restoration, in vanilla and Iris. Native editor picking passes separately.
Current combined log is `build/pov-final-world.log`.

### Export depth-target correction blueprint

The native Iris 1.8.8 `RenderTargets.resizeIfNeeded` compares depth-buffer versions
but does not compare texture identity. BBS replaces the client's main framebuffer
for world previews/export; separate framebuffers can have the same version. Iris
then retains the previous depth attachment, even after color-target dimensions
change. This can sample old hand/world depth at the new resolution.

Add a narrow Iris-only `RenderTargetsDepthMixin`: when the incoming depth texture
differs, invalidate the cached version so Iris's existing reattachment/copy-strategy
path runs normally. No duplicate framebuffer pipeline or Gradle change. Extend the
actual-world export probe to require that Iris's depth identity equals the active
BBS export target. Verify before/after captures at 1280x720, normal-resolution
restoration, vanilla/Iris regressions and encoded video separately. Texture-ID reuse
still relies on Iris's normal version changes; this correction supplements them.

The new actual-world assertion fails on the unmodified code with "Iris retained
another framebuffer's depth texture during export" (`pov-export-depth-before.log`).
With identity invalidation, the world fixture passes (`pov-export-depth-after.log`)
and the 1280x720 scene-only image no longer contains the rectangular old-depth
artifacts. Encoded output remains a separate check; this fixes framebuffer identity,
not arbitrary shader-pack temporal history.

Encoded-video verification reuses the actual `VideoRecorder` and the same world
export texture after the resize probe. A fixture companion owns temporary video
settings and an isolated build-directory output, records several render frames,
flushes the final PBO through normal stop, and restores settings even on failure.
Inspect the produced stream with ffprobe/decoded frames. This exercises native
capture/encoding; F4 editor initiation and loopback audio remain distinct checks.

`python tools/check_pov_world.py --encode` now passes in an actual world with Iris:
normal and export depth identities match their respective framebuffers, all native
POV regression stages pass, and the encoder writes eight H.264 frames at 1280x720,
20 FPS. ffprobe verifies the exact frame count, including the final pending PBO;
FFmpeg decodes the first frame to `build/PovWorldClientCheck/encoded-frame.png` for
visual inspection. The image contains the recorded chat/notifications and corrected
scene depth. The test restores export settings and writes only to an isolated build
folder. Encoding is opt-in so ordinary world checks do not require FFmpeg/ffprobe.
Log: `build/pov-export-encoded-verified.log`. No audio or F4-start parity is implied.

### Particle implementation blueprint

`PovParticleClip` remains in the existing native visual-action registry, with a pure
string particle-settings snapshot, native transform/velocity/spread/count/frequency/
tint/size tracks, seed and actor/world/view spaces. Reuse the native particle-settings
picker through a typed snapshot keyframe factory. Captured emissions are bounded
one-shot intervals; authored clips can emit continuously. No addon-save importer.

`PovParticleCapture` is take-owned. A narrow particle-manager spawn hook finds the
existing outside recorder or active editor recording session, without retaining a
global current recorder. Capture nearby real emissions with native effect codecs,
birth offset/velocity and lifetime. Generated/preview particles bypass this hook.
Use the existing recorded-family merge and a per-replay capture switch.

`PovParticleRuntime` adapts sampled data to an isolated `VanillaParticleEmitter`;
extend that emitter with seed, burst and scale configuration instead of building a
second simulation engine. Scope reconstruction/ticking so native child particles
and sounds cannot escape into the real world. Seed native base-particle random
initialization within that scope; do not replace global randomness. Keep bounded
history/particle budgets and invalidate on world/settings changes or reverse seeks.

Controller-owned particle runtimes draw at the native particle pass through a scoped
particle-manager collection, restored in finally. Reuse its sheet/custom/Iris paths.
World particles retain scene depth; view particles use a local camera/model-view and
foreground depth policy. Restore matrices, lighting, collection and scope depth on
failure. Controllers release runtimes on shutdown; no static render/emitter cache.

Verify settings persistence, one-shot versus continuous behavior, capture filtering,
world/view transforms, frozen/reverse seeks, deterministic seeded common particles,
collection restoration and blocked child emissions/sounds. Exercise native blocks,
items/dust/crit/flame with vanilla and Iris, including actual film composition and
the existing native particle-form preview to guard the shared emitter changes.

Particle verification includes actual spawn-hook capture, nearby grouping and
selective recording; seeded frozen/reverse simulation for native block/item/dust/
crit/flame/cloud/poof/portal; native world-queue restoration; ordinary particle-form
emission; and actual world/view film composition in vanilla and Iris. The view pass
uses the existing native particle preview renderer under a scoped foreground surface.
Calling the native world particle manager on that surface produced an empty image;
the fixture now requires visible surface pixels, rather than only an allocated FBO.
Configured long lifetimes extend bounded reconstruction history. Particle settings
use native codecs and the existing typed picker. Space labels reuse localized actor,
world and view keys instead of exposing serialization IDs.

Runtime policies: source emissions are aggregated by native settings per
tick (bounded to 128 nearby spawns); reconstructed child emissions/sounds are blocked,
not routed into another simulation; default native lifetimes use 100 ticks of seek
history unless explicitly overridden. Moving-emitter birth transforms and encoded
export are verified in the later completion checks above. Arbitrary custom particle
implementations require their own compatibility checks.

### Screen-effect implementation blueprint

Extend the native visual-action collection with `PovScreenEffectClip`: one typed
effect per interval, source-local intensity/phase/scale/tint/item/offset tracks,
and optional texture/block overrides. `PovScreenEffects` resolves an immutable
sample at draw time, respecting the active POV camera, action toggle, envelope,
perspective and replay offset. No active-effect global or live status mutation.

`PovScreenEffectCapture` belongs to a take and records vanilla fire/frost/portal/
pumpkin/spyglass/suffocation/underwater/vignette, floating-item presentation and
nausea/night-vision/blindness/darkness. Close inactive intervals and use the existing
bounded visual merge. Add a per-replay capture toggle. Existing standard clip,
keyframe, item/color, resource and layout editors supply authored overrides.

Draw screen overlays before the native HUD through `HudSurfaceRenderer` and its
state guard. Sample existing BBS animated texture frames with film time rather
than the texture manager's wall clock; retain resource-pack assets. Reuse native
floating-item model rendering with pure deterministic motion, without changing the
live renderer's pending item. Read-only accessors capture its native time/origin.
Fog, lightmap and nausea projection changes belong to narrow vanilla/Iris adapters,
not painted approximations or effects temporarily installed on the real player.
Vanilla overlay paths driven by the live player must be suppressed only while the
native POV frame owns presentation. Night vision, blindness and darkness require
separate vanilla and Iris checks. Validate intervals/shift/copy/split/disabled capture,
frozen and reverse seeks, resource overrides, scope restoration and real film draws.
The addon is a behavioral reference only; no monolithic renderer is imported.

Rendering findings extend the shared surface contract: faint vertex alpha can be
discarded by vanilla's cutout shader, so effect opacity is applied through its color
modulator after the cutout. Surface RGB is premultiplied by alpha; `ImageOverlay`
marks those targets and the existing image shader converts them back before normal
composition. Ordinary image/video sources keep their existing default. A GPU check
composes 50% red over opaque blue and verifies both resulting channels, in vanilla
and Iris. `HudRenderScope` also restores diffuse-light directions after item/portrait
painting. GUI-only players replace their status-effect snapshots explicitly because
vanilla `clearStatusEffects()` is a no-op on clients; test forward/backward removal.

Screen-effect verification now includes actual live capture/expiration/selective
recording; typed persistence, split/shift and independent copies; all nine painted
overlay families; frozen fire/portal frames despite advancing the texture manager;
real film composition of fire, nausea, blindness, night vision and darkness; actual
world-lightmap brightness changes; native fog endpoints/darkness pulses; and Iris
night-vision/blindness/darkness uniforms. Native UI inspectors and language switching
pass, with the new capture/clip labels present in all 22 locales. The known Iris
export-resize/compositor diagnostic remains visible in the combined world fixture;
uniform/surface results do not sign off encoded F4 output or that separate issue.

1. Select a replay and enable **Record POV** in its POV properties section.
2. Record using the normal in-editor or outside recording workflow. POV samples
   merge when the take stops; manually authored pose/presentation tracks are retained.
3. Use the POV timeline category to edit swing/equip, selected items, pose/texture/color,
   HUD values, layout and visibility. Item tracks open the native item picker.
4. Add a **POV** camera clip and choose its actor. The existing first-person preview
   button can preview a selected replay; the legacy replay `fp` flag is not required.
5. Use **Damage camera shake** in the replay properties or POV clip to mute recorded
   hurt/death tilt. The POV timeline exposes remaining/max hurt ticks, hit direction
   and death ticks. Recording those inputs uses the same **Record POV** opt-in.
6. Select the POV Actions category and open the existing Actions dock to add or edit
   native chat/notification clips. The category switches the dock's clip collection
   and add-menu factory; returning to other replay categories restores gameplay
   actions. Each visual clip's **Edit keyframes** button opens content/layout tracks.
7. In POV Actions or HUD, right-click the timeline to add a status effect or boss
   bar. Select one of its channels and use the same menu to remove the row.
8. In the hand form editor, the item buttons open the main/off held-item viewport.
   Edit the stack and its transform with native numeric controls or mesh gizmos,
   then finish to author the selected replays at the opening cursor time.
9. Use the normal replay-record button for takes and the video-record button for
   movie export. POV data participates in native film undo/redo and audio mixing.

Current local artifact: `build/libs/bbs-cml-3.0-beta-8-1.21.1.jar`.
Final `./gradlew build`, native UI/data/world checks, import ordering and language
parity pass. The artifact includes the native held-item/overlay editors and the
addon license attribution. Fixture classes and addon implementation packages are
absent from the built JAR. Worktree is `../BBS-CML-3.0-pov-port`, on
`feature/bbs-pov-again`, so the original workspace can keep its separate branch.

## Creator reference: internal POV navigation

Reference: the supplied `BBS-POV-Addon-cml-1.20.4 (2).zip`, version 1.0.2 in
its Gradle properties. The README still describes older FS/1.20.1 behavior;
use the actual CML editor classes and the supplied screenshot for UX decisions.
The reference is behavioral; its editor, reflection adapters and private panels
are not implementation sources to copy into CML.

The user chose one POV panel with internal tabs rather than independently
detachable hand and hotbar views. Reuse the existing replay timeline, actor,
cursor, inspector and undo ownership. `UIReplayCategoryBar` separates Channels
and POV navigation, remembers the previous category in each scope, and uses the
shared `UITabStrip`. Category cycling stays within the current scope; the five
direct shortcuts select the corresponding tab in the active scope. The dock label follows
the current scope. `FilmLayoutController` supplies a POV workspace command using
the shared default film layout and layout undo; it changes no video resolution.
The replay's first-person preview button opens the Hands tab and its timeline.

`PovTimelineSheets` orders appearance, pose/bones, held-item pose, occlusion,
visibility and motion. `ReplayChannelSheetBuilder` passes POV pose/HUD disclosure
relationships to the existing dope sheet. Hand bones appear below Pose; HUD layout
components appear below Layout. These are presentation changes on the existing
channels, with no save conversion. Existing localized keys cover all labels and
the corrected main/off item tooltips.

Affected components are client adapters only. Main risks are shared action-dock
collection switching, stale inspectors, disclosure-state restoration, shortcuts
and old channel filters. Exercise scope round trips, identity in All, native
inspectors and undo in the client fixture with language switching. No render pass
or shader path changes belong to this navigation increment.

Direct animated hand/item mesh selection and gizmos in the film Preview remain
a separate adaptation: the current specialized native hand/item editors retain
their mesh picking and gizmos. Do not describe this navigation increment as adding
in-film POV gizmos or as establishing parity for the ZIP's mob/sound adapters.

Navigation verification: `python tools/check_pov_ui.py` passes under `runClient`,
including scope round trips, disclosure relationships, existing native action-dock
switching, hand/item edits and undo, plus Spanish/English/Chinese rendering.
Language parity passes without adding or changing translation entries.

### POV shortcut and track presentation follow-up

The user clarified that the Replay/POV switch must stay. Move the strong divider
from the All category to that switch, keeping both scopes' existing internal tabs.
`UIReplaysEditor` resolves the existing five configurable category keybindings
against `UIReplayCategoryBar.categories(current)`; Tab continues cycling within
that scope. No new keybinding or save-format migration is needed.

Extend `KeyframeTrackCatalog` with POV-context classification, including nested HUD
content, inventory, layout surfaces, hand motion, poses and overlay rows. Keep
ordinary replay/custom/addon presentation unchanged. `PovTimelineSheets` seeds
colors through this same catalog so bone/action rows, which the shared layout
intentionally does not recolor, also have their semantic colors. Reuse the existing
localized family labels. All changes are client presentation adapters; render
passes and shader behavior are outside this change.

Verify the native category keybindings in both scopes, including remapping,
scope restoration and the action-dock factory. Exercise all authored POV sheet
families through the real grouped timeline, inspect colors and the switch divider
in the client, and retain localization/undo coverage from the existing fixture.

Verification passes in `runClient`: native 1–5 dispatch in both scopes, Tab wrap,
remapped category keys, contextual shortcut-help labels, action-factory restoration,
all native POV families/colors and isolation of ordinary custom tracks. Grouped
hand timeline screenshots in Spanish and Chinese were visually inspected; the
fixture also renders English. Import checks and locale parity pass without new
translation keys. The Replay/POV toggle and its stronger divider remain in place.
