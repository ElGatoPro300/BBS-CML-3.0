# 1.20.1 HUD atlas compatibility

The merged HUD painters call the newer GUI sprite API, which does not exist in
1.20.1. Keep their composition and serialized settings, replacing sprite lookup
with one client adapter backed by vanilla icons, widgets and boss bar atlases.

`HudAtlasSprites` owns immutable atlas regions and partial draws. `HotbarPainter`
and `BossBarRenderer` remain responsible for layout, state and composition.
Coordinates are checked against the local 1.20.1 vanilla HUD bytecode. Partial
progress crops source pixels without stretching the bar. Selection uses the
native 1.20.1 height of 22 pixels. No domain, Gradle or other branch changes.

Verify compilation, item NBT preservation and isolated client rendering with
shaders disabled and enabled. Inspect icon variants and boss bar divisions.
This is a version adapter, with no code copied from CML 2.2.

## Verification completed

- Full `gradlew build` succeeds on 1.20.1; import ordering and diff checks pass.
- Isolated `runClient` tests pass with shaders disabled and BSL v10.1.3 enabled
  (the actual Iris pipeline is checked). HUD, boss bar, subtitle and effects
  composition produces no OpenGL errors.
- Inspected atlas sheets in both modes: seven boss palettes, all five styles,
  full and half progress; normal, hardcore and blinking heart variants;
  armor, hunger, air, mount hearts, offhand frames, XP, jump and attack bars.
- Item round trips preserve enchantments and byte/int/long NBT arrays; empty
  and invalid item inputs and player HUD snapshot capture pass.
- Runtime fixtures and screenshots are under `build/compile-1201/`; a fresh
  verification world was created in its isolated run directory.
