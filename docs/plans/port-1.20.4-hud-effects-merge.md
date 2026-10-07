# Minecraft 1.20.4 merge adaptation

Approved by the user on 2026-10-07. The existing merge from master remains the
source of the new HUD clips, properties, effects and outline improvements.

## Scope and decisions

- Resolve `ActorEntityRenderer` by retaining the 1.20.4 shadow-radius reset and
  the incoming scoped depth-test restoration used by Iris.
- Adapt the HUD item serialization adapter to `RegistryOps.of` and retrieve
  player registries from the world on 1.20.4. Preserve typed NBT arrays and item
  metadata; do not translate 1.21 component storage into a lossy item ID.
- Use 1.20.4 `Identifier` constructors for HUD sprites and `ItemStack.canCombine`
  for inventory pickup animation comparisons, matching existing branch adapters.
- Keep the domain clip and timeline structures, identifiers and language data.
- Keep Gradle configuration and Minecraft/Sodium/Iris versions unchanged.

No new runtime API or subsystem is required. Changes are concentrated in the
existing rendering and item adapters. Risks are item metadata preservation,
sprite API differences and shader behavior; verify these in the isolated client.

## Validation

- Resolve all Git conflicts and run the full build.
- Exercise HUD clips, subtitles, effects and model outlines with shaders off/on.
- Round-trip item NBT, including typed arrays and enchanted stacks.
- Organize changed Java imports and verify there are no conflict markers.
- Leave merge completion and commit creation to the user's next instruction.

## Results

The full build passed on 1.20.4 with the existing Sodium 0.5.8 and Iris 1.7.2
dependencies. All Git conflicts are resolved. An isolated 1.20.4 client opened
the Films editor and rendered the hotbar, boss bar, subtitle, effects and model
outline with shaders disabled and with an actual BSL/Iris pipeline; both checks
reported no GL errors. Item round trips preserved enchantments and byte/int/long
NBT arrays, and player HUD capture and invalid/empty item handling passed.

Language files imported by the merge retain full key parity. No new translation
keys or Gradle changes were required for these version adaptations.
