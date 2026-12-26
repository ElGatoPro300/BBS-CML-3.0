# Rope modifiers blueprint: Leash and Fishing line (LS0)

> **Status:** LS0 written, no code yet. Decisions signed off in conversation (2026-12-10). One open
> question in section 14. Follows [how-to-modifier.md](how-to-modifier.md). Replaces section 11 of
> [mob-capture-blueprint.md](mob-capture-blueprint.md).

## 1. What is built

Two modifiers that draw ropes from a form to a destination, over **one shared implementation**
(curve, style, anchors, destination, first person, hands, drawing, inspector sections, capture
helpers). Whatever both do is written once; a type only adds its defaults and its extras:

| | **Leash** | **Fishing line** |
|---|---|---|
| Default curve | Leash | Fishing |
| Default style | Ribbon | Thread |
| Bobbers at the ends | no | yes |
| Fishing particles | no | yes |

The modifier lives on the form of whoever **holds** the rope (the leash holder, the one who
fishes). 3.0 only; 2.2 has no such feature.

## 2. What the game does (read from the 1.21.1 jar)

### 2.1 Leash

- Drawn by `EntityRenderer.renderLeash`: a ribbon of **24 segments**, width **0.025**, two browns
  alternating, light blended between the two ends.
- Curve, with `f` from 0 to 1 and `d` the vector from one end to the other: `x = d.x * f`,
  `z = d.z * f`, `y = d.y > 0 ? d.y * f * f : d.y - d.y * (1 - f) * (1 - f)`. **With both ends at the
  same height it is a straight line.**
- Both ends are entity position plus an offset turned with the body, never a bone:
  - holder: `Entity.getLeashPos` (default 70% of the eye height; merchants and the wandering
    trader: height - 1, 0.2 forward; the leash knot has its own);
  - leashed: `Entity.getLeashOffset` (default eye height and `0.4 * width` forward; golems, wolf,
    pig, llama, bee, boat, camel and others override it).
- Player as holder, from the feet, turned with the body yaw:

| Posture | Side (main arm) | Height | Forward |
|---|---|---|---|
| Standing | 0.22 | hitbox height - 1 | 0.07 |
| Sneaking | 0.22 | hitbox height - 1 | -0.2 |
| Swimming or gliding | 0.22 | turned with yaw and pitch (gliding and riptide also with the roll) | |

- The local player in first person uses a point computed from the camera.
- Players cannot be leashed in vanilla.

### 2.2 Fishing line

- `FishingBobberEntityRenderer`: a **1 px black line strip** of **16 segments**; the bobber is a
  camera-facing textured quad scaled by 0.5.
- Curve: `x = d.x * f`, `z = d.z * f`, `y = d.y * (f * f + f) * 0.5 + 0.25`, starting at the bobber.
- Holder end in third person (the rod tip): `0.35` to the side, `0.8` forward, `0.45` below the
  eyes, `-0.1875` more while sneaking; the swing of the arm only moves it in first person.
- Particles come from the server logic of the bobber (`bubble` and `fishing` while a fish
  approaches, `splash` and `bubble` on the bite). The `bubble` particle dies outside water.

## 3. Shared model

### 3.1 Curve and style

Two independent options, each modifier only changes the defaults:

- **Curve:** Leash, Fishing, Straight. **Extra sag** (0 by default) adds a parabola on top of any of
  them, so a level rope can hang.
- **Style:** Ribbon (thickness, two alternating colors) or Thread (1 px line, one color). Segment
  count is a **Segments** parameter that adds smoothness, 24 by default with the Leash curve and 16
  with Fishing. A straight rope without extra sag needs none, except a ribbon that keeps them for
  its two alternating colors. Optional texture, repeated every block of length.

No physics: the shape depends only on the two ends and the parameters.

### 3.2 Origins

A bone tree of the base form, **limb scope**, multiple selection: one rope per selected bone, none
selected means one rope from the base. **One start transform** is shared by all ropes.

**Anchor** of the origin:

