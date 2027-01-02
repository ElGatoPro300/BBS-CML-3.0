# How to use and extend: Trail, Variables and exposed variables

> **Status:** Landed (blueprint phases F0–V3). Design and decisions: [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md). Authoring contract for new modifier types: [how-to-modifier.md](how-to-modifier.md) (item 12).

Two modifier types work together:

- **Trail** is a *generator*: it draws the form again as delayed, fading copies (or as frozen snapshots). The original is instance 0; the copies are instances 1…N.
- **Variables** is a *driver*: it declares variables and holds **rules** that override values of other modifiers, per instance and per tick.

## 1. Order: before and after

The Modifiers timeline lists modifiers in evaluation order. A modifier receives the result of the ones **before** it.

- Modifiers **before** a Trail shape the state that is copied and delayed (a Shake before the Trail trails behind itself).
- Modifiers **after** a Trail run once per instance, at the **current tick** by default. The Trail toggle **Later modifiers use the copy time** makes the ones after it run at the copy's own time.
- With several Trails (nesting) a modifier is delayed by every Trail that comes **after** it. Each instance of the outer Trail is the original the inner Trail copies: delays add up, opacities multiply, offsets add, scales multiply.
- A Variables modifier is not a pipeline step: its rules can target any modifier of the stack whatever its position. Its position only orders it against other Variables modifiers.

## 2. Trail

