# How to: Wind modifier

The form, or some of its limbs, sways with the wind without any bones. Code: `modifiers/wind` (no UI) and `modifiers/types/wind` (panel).

- **No state.** `WindField` gives how much something leans from the tick and the place in the world only. The same tick gives the same picture after a jump, in the video and at any frame rate, and two plants side by side do not move alike.
- **The bend.** `WindBend` turns each slice of the piece more than the one before, along its middle line: it never gets longer, and what is before the line starts does not move at all. The end goes a little later than the start.
- **What stays still.** In the Form scope the bottom, or the top with "Hangs from above". In the Limb scope the joint of the limb, and it bends away from it. "Moves from" leaves more of it still.
- **Body parts.** With "Include body parts" they go along with the form as one thing (`PieceReach.together`, as the Spring does).
- **Speed.** What there has been of the sway is the tick times the speed, so a speed with keyframes makes it jump. For a wind that rises, animate the strength.
- **Not the physics.** `ModelForm.wind` is another thing: it pushes the bones that have physics.