| Anchor | Point | Default for |
|---|---|---|
| **Vanilla** | Base transform plus the game offset (`getLeashPos`, or the rod tip) | mob forms |
| **Hand** | The item bone the model declares (`items_main`), follows the animation | model forms that declare it |
| **Bones** | The selected bones | when bones are selected |

A model without a declared hand falls back to Vanilla.

### 3.3 Destination

One destination for all the ropes of the modifier:

- **Entity:** a replay chosen like the Array "object" field (replay uid, `UIReplayPicker`), with an
  optional bone and transform. Anchor Vanilla (`getLeashOffset` for a mob form) or bone. A player
  has no vanilla leashed point: the default is the **base of the neck**.
- **Point** (called "Block" in the earlier design): x, y, z, with an animatable **Relative** toggle.
  Off: a fixed world position. On: an offset from the base transform of the holder.

Switching between Point and Entity (a bobber that hooks something) is a **brief blend**, like the
snap of the vanilla bobber; its length in ticks is a parameter (3 by default).

The destination may be the holder replay itself; groups are not listed.

A destination that is hidden or deleted hides the rope. The rope never breaks by distance; the
author turns the modifier off.

### 3.4 Vanilla offsets and postures

The mob form already draws a real entity. The offsets are **asked to that entity while its posture
is applied** (inside `MobAnimationRenderScope`, so sneaking, swimming and baby count), not copied
into a table, so modded mobs work. The game derives them from the hitbox of the current posture.
Known limits: the camel also uses the timers of its sitting animation; a sitting wolf or cat does
not change its hitbox, as in vanilla. Model forms have no entity: the player formula over the base
transform, scaled with the model.

## 4. Fishing line extras

- **Bobbers:** one toggle for the **origin** end and one for the **destination** end, each applied
  to all the ropes (a shared destination draws one bobber). Size and offset, and a **texture
  track** of the modifier (one for both ends). With no texture set it is the game's
  `textures/entity/fishing_hook.png`, bound through the game's texture manager so the active
  resource packs apply and a reload updates it. With an Entity destination the bobber sits on its anchor.
- **Particles:** a track with three states, **none**, **approaching**, **bite**. The particle of each
  state is a `ParticleSettings` (id plus arguments, the same value the vanilla particle form uses),
  so block, item and dust particles with their own ids work. Emitted at the destination bobber,
  only while the film plays (same rule as the sound clips: a parked playhead does not repeat), once
  per tick. Not reproducible exactly when scrubbing.

### 4.1 Fishing effects, second design (signed off 2026-12-10, phases RP5b2 and RP5b3)

Everything below is animatable (particle ids and arguments, block list and sound id as held text
tracks), and its defaults imitate the game.

- **States:** none, **waiting** (new), approaching, bite.
- **Waiting:** loose splashes around the bobber, between a near and a far radius (2.5 to 6 blocks),
  with a chance per tick (0.15, rising as the state ends).
- **Approaching:** the wake winds as in the game (a random walk of about 9 degrees per tick, the
  wiggle). **Random direction** is on by default; off, the **direction** parameter is used.
  **Distance** 0 is automatic: 0.1 block per tick left, at most 8.