| Control | Meaning |
|---|---|
| Copies | Copies besides the original (0–1000, stored, not keyed; rules may override it). |
| Spacing | **Time** (copies lag behind in ticks) or **Distance** (copies are spaced by the path the form travels, see section 2.1). |
| Delay | Ticks each copy lags behind the previous one (animatable; Time spacing). |
| Maximum separation | Blocks from one copy to the next at most (animatable; Time spacing; 0 = no limit). Where the form goes faster than that the copies come closer, also when a rule writes the delay. It goes by the path of the form, or of its limbs with *Measure the limbs*. Frozen copies stay where they were left. The preview of the form editor has no path, so it does nothing there. |
| Time density | Rate the past is read at, 1 = normal (animatable). Key it below 1 for slow motion so the copies spread out smoothly. |
| Min opacity / Fade curve / Reverse opacity | Opacity of the last copy, the curve along the copies, and whether the oldest copies are the most opaque. The curve is any interpolation (with its arguments) or, with **Keyframes**, a drawn curve; linear by default. |
| Minimum travel: Minimum distance / Distance fade / Hide when still | Copies show only after the form has moved **Minimum distance** blocks of path away from them (0 = off) and reach full opacity over **Distance fade** blocks, shaped by the entry curve (the exit curve while they hide again). With **Hide when still** on they hide again when the form stops; off, once the form has moved that far from the start they stay. Works in Time spacing; needs a film or a live entity (the editor preview has no path). The three are also instance variables (`threshold.*`). |
| Measure the limbs | With **Hide when still** on (stored, off by default): the copies go by how far the limbs travel, the chosen ones or all of them in the Form scope, and not the form, so an arm that moves leaves copies on an actor that stands still, and they hide when it stops. It is measured half a block from the joint of each limb, or from the origin of a form for its base transform; the one that travels the most counts. |
| Fade in | Ticks a copy takes to appear when it has no past yet (animatable). Copies without enough past stay hidden, then fade in. |
| Freeze mode / interval | Copies are snapshots taken every *interval* ticks, kept where they were taken and fading with age. The switch is animatable: each copy uses the value active at the instant it represents. |
| Anchor | Where a frozen copy sits: **World** (stays where it was left), **Follow position** (travels with the form), **Follow rotation** (travels and turns with the entity) and **Follow all** (stays in the world where it was left, like World, but shows the form live **at the lag of the copy**: its transform, the transforms of its body parts, the poses of its limbs and the procedural animation run as the form's do, each copy runs behind the present by a lag that grows with its age in the proportion delay / interval, so the newest copy is the present and the oldest one is `copies * delay` behind just before it drops out; Freeze mode Position only is the same without the lag). In World, Follow position and Follow rotation the captured pose is kept unless Freeze mode says otherwise. |
| Freeze mode (Everything / Position only) | What a frozen copy keeps of the instant it was left behind. **Everything** (default) is a photograph: position, pose, procedural animation, IK and physics stay at that instant. **Position only** keeps just the place: the copy stays where it was generated while its pose, its procedural animation (the walk cycle of a mob), its IK and its physics run as the form's do now. Not animatable; a rule can set it per copy. It does nothing without Freeze. |
| Shadows | The round shadow of the game on the ground, under each copy (off: only the base form has it). It has nothing to do with a shader pack: there the copies always cast their real shadow, as faint as they are with *Shader shadow dithering*, unless the form itself has its shader shadow off. |
| Transition / Entry curve / Exit curve | Fixed copies (Freeze on) fade in when they are created and fade out over the last part of their life, instead of appearing at full opacity and vanishing at the minimum. **Transition** is the length (ticks, or blocks with Distance spacing; 0 = off). Each curve is any interpolation (with its arguments, Bezier included) or, with the **Keyframes** switch, a keyframed curve drawn over the progress (x 0 to 100, y the opacity factor), like the envelope of a clip. |
| Enabled fade | With a keyed **Enabled**, the whole Trail fades in after it is switched on and out after it is switched off over the **Enabled fade** length (ticks, own parameter, 0 = plain switch), using the entry and exit curves. Only the last change counts; without keys it is a plain switch. |
| Include body parts | Scope Form: the copies also draw the body parts of the form. |
| Scope Limbs | The copies show only what is ticked, in the form and in any of its body parts: a **bone** with the body parts that hang from it, or the **base transform** of a form, which is all of it with everything that hangs from it. So a tree in the hands of a player can leave copies by itself. The limb weight scales the opacity of each bone, or of the whole form for its base transform; a mob shows a bone or not. With nothing ticked there are no copies. |

### 2.1 Distance spacing and slow motion

In Distance spacing the controls change: **Distance** (blocks between copies, animatable), **Cut distance** (a jump longer than this in one tick, a teleport or film cut, is not travel) and **Max lookback** (ticks a copy may reach back to, 200 by default). The path is the position of the entity plus the translation of the form transform; moving limbs in place add nothing.

- **Freeze off (sliding copies):** copy `k` is always `k * Distance` of path behind the form and moves with it. A stopped form keeps its copies where they are.
- **Freeze on (fixed copies):** a copy is left behind each time the form advances `Distance`; it stays where it was taken. A stopped form creates no copies and loses none: the oldest is dropped only when a new one appears, and opacity fades smoothly towards that moment.
- **With Arrays after the Trail** (films): when an Array has an **offset object**, each of its copies moves around the form, and the Trail follows the path of **each copy** instead of the one of the form. It works with any number of Arrays and Trails. An Array with a fixed step moves nothing, so the Trail follows the form. While something that places the copies has keys or a rule, or the object is a limb, fixed copies slide a little once the film is longer than **Max lookback**: raise it if it shows.
- The pose of a copy is the one the form had when the path reached that point, so limbs match the slow motion.
- The form-editor preview has no entity, so it uses Time spacing there.
- With a long film, the path is only computed where the Trail is enabled and only as far as the film has been played.

**Time density** is the manual companion: in Time spacing the time of a copy is found by integrating the density over the past, so a key from 1 to 0.3 spreads the copies without making the existing ones jump (keying Delay does jump them).

Copies come from a history of the real evaluated state (including IK and physics) while playing, in the editor, on live entities and in video export; where the history does not reach, the film is re-evaluated at the copy's time. The history lives in memory only and is emptied when the Trail goes away.

## 3. Variables

**Own variables.** A Variables modifier declares variables (name, type float / int / bool, default). A variable is local to its modifier unless **Publish in the stack** is on; published names must be unique in the host and turn red when they clash. Inside formulas: `var.<name>` for the modifier's own variables and `var.<Modifier>.<name>` for published ones.

**Rules** run top to bottom and accumulate (the last rule that sets a value wins; add / multiply / min / max combine). **Stop here if it matches** skips the later rules for that target. Modes: every N (with offset), even / odd, index range, curve over `t`, pattern, random (deterministic from index, tick and seed) and free expression.

**Targets.** Animatable numeric / boolean parameters of any modifier of the host, the writable instance variables of generators (section 5), and **Limbs** (the bone set of a modifier that supports the Limbs scope; operations Set / Add / Remove, applied after the form default and the keyed limb weights).

**Value order.** default → keys → rules.

**Built-in names** (read-only, `var.` prefix): `index`, `count`, `t` (0 to 1 over the instances), `tick` (the present time of the host, the same for every copy), `copy.time` (the time the copy shows: `tick` minus its lag), `copy.life` (ticks since the copy appeared, 0 for the original), `random` (deterministic per instance and tick), `outer.index`, `outer.count`, `outer.t` (0, 1, 0 without an outer generator) and `depth`. Functions: `mod`, `floor`, `min`, `max`, `lerp`, `sin`, `cos`, conditionals, `ease(name, t)` with the interpolation names, and `rand`.

**Live values.** The Variables panel shows the current `index`, `count`, `t`, the declared variables and the result of each rule at the playhead.

**Debugging a rule that does not see the instance you expect.** Start the game with the environment variable `BBS_DEBUG_RULES=true` (or the JVM property `bbs.debug.rules`): every time the result of a rule changes for an instance it prints one line to the console, `[rules] instance <index>/<count> lag <ticks> tick <present> -> rule <target> MATCH|NO_MATCH <value> (from <walk>)`, with the walk that asked for it. A second kind of line, `[rules] track <id> for instance <i>/<n> (rules saw <j>/<m>) at tick <t> -> offset ZERO|<value>`, appears when the Replay offset of a track for an instance becomes zero or non-zero. Nothing else is printed and it costs nothing when the variable is not set.

**Where rules apply.** Rules need keyframe maps, so they work in films and animation states. Live entities and the form-editor preview draw their copies without rules.

## 4. The "?" catalog

Each modifier panel has a **?** button (bottom right) that switches to the catalog of its exposed variables: name, kind (context / instance), value type, default and description. It is the reference for what a rule or formula can read or write.

## 5. Exposed variables

### Trail (instance variables, writable)

| Variable | Type | Default | Description |
|---|---|---|---|
| `opacity` | float | 1 | Opacity of this copy (1 for the original). |
| `delay` | float | 0 | Ticks this copy lags behind the present. |
| `shadow` | bool | 0 | Whether this copy has the round shadow of the game on the ground. |
| `anchor` | enum | World | Where a frozen copy sits (world, follow position, follow rotation, follow all: in the world, live). |
| `freeze_mode` | enum | Everything | What a frozen copy keeps of its instant: everything (a photograph) or only its position, the pose running as the form's. |
| `transform.translate_x`, `_y`, `_z` | float | 0 | Moves this copy along each axis (world / entity space). |
| `transform.rotate_x`, `_y`, `_z` | float | 0 | Rotates this copy, in degrees (X, then Y, then Z), around its pivot. |
| `transform.scale_x`, `_y`, `_z` | float | 1 | Scales this copy along each axis, around its pivot. |
| `transform.pivot_x`, `_y`, `_z` | float | 0 | Point of the form, in blocks, that the rotation and the scale keep fixed. A pivot alone changes nothing. |

The transform variables were `offset_*` and `scale_*` before; rules saved with those names are renamed when they load. They transform the **whole copy**.

**Per-limb transforms.** A rule can also change single bones of a copy: in the rule block, pick the Trail, choose **Limbs...**, then a bone and a channel. The variables are `limb.<bone>.transform.<kind>_<axis>` (formula `var.limb.<bone>.transform.<kind>_<axis>`), kinds `translate` (pose editor units, 1/16 of a block), `rotate` (degrees, composed after the bone's own rotation) and `scale` (multiplied), axes x, y and z, defaults 0, 0 and 1. They apply to the final pose of the copy, so they also work on bones driven by IK or physics, and they do not depend on the Limbs scope. For a body part the id starts with its chain, `bp.<id>.limb.<bone>...`, and `self` is its base transform (`bp.<id>.limb.self.transform.scale_x`), which turns and grows around its own origin; the picker only lists the bones of the form, and *Add copies...* of the Smear Frames makes these. Formulas can read any of them, and the whole-copy ones, as `var.<id>`; they read the value the copy has before the rules of that pass.

Trail context variables are the built-ins of section 3 (`index`, `count`, `t`, `copy.time`, …).

### Transform Overlay

Not a generator, so it has no instance variables of its own: its **parameters** are the targets (the same ids as its tracks), and a rule replaces, adds to or scales them. All are floats in the "?" catalog, grouped by kind.

| Variable | Default | Description |
|---|---|---|
| `translate_x`, `_y`, `_z` | 0 | Movement added to the transform of the form (blocks). |
| `rotate_x`, `_y`, `_z` | 0 | Rotation added, in degrees (X, then Y, then Z). |
| `rotate2_x`, `_y`, `_z` | 0 | Second rotation added, in degrees. |
| `scale_x`, `_y`, `_z` | 1 | Scale of an overlay: 1 changes nothing, what is above or below 1 is added to the scale of the form. |
| `pivot_x`, `_y`, `_z` | 0 | Pivot added (blocks). |
| `envelope` | 1 | Intensity of the whole overlay, 0 to 1. A rule on it fades the overlay without touching its values. |
| `enabled` | 1 | Whether the overlay applies. |

The set of **Limbs** (in the Limb scope: the `self` target of the form, `bp/<id>/self` for a body part) is a target as well; type those ids in the Limbs box of the rule. Each copy of a Trail reads the rules for its own instance, on either side of the Trail (section 6, example 8).

### Pose Overlay

Not a generator. The pose itself is keyed in tracks under the modifier (the Pose base of each form and one track per bone), so its targets are the intensity and a family of **per-bone values**, written by a rule on top of what the track of that bone gives.

| Variable | Default | Description |
|---|---|---|
| `envelope` | 1 | Intensity of the whole overlay, 0 to 1. |
| `enabled` | 1 | Whether the overlay applies. |
| `limb.<bone>.translate_x`, `_y`, `_z` | 0 | Movement of the bone added to its track (pose editor units). |
| `limb.<bone>.rotate_x`, `_y`, `_z` | 0 | Rotation of the bone, in degrees. |
| `limb.<bone>.scale_x`, `_y`, `_z` | 1 | Scale of an overlay: 1 changes nothing. |

The bones are picked in the *Limbs* group of the target picker. A bone with no track still moves when a rule writes one of its channels. In the Limb scope (called **Tracks** for this modifier) the ticked rows decide which bones, and the Pose base, take part; a rule on the set (`targets`) can bring more in for some copies.

### Time (every modifier that reads keys)

Every modifier that reads keyed values of its own (the Overlays, the Shake, Color, Glint, Outline, ...) has one more rule target, **Time**. It is the tick the modifier reads its **own** tracks and keyed parameters at; by default the tick the stack gives it (the present, or the copy's time if the Trail says so). A rule can set it (an absolute tick), add to it (a shift), clamp it (Min / Max) or scale it (Multiply). It does not move the animation of the form, and it is not a value formulas can read: there is no `var.time`.

The **life of a copy** is `var.copy.life`: the ticks since it appeared. For a Freeze stamp it is its age (`var.tick - var.copy.time`, it grows every tick and a new stamp starts at 0); for a copy that follows the form it is the time its own clock has run since the start of the form (`var.copy.time`, 0 until the copy has a past); 0 for the original. With nested Trails it is the life of the innermost one. The **age of a copy** is `var.tick - var.copy.time`: 0 for the original, `index * delay` for a following copy (constant), and for a Freeze stamp the ticks since it was left behind (it grows every tick, and a new stamp starts at 0). With nested Trails it is the sum of the ages.

| Variable | Default | Description |
|---|---|---|
| `time` | the tick the modifier would read | Tick the modifier reads its own keys at. Film replays and animation states only. |

### Variables

The Variables modifier exposes no instance variables; its declared variables are the ones the user creates.

## 6. Worked examples

1. **Fading afterimage.** Trail: 8 copies, delay 1, min opacity 0.05. Nothing else.
2. **Every other copy bigger.** Variables rule: target Trail → `scale_x`, mode even / odd (odd), op Multiply, value 1.5.
3. **Copies spread sideways.** Rule: target Trail → `offset_x`, mode curve over `t`, from 0 to 2.
4. **Shake only on the odd copies.** Place a Shake **after** the Trail; rule: target Shake → `enabled`, mode even / odd (odd), op Set, value 1; the Shake itself starts disabled.
5. **Different bones per copy.** Shake with Limbs scope after the Trail; rule: target Shake → Limbs, mode range 1–2, op Set, limbs `limb/head, limb/arm`.
6. **Flash with slow motion.** Trail: 12 copies, Spacing Distance, Distance 0.8, Freeze on (fixed copies). The streak keeps its spacing when the form slows down and stops growing when it stops. For a sliding streak instead, turn Freeze off.
7. **Trail inside a Trail.** Two Trails in a row: 3 copies × 2 copies make a grid of 12 trailing instances (the original plus 11 copies); delays add up.
8. **Copies that rise as they age** (film only). Replay modifiers, top to bottom: Trail (8 copies, delay 2), Transform Overlay, Variables. Rule: target Transform Overlay → `translate_y`, mode curve over `t`, from 0 to 1.5. The original has `t` = 0 and stays where it is; the oldest copy is 1.5 blocks higher, and the others in between. The overlay is below the Trail, so it moves the group of each copy (it does not turn with the copy). Put the Transform Overlay **above** the Trail and each copy carries its own rise inside the form instead, so it turns and scales with the copy. For a rise that depends on time and not on the place, use the mode expression with `var.copy.time`. The same rule on `envelope` (curve from 1 to 0) fades the overlay along the copies.

9. **Copies that play a pose animation from their birth** (film or animation state, Freeze or not). Replay modifiers, top to bottom: **Trail**, **Pose Overlay**, Variables (the Trail goes **above** the overlay, see the note below). The Pose Overlay has a "Pose base" track with its keys (here three, starting at tick 16: pose A at 16, pose B at 36, pose C at 56). Two rules in Variables:

   1. Target **Pose Overlay → Time**, mode **Expression**, operation **Set**, condition `var.index > 0`, value `16 + var.copy.life`. Each copy reads the track from its first key (tick 16) when it appears and plays on to the next keys.
   2. Target **Pose Overlay → Enabled**, mode **Expression**, operation **Set**, condition `var.index == 0`, value `0`. Without this rule the original (index 0) still plays the overlay at the present tick of the film: the condition of rule 1 only keeps that rule from changing the original's time, it does not switch the overlay off for it.

   The value is **first key tick + life**: with keys from tick 0 write `var.copy.life`; with keys from tick 100 write `100 + var.copy.life`. It works the same with a Trail with Freeze and one without. The two forms without `var.copy.life`, for the record:

   | Trail | Value of rule 1 |
   |---|---|
   | Freeze on (stamps) | `16 + (var.tick - var.copy.time)` |
   | Freeze off (copies that follow the form) | `16 + var.copy.time` (the replay starts at tick 0; otherwise subtract its first tick) |

   | Goal | Value expression (keys from tick 16) |
   |---|---|
   | Play from the birth of the copy | `16 + var.copy.life` |
   | Wait 10 ticks before it starts | `16 + var.copy.life - 10` (before the first key the track holds key 1) |
   | Loop every 40 ticks | `16 + mod(var.copy.life, 40)` |
   | Half speed | `16 + var.copy.life * 0.5` |
   | Hold the last key after 40 ticks | `16 + min(var.copy.life, 40)` |
   | The Trail's delayed playback, per modifier | `var.copy.time` |

   Notes: a copy that **follows** the form appears once, when its clock reaches the start of the form, so its life does not restart; use `mod(...)` to repeat the animation. With **nested** Trails `var.index` is the index of the innermost one: use the life as the condition (`var.copy.life > 0`). **Order:** a Pose Overlay **above** the Trail is baked into the pose of the original and every copy replays that pose delayed, so a rule per copy cannot reach it (the rule only sees the original); put it **below** the Trail, where it is applied on top of the final pose of the original and of every copy.

10. **Copies that stay in place but keep walking** (film, live forms and the editor preview). Trail with Freeze on (interval 4, 8 copies) on a mob or a model with a walk cycle, IK or physics, and the button **Freeze mode** on **Position only**. Each copy is left where the form was and from then on shows the pose, the walk cycle, the IK and the physics the form has now, fading with its age. With **Everything** the same copies are photographs: they stand still in the pose they were left in. To mix both in one Trail, leave the button on Everything and add a Variables rule: target **Trail → Freeze mode**, mode **Expression**, operation **Set**, condition `var.index > 0`, value `1` (or an even / odd mode for every other copy).

    Notes:
    - A copy that keeps only its position shows the **same** pose as the original at that moment (the previous frame's solved pose, so nothing is simulated twice); every such copy is in step with the form and with the others. For a pose that differs per copy use a Pose Overlay below the Trail with `Time = 16 + var.copy.life` (example 9) on top of it.
    - The modifiers **above** the Trail are not delayed in these copies (they copy the form as it is now); **Later modifiers use the copy time** still moves the ones below.
    - `var.copy.time` and `var.copy.life` do not change: they still measure the place of the copy (where it was left) and how long it has lived.
    - The anchors work as before: World leaves the copy at the place it was left, Follow position / Follow all make it travel with the form.
    - Copies that follow the form (Freeze off) ignore the button.

## 7. Adding exposed variables to a new modifier type

1. List them in the authoring contract of the proposal (name, kind, type, default, one-line description).
2. Return them from `IModifierType#getExposedVariables()`; the registry is open to addons, and a variable added later needs no change in the core.
3. Add the localized name and description keys (`...var.<type>.<id>` and `.description`) to **every** language file in the same change.
4. If the type generates instances, implement `IInstanceGenerator` and give each instance its context (`InstanceContext.builder(parent, index, count)` with time offset, alpha and instance variables); the render adapter only draws what the plan says.
5. Parameters meant for rules must be animatable ones (`getAnimatableParams()`); bone sets come from the Limbs scope.

## 8. Limits to know

- Instance counts have no cap: cost is copies × rules, assumed by the user.
- Sounds and running particles are not delayed in copies.
- Live entities and the form-editor preview: copies have no shadow on the ground and no rules. With a shader pack the copies of a live entity always cast its shadows.
- The Limbs filter, limb weights and body-part switch of nested Trails come from the outermost Trail.
- Freeze snapshots of an inner Trail are taken relative to the outer copy's time (approximate).
- Distance spacing: the path is the entity position plus the form transform translation, not rotated by the entity yaw and without bones; with a Time density below 1 the history window is not stretched, so very old copies may hide.
- Per-limb transforms on a body part have no entry in the picker (section 5), and a rule on a bone the form no longer has does nothing (its target shows as missing).
- **A Trail or an Array inside of a body part** (in its own stack, so it goes with it when the body part is saved or copied) leaves copies of that body part, where the whole actor had it. Next to one in the actor or in the film with that body part ticked in the Limbs scope:
  - Its limbs and *Include body parts* are the ones of the body part, and the transform of each copy (the step of an Array, a rule on `transform.*`) goes along the axes of what it hangs from.
  - *Distance* spacing and the minimum travel still go by the way of the actor. For a body part that moves by itself, use *Time* spacing, and *Measure the limbs* for *Hide when still*.
  - The copies of one generator do not have the ones of another: a Trail on the actor copies the tree, and not the Trail of the tree.
  - Rules on it have to be in the same body part or above it.
- A body part that hangs from a bone with a weight between 0 and 1 is drawn whole, without that opacity. Tick its base transform instead to fade it.
- A copy of some limbs has the armor and the items of those limbs, and a copy of a body part alone has none of what the actor wears or holds.
- Copies of a body part alone do not have the Motion Lines or the ropes of what holds it.
- Resource (link) overrides exist in the override layer, but no modifier exposes a link parameter yet.
- Limb ids in a Limbs rule are typed by hand.
- Modifiers inside nested body-part forms use the copy's whole time. They can be targets of the rules in the same body part, above it, in the film and in the animation state.
- Time rules need keyframe maps: they do nothing in the form-editor preview or on live forms. In an animation state, several states playing at once keep only the last one armed.
- The Time of a Pose Overlay after a Trail reaches a baked copy as translate, rotate and scale only (limit L-V7 of the Overlay blueprint).
- A Pose Overlay **above** a Trail is part of what is baked and copied: its rules cannot differ per copy (they see the original only). Put it below the Trail for per-copy rules.
- Freeze mode **Position only**: the pose of a copy is the previous frame's solved pose of the form (one frame late); on the very first frame, with nothing recorded yet, the copy is solved the ordinary way. In the editor preview a copy has no place of its own, so it looks like the original with its offset, scale and opacity.
