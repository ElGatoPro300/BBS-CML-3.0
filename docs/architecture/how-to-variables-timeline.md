# How to use the Variables timeline

> **Status:** Landed for films (blueprint phases VT0–VT5). Animation states (VT6–VT7) are included. Design and decisions: [variables-timeline-blueprint.md](variables-timeline-blueprint.md). `var.*` (Trail, Array, Variables modifier) is a different feature: see [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md).

A **variable** is a named number that changes along the film, drawn as keyframes. Anything that can read a formula can read it, so one curve can drive many things.

## 1. Two kinds of variable

| Kind | Formula name | Lives on | Edited in the Variables panel tab |
|---|---|---|---|
| Local | `bbs.local.<name>` | one replay | **Local** (the selected replay) |
| Global | `bbs.global.<name>` | the film | **Global** |

- A formula on a replay reads **that replay's** locals and the film's globals, whichever replay is selected in the editor.
- The film's **clip modifiers** have no replay: they read globals only; `bbs.local.*` reads 0.
- The **camera Math clip** reads globals only.
- The form editor (no film) reads every variable as 0.
- Each variable is a **float** or an **integer** (chosen when it is created, not changeable). Integers are whole numbers at every tick. Both can be used in any formula.
- Names use letters, digits and underscores and cannot start with a digit. Two variables of one store cannot share a name; a local and a global can. Two replays may both have `bbs.local.speed`.

## 2. The Variables panel

The panel needs the Modifiers feature on. Open it from the **Panels** menu of the film (it stacks next to Modifiers).

- Tabs **Local** / **Global** (icons; hover for the tooltip). Local needs a selected replay.
- **+** or right-click: add a float or an integer variable. A new one starts with a key `0` at tick 0.
- Drag the handle at the left of a track to **reorder** the tracks.
- Right-click a track: **Rename**, **Change color**, **Copy formula name** (puts `bbs.global.name` on the clipboard), **Remove**.
- Rename and Remove show how many places still use the name. **Formulas are never rewritten**: after renaming, fix them by hand or they read 0.
- Click a key to edit tick, value and interpolation in the side inspector. The track color is only a label.
- Before the first key a track holds its first value, after the last key its last value, and a track with no keys is 0.

### 2.1 Variables of an animation state

In the animation state editor, the **Variables** category (next to Base and Modifiers) edits the **local** variables of the open state. Inside a state `bbs.local.<name>` is always the state's own tracks, sampled at the **state time**; a replay that plays the state does not add its own locals. `bbs.global.<name>` is readable only when the state plays inside a film (read-only); in the form editor or the live world it reads 0. Field expressions work in the state's Modifiers category too.

## 3. Field expressions: variables in trackpads and sliders

In the **Modifiers timeline** (film hosts only), a numeric field (trackpad or slider) of Array, Color, Glint, Outline, Overlay Transform, Shake (amount, speed, phase), Step, Trail and Variables can hold an expression instead of a number.

1. Click the field and type, for example, `16 + bbs.global.strength`. Press Enter.
2. The field now shows the text in the accent color. The parameter follows the expression at every tick. Its keys are **ignored while the expression is set**.
3. Type a plain number to go back to a number and its keys. Typing only arithmetic (`2*3`) still becomes a number as before. An emptied field keeps its expression.

Dragging, the wheel, the chevrons and the arrow keys change the **last number** of the text:

| Text | After dragging up by 1 |
|---|---|
| `16 + bbs.global.strength` | `17 + bbs.global.strength` |
| `bbs.global.x * 0.5` | `bbs.global.x * 1.5` |
| `bbs.global.x` (no number) | `bbs.global.x + 1`, then `+ 2`...; down past zero `bbs.global.x - 1` |
| `bbs.global.x - 3` | `bbs.global.x - 2` (a number after `+`/`-` at the end counts with its sign) |

An integer field converts the final result to an integer. Fields that are not wired (envelope, per-limb weights, colour-mask transform, Shake limb phase, replay binding rows) stay numeric.

## 4. Variables modifier rules and the camera Math clip

- A **rule** of a Variables modifier (expression mode) can use `bbs.local.*` / `bbs.global.*` in both its condition and its value, next to `var.*`: condition `bbs.global.strength > 5`, value `bbs.global.strength * 2`.
- The camera **Math clip** accepts `bbs.global.*` in its expression (`x + bbs.global.shift`).

### 4.1 The sound of the film

`sound`, `sound.low`, `sound.mid` and `sound.high` say how loud the audio clips of the film are at the tick, from 0 to 1: all of it, the bass, the middle and the treble. They work wherever `bbs.global.*` does: `1 + sound.low * 0.5` in a size makes it beat with the bass.

- They follow the offset and the volume of each clip. Without a film, or without sound, they are 0.
- Inside an animation state they are read at the **state time**, as `bbs.global.*`.
- To move, turn or size something, the **Sound** modifier needs no formula, and can listen to one file only.

## 5. When something is wrong

- A name that does not exist, a local with no host, an invalid expression: the value is **0**, nothing crashes, the formula goes on.
- A name that is not a variable of this shape (`bbs.global.a.b`, `bbs.cloud.x`) is rejected by the formula editors like any unknown name.
- Creating a variable later fixes formulas that named it earlier: no need to retype them.
- A name with no variable is shown in **red**: a trackpad expression turns red, and the condition / value of a Variables rule turns red with the tooltip "Unknown variable". It still reads 0.

## 6. Worked examples

1. **One curve, two things.** Global float `intensity` keyed 0 to 10 over 60 ticks. Shake amount: `bbs.global.intensity * 0.1`; Trail copies (integer field, rounded): `bbs.global.intensity`.
2. **Per-actor timing.** Local float `lag` on each replay with different keys; a Trail delay `4 + bbs.local.lag` gives each actor its own delay with the same modifier setup.
3. **Switch by condition.** Global integer `phase` (0, 1, 2 at different ticks). A Variables rule: condition `bbs.global.phase == 1`, value `5`, target Shake amount.
4. **Camera.** Camera Math clip with `x + bbs.global.shake`, so one global curve moves the camera too.
