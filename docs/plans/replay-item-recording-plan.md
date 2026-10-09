# Replay inventory and world-item recording

## Status and scope

Implemented on master (Minecraft 1.21.1), with integrated-client verification.
Extend the existing replay action system rather than creating another recorder.
No Gradle changes, legacy code imports or changes to other port branches.

## Findings

ActionRecorder brackets accepted operations and records concrete outcomes.
ActionInventoryCapture computes consumption but intentionally ignores tool
component/durability changes. Film.inventory provides a film-wide starting
inventory for first-person playback. ActorInventory instead owns initial equipment
and collected items. EntityActionTarget resolves UUID then bounded nearby matches;
spawned playback entities receive new UUIDs. Projectile/drop clips capture initial
states and then rely on vanilla physics. These contracts cannot provide a complete
per-replay inventory history or deterministic world-item lifecycle.

## Proposed implementation

1. Capture an authoritative server-side starting inventory for each new recording,
   including slots, selected slot, armor/offhand, counts and stack components.
   Store changes only when slots differ, through existing Value serialization.
   Preserve the old film-wide inventory fallback for older recordings.
2. Correlate action outcomes and inventory changes at the recorded tick. Record
   durability, component changes, consumption, returned containers and slot moves.
   Apply each change once; avoid separately replaying both an event's inventory
   effect and its recorded delta. Preserve user ownership in interactive playback.
3. Map recorded entity identities to playback entities within each session. Resolve
   drop/pickup chains through this mapping before existing target fallback.
4. Track relevant world items with bounded capture scope: starting state, spawn,
   motion, stack changes, partial/full pickup, merge, removal and despawn. Retain
   age, pickup delay, owner/thrower and components. Do not scan or serialize the
   entire world every tick. Sample only changed state and limit capture radius.
5. Keep faithful scene playback distinct from interactive world execution.
   Faithful playback reconstructs recorded presentation and supports seeking;
   interactive actors use real inventory capacity and vanilla world physics.
   Both modes are supported; faithful inventory and faithful world items are independent opt-in replay settings. Scene reconstruction must not
   execute destructive world actions during scrubbing or duplicate live items.
6. Associate item-use phases and their outcomes with existing player pose tracks:
   hand, use timing, release/finish, swing and equipment. Define interruption and
   cancellation explicitly so seeking/pausing cannot leave use animations stuck.
7. Expose the new recorded data through existing action/track editors with concise
   localized labels, undo/copy/save and all supported languages.

## Architecture and affected collaborators

Reuse ActionManager/ActionRecorder for orchestration, ActionInventoryCapture for
native stack observation, ActorInventory/ItemTransfer for ownership, and
ActionPlayer/ActionExecutionScope for session isolation and dispatch. Extend
EntityActionTarget and spawn/pickup clips with session identity resolution.
Replay and replay runtime own persistent per-recording data and session state;
Minecraft adapters own inventory/entity observation and world mutation.
RecordedFrameIndex and RecordedClipLayers are engine-independent timeline helpers.
InventoryRecorder, WorldItemRecorder and FaithfulWorldItems are Minecraft adapters.
RecordedActionSession owns the inventory timeline and identity mapping for one
replay within one playback session. UI panels remain orchestrators.

## Risks and verification

Key risks: double consumption/spawns, slot replacement losing acquired items,
UUID collisions, unbounded capture growth, disagreement between client pose and
server events, loops/seeks repeating effects, and incompatible old recordings.

Verify initial inventory and sparse deltas, named/enchanted/damaged stacks,
partial pickup, full inventory, merging item entities, drop then pickup identity,
returned containers, interrupted use, simultaneous replays, death, loop/seek,
rollback, save/load and undo. Run the client in a copied test world and inspect
presentation with shaders enabled and disabled. Dedicated-server behavior needs
separate validation; integrated-server checks do not prove network latency parity.

## Decisions before implementation

- Faithful recorded scene, interactive current world, or both (recommended).
- Bound world-item capture to the recording area; do not promise arbitrary
  whole-world or third-party callback capture.
- Keep old recordings playable without synthesizing missing inventory history.