- **Bite:** the burst, a **sound** (id, the game's splash by default, empty for none) and a **dip**
  of the bobber that is a manual extra, 0 by default: a captured take already moves the bobber.
- **Particles:** per state a main and a **secondary** one (`bubble` where the game has it, empty for
  none), and an optional **pop** particle where a secondary one dies (empty by default).
- **Where they live:** a list of block or fluid ids with a mode, **Only live in** (default,
  `minecraft:water`, waterlogged blocks included) or **Die in**. An empty list lets them live
  anywhere. It rules the bubbles and also where the wake and the splashes appear. A bubble of the
  line follows this list instead of the water rule of its own class.
- **Seed:** the particles of the line are emitted by its own seeded and isolated emitter, so a take
  looks the same every time, when scrubbing and in export; a parked playhead shows them frozen.

## 5. Authoring contract

- **Ids:** `bbs:leash`, `bbs:fishing_line`. **UI category:** Generate.
- **Capability:** a new `IRopeModifier` that collects into a per-form rope table (like the outline
  table); no `instanceof` in walks or renderers.
- **Scopes:** FORM (base) and LIMB (origin bones). No REPLAY or CLIP.
  `supportsClipModifiers()` is false.
- **Compatible forms:** all.
- **Generators:** each copy of an Array or a Trail draws its own rope (to be confirmed in LS2: the
  destination must be resolved per copy, and the time of a Trail copy).
- **Keyframed:** enabled (package row, hold), curve, style, anchor modes, destination mode, point
  x/y/z and Relative, sag, thickness, colors; in Fishing line also bobber toggles and particle
  state. The destination replay and its bone are keyed (`destination_replay`, `destination_member`, with the pickers the Array has for its offset object); the origin bones are keyed as the limbs of any modifier.
- **Variables:** the numeric parameters (sag, thickness, point, offsets) and colors; no instance
  variables. Every animatable id needs its variable or a declared exemption
  (`ModifierTypeContractCheck`).
- **Envelope:** honoured for the opacity of the rope.
- **Compatibility:** a film without these modifiers does not change.
- **Panel rules:** a tip on every option, foldable sections, one action one undo step, strings in
  the 22 languages.

### Panel sections

| Section | Controls |
|---|---|
| Destination | Mode (Entity / Point), replay, bone, offset, x/y/z, Relative, "Use the block I look at" |
| Origins | Bone tree, anchor, start transform |
| Rope | Curve, style, extra sag, thickness, segments |
| Look | Colors, texture, knot at the end (Leash) |
| Bobbers (Fishing line) | Origin and destination toggles, texture, size, offset |
| Particles (Fishing line) | State, particle and arguments per state |

## 6. Drawing

- Pure geometry (curve points) in `src/main`, no game imports, with a plain-Java check.
- Client renderer: the rope is built after the form is drawn, from the rope table of the frame.
  The two ends are resolved in the space of the film (the destination is another entity), then
  brought into the space of the form. Parameters come from a context object, no static state.
- Must be checked with and without a shader pack, in the shadow pass, in the form editor preview
  (no film: an Entity destination draws nothing and a Point is taken as relative) and in video
  export.

## 7. Render layers

The ropes and bobbers are **elements produced by the modifier**: they belong to its included render
layers (D-RL6 of [render-layers-blueprint.md](render-layers-blueprint.md)), so glint and color
modifiers of the same layer can reach them. Both types get the section. Teaching glint and color to
paint these elements is its own phase (RP6).

- **Default layer 1** for both types, not 0, so a color modifier made for the holder does not tint
  the ropes by default. This needs a default per type in `ValueRenderLayers`, which today only
  knows the base layer.
- **Bobber layers** (Fishing line): a choice *Same as the rope* (default) or *Own*, with its own
  list of any number of layers.
- **Glint on ropes:** the ropes have no texture, so their UVs are built along the rope (length and
  width). The Thread style is drawn as a thin camera-facing strip kept about 1 px wide on screen,
  not as a game line, so glint and color have a surface to paint. The blend the author chose is kept;
  a thread uses *Screen* only when the glint has the default blend (decided).

## 8. Capture

Captured modifiers use the **Vanilla** anchor on both ends, also on model forms, so the film looks
like the game did.

- **Leash (mob capture):** option **Record leashes** in the Conditions tab, **on** by default. Each
  tick the holder of every captured entity is read and only attach and detach changes are written:
  a Leash modifier on the holder's replay, destination the leashed replay. A leash tied to a fence
  (the holder is not a replay) goes on the **mob**'s form with a **Point** destination at the knot.
- A leashed mob that was not picked in the capture is **captured too** when *Record leashes* is on:
  one led by the recording player or by a captured entity. One tied to a fence that was not picked
  stays out. An entity that leads a captured mob and was not picked is captured as well.
- One modifier per destination, reused and switched with its track.
- A replay **without a form** gets an `AnchorForm` (draws nothing) to hold the modifier; the entity
  position is its base, so the vanilla offsets apply on it.
- A bobber that hooks a captured entity makes the destination that **Entity**; hooking an entity
  that is not captured keeps a **Point** that follows the bobber.
- **Fishing line:** recorded whenever a player is recorded (also outside the mob capture): a
  Fishing line on the player's replay, destination a Point following the bobber (x/y/z keyframes),
  disabled when the rod is reeled in; the bite state of the bobber drives the particle track. The
  approaching particles are sent by the server, so detecting that state is to be checked in the
  phase.

## 9. Phases

| Phase | Scope | Difficulty and reasoning |
|---|---|---|
| **LS0** | This blueprint | ✅ |
| **RP1** ✅ | Shared domain (package `modifiers/rope`, check in `tools/check_ropes.py`): `RopeGeometry` with the curves of the game measured from the destination to the holder, `RopeSettings`, `RopeTable`, `IRopeModifier` collected by `ModifierCapabilityCollect`, `RopeModifier` (all the shared values) and `LeashModifier`, default layer 1. The Leash type is **not registered yet**: without panel, strings and drawing it would be an inert entry in the picker, so registration moved to RP3 | **Medium-high** · reasoning high. Pure maths and registration. |
| **RP2a** ✅ | Drawing core (`forms/renderers/rope`): `RopeRenderer` hooked after every form in `FormRenderer.render`, `RopeMesh` with the ribbon of the lead and a camera-turned thread of about 1 px, light blended between the ends, opacity from the envelope. Destination: a point (absolute or relative) or a replay at its position (`ColorReplayView`). Editor previews draw a point as relative. Tested in game | **Very high** · reasoning high to max. |
| **RP2b** ✅ | Anchors (`RopeAnchors`): holder from the selected bones (one rope each), the held item bone of a model, or the point of the game (`getLeashPos` of the entity of a mob form in its posture; the player numbers for a model), and destination from a bone, the hand, `getLeashOffset` of a mob, the base of the neck of a player, or the base. `RopeBlend` for the brief change between point and replay. Actor replays now draw inside the view of their film (`FilmReplayPlaces.ofActor`), so they reach other replays (color masks that follow a replay now work on them too). Tested in game. Left out: the turn of the point of a swimming or gliding player model, the rod tip (RP5a), and the transforms of groups, anchors or relative mode on a destination | **High** · reasoning high. |
| **RP2c** ✅ | Ropes in the shadow pass of a shader pack (a rope under half opacity casts none; since 2026-12-26 only with a pack that has no shadow dither: with it, the shadow of a rope or a thread is as faint as it is, `ShadowCasters#faintest`, not seen in game yet. A see-through thread was taken for an opaque one because of the second color, that it does not use: fixed the same day), see-through ropes in the sorted soft queue (`SoftFlatDraw`), the color and fade of Trail copies, camera-relative replays measured in the space of the form (a point is relative and no replay is reached), thread width from the viewport so exported video keeps 1 px, GL state put back. Render layers need no hook: the table entries already carry them (RP6). **Tested in game**, with or without a shader pack: under Iris the leash program is the one of the pack | **High** · reasoning high. |
| **RP3** ✅ | `LeashModifierType` registered (category Generate), `RopeModifierType` and `RopeVariables` shared by both types, `UIRopeModifierPanel` and its client descriptor (`modifiers/types/rope`), tracks and groups, 40 new texts in the 22 languages (the rest reuse existing ones). First phase that can be tried in game. Not done in the panel: the "Use the block I look at" button, rows that follow the mode, the texture option and the knot | **Medium** · reasoning medium. |
| **RP4** ✅ | Leash capture: option **Record leashes** (Conditions tab, on by default), `LeashCapture` reads the holders each tick and `RopeCaptureWriter` (pure) writes the modifiers and their `enabled` keys. Who leads a captured mob is captured too, as what a captured entity rides is, and the knot of a fence is captured as a replay of its own (shown from the tick it is tied until it is gone). A mob tied to a fence gets its start moved to the point it is led by (origin offset), and a player replay without a form gets an `AnchorForm` that the Vanilla anchor treats as a player. Not recorded: takes of a co-op room, which only send the player tracks, as for the mob capture. Tested in game | **High** · reasoning high. |
| **RP4b** ✅ | First person: `RopeRenderer.renderFirstPerson` draws the ropes of the replay that is looked through (and of its body parts) from the point of the game, one per modifier whatever its anchor or origin offset. Used by the POV camera clip (option **First person ropes**, on by default), the first person view of the film editor and a film played with the player as a replay. Camera roll is not undone. Each replay has the same option in its POV section, which also rules the first person view of the editor. With it came: restoring a world after a take takes the leads off and lets the saved ones tie again (the clients were never told, and a lead out of reach is not restored instead of dropping), a knot removed by that restore drops no leads, and a replayed lead is no longer tied to the unseen stand-in. Tested in game. The fishing rod tip in first person goes with RP5a | **Medium-high** · reasoning high. |
| **RP5a** ✅ | `FishingLineModifier` (`bbs:fishing_line`: fishing curve, black thread) with its type, bobbers (`BobberSettings`, `RopeBobber`: at either end, size, offset, a keyed image that defaults to the game's), the rod tip as the point of the game in third and first person (`RopeGrip.ROD`; Automatic takes it instead of the item bone of a model), the body of what is hooked as the point of a destination, and the Bobbers section of the shared panel. Own render layers of the bobbers go with RP6. Tested in game | **Medium** · reasoning medium. Reuses RP1 to RP3. |
| **RP5b** ✅ | Fishing particles: keyed state (`particle_state`, holds from key to key) with one particle per state, shaped as the game does (a wake that reaches the bobber when the state ends, a burst on the bite; the game's `fishing` particle brings its bubbles). Emitted by the film once per tick (`FilmRopeParticles`), not by the draw, so a parked playhead does not repeat and form editor previews show none. No sound: the splash is a sound clip. Tested in game | **Medium-high** · reasoning high. |
| **RP5b2a** ✅ | Section 4.1: waiting state with its splashes, winding wake (wiggle, random direction, direction, distance), bite sound and manual dip. The states are now ordered none, waiting, approaching, bite (0 to 3), so state keys made before this phase must be remade. The maths is in `FishingMotion` (read from the keys of the state); the panel of the line is its own class. The sound plays while the film plays; that it reaches the audio of an export is not checked. Tested in game | **Medium-high** · reasoning high. |
| **RP5b2b** ✅ | Section 4.1: main and secondary particle per state, ids and arguments as keyed text tracks (twelve, grouped by state), an empty id for none. The secondary one is a bubble by default for the approach and the bite, none for the waiting; it still dies outside water until RP5b3b. In the key editor an id is typed, the picker is in the panel. Tested in game | **Medium** · reasoning high. |
| **RP5b3a** ✅ | Section 4.1: the particles of a line are made, ticked and drawn apart from the world (`FishingParticlePlayback`, over the seeded isolated particles of BBS), with a keyed seed. A jump of the playhead makes them again from up to 100 ticks before, reading the settings at each of them; how far the end walked in between comes from the keys of its replay (anchors and groups are not followed back). The ticks keep only the bite sound (`FilmRopeSounds`). Tested in game | **High** · reasoning high. |
| **RP5b3b** ✅ | Section 4.1: block and fluid list with its mode (`FishingHabitat`, `minecraft:water` only by default), which rules where the splashes and the wake appear and where the bubbles die. A bubble is the second particle of a state, or any bubble particle of the game, which no longer asks for water on a line (`LineBubbleMixin`). The pop particle is left only where the rule kills one, not when it dies of age. The bite burst of the main particle appears anywhere, as in the game. Tested in game, the mixin included | **High** · reasoning high. |
| **RP5c** ✅ | Fishing line capture (`FishingCapture`): the casts of the recording player and of captured players as a Fishing line on their replay, to the point of the bobber or the replay of what it hooks. Bite from the bobber, approach (direction and distance) from the particle packets, waiting while it floats; wiggle 0, no dip. The line keeps its sounds, and a take that records sounds leaves the ones of the rod and the bobber splash out. The option is **Record ropes** and rules both ropes; the server leaves the bobber clip of the take off, the projectile capture skips bobbers and the POV capture skips the particles of those fish. Not in takes of a co-op room, which stay as they were. The wake and the wait only reach a bobber within 32 blocks. Tested in game | **High** · reasoning high. |
| **RP5c-fix** ✅ | From the first test in game. Particles written with depth, as the game's: Iris draws opaque particles before the water, which hid them. The bite bursts once. The waiting and wake particles climb to the surface from a sunk bobber. New: what the bobber gives off going into the water (two particles and a sound, found from its places, no entity needed), and the cast and reel sounds when the line is switched on and off. The bobber is turned as the camera, as the game's. Tested in game | **Medium** · reasoning high. |
| **RP5c-fix2** ✅ | Second test in game. Splashes of the wait spread again (the seeds of two ticks gave the same random of Java, so there were none until the chance grew near the end). The recorded sound clips of the rod are left off with the bobber ones, so a cast is heard once. A held rod takes the cast model while its form has a fishing line on (`CastRod`: model, mob and item forms and the POV hand; not the vanilla first person hand). Tested in game | **Medium** · reasoning high. |
| **RP5c-fix3** ✅ | Third test in game. A rope of the rod starts at the tip of the rod as drawn (model hand slot or mob arm, with the display transform of the item), Auto and Vanilla alike; the numbers of the game stay for a holder with no rod drawn. Experience orbs: option **Record experience orbs** (on by default), each orb is a replay with its path, flying into who takes it with the pickup sound when sounds are recorded, and its spawn clip is left off (`OrbCapture`). Tested in game | **Medium** · reasoning high. |
| **RP5c-fix4** ✅ | The rod follows the arm only with the **Hand** anchor (its drawn tip). Auto and Vanilla are a still point, as in the game, moved to where the drawn tip is for a player at rest, standing or sneaking. Bone anchors are as before. Replaces what fix3 said of Auto and Vanilla. Tested in game | **Low** · reasoning medium. |
| **RP5c-fix9** ✅ | Recording again over a replay with a line showed the old one going to a wrong, still place: the player wears the form of the replay without its keys. The ropes with a keyed end are hidden in the copy that is worn. Tested in game | **Low** · reasoning low. |
| **RP5c-fix8** ✅ | A thread cast no shadow with a shader pack: it was as wide as on screen, under a texel of the shadow map, and turned to the camera. In the shadow pass it is drawn with the line program of the game, as the line of a rod, so a shader pack casts both alike. Tested in game | **Low** · reasoning low. |
| **RP5c-fix7** ✅ | Ropes and bobbers were misplaced with a shader pack: the stack of the film forms has the view of the camera in it there, and not without one, and the ropes mixed both. Their points are now all measured from the camera and placed with the view of the pass (`InverseView.getView`), whoever draws. Nothing particular to a shader pack. Tested in game | **Medium** · reasoning high. |
| **RP5c-fix6** ✅ | A take that writes over a rope hidden with the eye (its own or its folder's) shows it again; before, the new recording stayed hidden. Tested in game | **Low** · reasoning low. |
| **RP5c-fix5** ✅ | An item picked up by a replay without an actor flew into the player who watched: the collector is a fake player no client knows, and the game then takes the local one. It is told apart (`c20`) and flies to where the replay is at the tick of the pickup, with the sound of the game (`CollectedItemFlight`). Its packet is handled at once: queued again it ran after the removal of the item, which then only vanished. Not of ropes: any recorded pickup. Tested in game | **Low** · reasoning medium. |
| **RP6** ✅ | Render layers for ropes and bobbers: the colour effects (with their masks) and the glints that share a layer reach them (`RopePaint`). An element that nothing reaches is drawn as before; a reached one as a textured strip with the program of the entities. A thread takes a default-blend glint as Screen, and only glints of Form scope apply. Bobbers can have their own layers (option in the Bobbers section). Limits: masks are measured against the box of the rope or bobber, not of the form; a thread casts its shadow without effects; a see-through rope may lose its glint. Tested in game | **High** · reasoning high. |
| **RP7** ✅ | Dropped items on replays that are not actors. **Nothing to build**: the server runs the action clips of every replay, with a stand-in player for the ones without an actor, so `ItemDropActionClip` already spawns the item there (seen in game: the fished item and its flight, RP5c-fix5). It is an item of the world, not a visual one of the client: outside faithful items a real player who walks over it takes it, as with any replayed drop | None. |
| **RP8-fix** ✅ | A film played with the player as a replay showed their rod uncast: the hand is the one of the game. The rod of that player is cast while the replay has a line on. Tested in game | **Low** · reasoning low. |
| **RP8** ✅ | Polish found in use (the RP5c-fix rows) and a closing review. From the review: takes of a co-op room make no ropes or orbs at all, as RP4 and RP5c said (only the server side was gated, so the recording player got a line over the real bobber), and the water entry tracks are grouped in the timeline. Texts complete in the 22 languages. Left as they are: masks measured against the box of the rope and not of the form (RP6), and a see-through rope may lose its glint | Done. |
| **RP9** ✅ | Cast rod as an option: keyed **Cast rod** on the Fishing line (`cast_rod`, off by default, on in captured lines). Only a line with it on casts the rod; replaces what RP5c-fix2 and RP8-fix say of any line. Rods are told by class or by the tags `c:tools/fishing_rod` and `minecraft:enchantable/fishing` (`FishingRods`). A mob casts only the rod of the hand of its line; an item form has no hands. Not tested in game | **Low** · reasoning medium. |
| **RP10** ✅ | Timeline tracks of both ropes in one group per panel section (groups do not nest, so the offsets are inside them); loose: thickness, envelope and, on the line, the particle state and seed. Not tested in game | **Low** · reasoning low. |

The Leash is usable after RP4.

## 10. Reuse

- Destination field: `ArrayModifier.objectReplay` / `objectMode` / `objectMember`,
  `UIReplayPicker`, `FilmObjectOffsets` (limb resolving).
- Particle value: `ParticleSettings`; emission: `VanillaParticleFormRenderer`.
- Per-form table pattern: `OutlineTable` / `IOutlineModifier`.
- Entity of a mob form: `MobFormRenderer.getRenderEntity()`.
- Parked playhead rule: `SoundActionClip.noteClientFilmTick`.

## 11. Risks

- Soft transparency and shader packs for the new geometry.
- World positions inside a form render (film transforms, groups, anchors, mounts).
- Replays are referenced by uid, so reordering keeps the destination.
- The first person view uses third person points.

## 12. First person (RP4b)

Vanilla has no screen-space rope: in first person the same world geometry is drawn, only the holder
end is computed from the camera.

- Leash: `0.39` to the main arm side, `-0.6` down, `0.3` forward of the eyes, turned with yaw and
  pitch read at half the partial tick (a slight lag).
- Fishing line: from the camera projection, scaled by `960 / fov`, moved by the arm swing.
- **Walking bob:** neither formula includes it. The game bobs the whole view, rope included, so the
  rope follows without extra code. 3.0 already bobs the view of a POV
  (`FirstPersonHandBobbing`, `bobStrength` track, the game's View Bobbing option), so there is **no
  rope parameter** for it.
- The **POV camera clip** gets the option to draw ropes as in first person (on by default). The
  view is decided when drawing: the modifiers and the capture need no first-person mode, and both
  modifiers share it. The rope is drawn even though the holder form is not.

## 13. Hands (decided)

A keyed **Hand** parameter (main / off, relative to the main arm of the player) in both modifiers.
The capture does not split modifiers by hand: in the game a leash leaves from the main arm side
whatever hand used the lead, and a player has one bobber at a time.

The destination has a keyed **Destination hand** of its own (`destination_hand`), used when its
anchor is Hand; **Hand** only chooses the side the rope leaves from.

## 14. Casts of a take (decided, RP5c)

With the capture option for ropes on (**Record ropes**, renamed from Record leashes as it covers
both), a recorded cast is shown by the Fishing line and not cast again: the projectile action clip
of the bobber is left in the replay but **disabled**, so one click brings the real bobber back. It
applies to every replay with recorded actions, actors or not, since both replay them. The clips of
the use of the rod stay: they only put it in the hand. What the catch drops has its own clips. With
the option off nothing changes. The option also rules the fishing line of a take without mob
capture.
