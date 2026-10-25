# Actor replay behavior

An Actor is a real living entity driven by a replay. Enable the existing **Actor**
option on a replay to use this behavior; existing films require no migration.

## Movement and presentation

- The recorded trajectory takes priority over gravity and knockback. Vanilla
  movement still processes collisions while the replay advances, but does not
  integrate velocity a second time after sampling the recorded position.
- Position, rotation, player actions and equipment use the same keyframe sampling
  as normal replays. Each replay evaluates its own loop time independently.
- Pauses, seeks and loop boundaries reset server interpolation history.
- Numeric keyframes use a context owned by each interpolation call, avoiding
  shared scratch-state races between the server and render threads.
- When a film is loaded on the client, its Actor uses the normal replay's render
  sample, forms, poses, anchors, relative transforms, shadows and name tag. This
  avoids adding network interpolation to the film's existing interpolation.
- The editor clock owns Actor presentation only while the Film panel is the
  active screen. External playback uses the world film controller, even if a
  cached editor was left paused before closing the dashboard.
- Actors without a loaded film retain their entity renderer and normal network
  synchronization. This fallback still depends on network delivery.
- Real damage appears over the replay presentation. Real death switches to the
  entity's death animation and stops that Actor's movement and world actions.
  The playback remembers the film tick at which each Actor died.
- Health follows the playhead. After a seek or a restart (Alt+R), each Actor gets
  its maximum health minus the damage that the recorded attack and damage clips
  deal before that tick, worked out from the recorded poses (the target position
  of an attack, or the ray from the attacker's eyes against the other Actors) and
  honoring the Invulnerable track, plus the other damage it took before that tick
  (live hits, projectiles). Replaying one hit again and again cannot add up to a
  death, and a restart a few ticks before the killing blow still ends in that
  death. An Actor that the clips had already killed by the target tick is removed.
  The estimate uses the raw damage of the clips, without armor.
- **Sync deaths with timeline** (setting `sync_death_timeline`, on by default):
  moving the playhead to a tick before that death brings the Actor back as a new
  Actor in the state of that tick, and moving it to or past the death keeps it
  dead. Actions of the frames from the new position on run again when playing
  forward. With the setting off, a dead Actor stays removed until playback is
  restarted (Alt+R), and seeking, looping or editor synchronization cannot
  revive it.

Relative transforms and form anchors affect presentation, just as they do for
normal replays. Physical interactions use the recorded world coordinates; a
camera-relative or anchored form does not relocate the server hitbox.

## World actions and inventory

- Scrubbing the timeline does not execute Actor world actions. Playing an
  unplayed destination frame can execute its actions.
- Each global playback tick executes its Actor actions once per session, so
  pausing or stepping on an executed frame does not repeat drops or other world
  effects. Moving the playhead backwards forgets the executed frames from the new
  position on, so playing forward again runs their actions again (a shot arrow is
  shot again). A subsequent loop has new global ticks and can execute its
  actions again.
- Actors collect eligible nearby items into a 36-slot inventory. Pickup delay,
  item ownership, stack components and capacity are respected. Partial pickups
  leave their remainder in the world. Paused and dead Actors do not collect.
- Initial replay equipment ownership is captured once, independently of the
  equipment displayed by later keyframes. Resampling equipment cannot refill
  owned stacks every frame.
- A recorded drop consumes matching collected or initial equipment stacks when
  available. Recorded drops also remain playable when their original stack was
  not in that inventory; the recording does not contain a complete inventory.
- Death drops collected items and remaining initial equipment once. Ending
  playback returns collected items before removing the entity; turning the Actor
  option off removes the entity without dropping anything.
- With damage control enabled, ending playback removes captured spawned drops
  and restores original items consumed by full or partial pickups. This follows
  the existing world-scoped damage-control session and its nesting rules.
- Manually resetting damage first releases collected inventory into the active
  capture, preventing restored items from also remaining inside a live Actor.

This is replay-driven living-entity behavior, not a simulated player account.
Player pose tracks provide item-use animations. Recorded action clips also execute
item-use phases, projectile launches, pickups, targeted interactions and their
captured results. See [Recorded world actions](REPLAY_ACTIONS.md) for editing,
inventory behavior and compatibility. Player inventory menus and crafting sessions
remain outside the Actor's living-entity behavior.

## Verification

The isolated in-game checks cover shared motion sampling, vanilla ticks,
knockback, loops, pauses, seeks, event deduplication, lethal damage, item ownership,
full and partial pickups, inventory capacity, death drops and rollback. Client
checks exercise the shared render pipeline with Iris shaders enabled and disabled,
including delayed network coordinates, pause and death fallback.

The engine-independent clock check can also run without Minecraft:

```powershell
javac --release 21 -d build/actor-state-check src/main/java/mchorse/bbs_mod/film/replays/runtime/ActorPlaybackState.java tools/checks/ActorPlaybackStateCheck.java
java -cp build/actor-state-check ActorPlaybackStateCheck
```

Dedicated-server multiplayer latency has not been measured by these local
integrated-server checks.