## Implemented contracts

- `bbs:inventory` action clips store an initial 41-slot baseline and sparse changes
  with before/after stacks. Slot indices 0?35 are storage/hotbar, 36?39 are armor,
  and 40 is offhand. Selected slot -1 leaves the selection unchanged.
- `bbs:world_item` clips store item identity, stack/components, full native entity
  state, position, velocity and removal. State sampling supports backwards seeks
  independently of irreversible world-action dispatch.
- The interactive default seeds initial ownership once and applies standalone
  inventory mutations only when the owned slot still matches its recorded before
  value. Count/type changes in ticks containing item actions are owned by those
  actions rather than applied twice. Missing/full/blocked pickup never fabricates
  recorded items in an actor inventory.
- Faithful inventory reconstructs recorded slots at the current replay tick.
  Faithful world items provide reversible presentation: existing matching items
  are temporarily controlled; missing items receive temporary entities. These
  items cannot be picked up, damaged or merged. Removed states are hidden.
  Stopping/disabling a replay restores originals and removes generated entities.
  Recovery NBT restores originals or discards orphaned temporary entities after
  saving/reloading a world. Rendering age follows the replay clock.
- Recorded UUIDs map to newly spawned playback entities within one replay session.
  A known removed mapping never falls back to an unrelated nearby entity.
- Legacy films retain the film-wide first-person inventory fallback. New recordings
  only replace that fallback when recording a first-person replay.
- Existing hand/use/swing pose tracks and item-use action phases continue to own
  animations; inventory recording does not introduce a second animation clock.

## Explicit limits

This is bounded recording, not an entire-world simulation. New items are admitted
inside a 16-block expansion of the player's bounding box, with at most 256 tracked
items at once. Admitted items remain tracked outside that area until removal or
chunk unload; unload is not recorded as a destruction event. Merge outcomes appear
as changed stacks/removal, without a dedicated merge-cause action.

Inventory is sampled at recording ticks: intermediate rearrangements within one
server tick collapse into the resulting state. Item age/pickup delay are included
in captured states; ticking those counters alone does not create another clip.
Animation age advances from the sampled state, while faithful items intentionally
have no functional pickup delay because they never transfer ownership.

Interactive replay can diverge from recorded slot placement when its current
inventory/world differs. A tick containing both an item action and an unrelated
count/type edit conservatively defers count/type ownership to world actions.
Use faithful inventory when reproducing the exact recorded resulting slots matters.

Third-party container callbacks, full inventories belonging to arbitrary mobs,
whole-world projectile trajectories and dedicated-server latency are not covered
by this change. Existing projectile clips still launch with recorded initial data
and continue through vanilla physics. Two concurrent faithful sessions cannot both
control the same live item; the session that already owns it retains control.

## Verification evidence

- `gradlew.bat build --console=plain`: passed, including access-widener validation
  and remapped artifact generation. No Gradle configuration changed.
- Isolated integrated-server fixture: 67 checks passed, including 41-slot baseline,
  sparse stack/component updates, ownership conflicts, UUID correlation, seeks,
  recovery NBT, disabled-replay cleanup, and a 10,000-clip append/merge case.
- Existing action regression fixture: 183 checks passed, including projectiles,
  item-use phases, returned containers, partial/full pickup, first-person rollback,
  playback loops, proxy isolation and existing action editors.
- Client checks switched all 22 supported locales and resolved the new UI labels.
  JSON validity, localization key parity and substitution placeholders passed.
  UTF-8 checks reject replacement characters/question marks in new strings.
  Final native-script labels and Spanish accents were verified again in the client.
- Vanilla and BSL 10.1.3 client captures show the recorded items, with a removed
  central item hidden in both render paths. Tracked presentation/age arrive at the
  client correctly. Native item bobbing/spin uses that sampled age.
- The real film inventory editor renders with vertical property scrolling, and
  editing its selected slot passed undo/redo checks.
- Runtime fixtures, logs and captures are local artifacts under
  `build/action-inventory/`; they are not included in release sources.

Integrated-server checks do not replace dedicated-server latency testing or
third-party mod compatibility testing.
