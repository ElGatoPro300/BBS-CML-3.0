# Recorded world actions

Replays and Actors use the same server action clips. Player pose tracks describe
animation and equipment; action clips execute the corresponding world event.
New recordings capture accepted item uses and entity interactions, successful
entity spawns, actual item pickups and drops, and damage targets.

## Event types

| Clip | Recorded data |
| --- | --- |
| `bbs:use_item` | Start, release or finish; hand, stack components, creative mode, remaining use ticks and returned stack |
| `bbs:projectile` | Projectile type, entity NBT, exact initial position and velocity, and fishing bonuses |
| `bbs:spawn_entity` | Entities created during a recorded action, including passenger NBT |
| `bbs:drop_item` | Stack components, initial movement and item entity metadata |
| `bbs:pickup_item` | Actual collected quantity and the original item's target identity |
| `bbs:interact_entity` | Target, held stack, hand and optional local hit position |
| `bbs:sound` | Sound identifier, category, position, volume, pitch and random seed |
| `bbs:attack` | Damaged target and applied damage |
| `bbs:place_block` | Placed state and final block entity NBT |

Clips remain editable in the Actions timeline. Projectile and entity panels
expose spawn coordinates, velocity, relative positioning and entity NBT. Target
panels expose UUID, entity type, recorded position and search radius, with a
button to choose the entity under the crosshair. Item-use panels expose phase,
release timing and returned stack. Every action exposes its consumed-item list
and whether its spawns or sounds have separate captured result clips.

## Execution and inventory

Captured results replace regenerated spawns and sounds for their source action.
Nested block/item interactions keep the concrete action, avoiding a second use
or placement. Playback effects are excluded from recording capture.

Each replay owns a separate action proxy. Scoped execution restores its inventory,
position, rotations, creative flag and actor context even when an action throws.
Actors consume matching owned equipment or collected items; displayed equipment
keyframes cannot refill that ownership. First-person player actions account for
items already consumed by vanilla code before applying recorded consumption.
Finished uses apply item effects and return containers; full Actor inventories
drop container overflow into the world.

Inventory drops consume their owned stack once. Generated drops, such as wool
from shearing, are marked separately and do not consume matching items already
owned by the Actor. Drop panels expose that ownership-consumption switch.

Recorded pickups transfer the requested quantity from an existing world item.
They respect capacity, ownership and pickup delay, preserve the remaining item's
identity and never create a replacement stack when the target is absent. Targets
first resolve their original UUID, then search nearby entities of the same type.
Pickups additionally require matching stack components.

An absolute playback tick executes once per replay session. Revisited frames do
not repeat their actions; later loops have new absolute ticks. Seeking skips the
new irreversible event clips, including item uses and drops. Actor scrubbing
continues to skip all world actions.

With damage control enabled, ending the session removes captured spawned entities,
restores original picked-up items and restores affected entities from their
pre-action NBT. First-person playback also restores the player's original hunger
and status effects along with the existing inventory and health restoration.

## Compatibility and limits

Existing item-use clips default to the start phase. Existing drop clips retain
their field names and can still play without entity NBT. New clips use the normal
action factory and Value serialization, so copying, saving and undo use the same
system as existing clips.

Projectile playback restores the exact **initial launch**, then uses vanilla
physics. It does not record every subsequent trajectory sample or force the same
collision in a changed world. Delayed random outcomes such as fishing loot are
still produced by gameplay. Custom entities must support their registered NBT
factory; fishing bobbers have an explicit player-proxy reconstruction path.
Player-only menus, crafting sessions and arbitrary addon-specific callbacks are
outside these recorded world events. Addons can register their own action clips
and use `ActionManager.capture` to bracket an accepted operation.

Integrated-server verification runs in a separate world copy; it does not measure
dedicated-server latency or guarantee identical behavior for every third-party mod.

The in-game checks cover projectile launch precision, bow/crossbow/trident and
fishing capture, finished uses and containers, full and partial pickups, ownership,
missing-target fallback, entity interactions, precise armor-stand hits, final block
entity data, clip serialization, seek/loop dispatch, exception cleanup, concurrent
session isolation, playback exclusion from addon capture, first-person restoration
and editing panels. Existing Actor motion, death, inventory and rollback checks
also pass with rendering checked both with and without Iris shaders.
