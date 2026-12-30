# How to: Spring modifier

The form, or some of its limbs, goes after where it is posed as if it hung from a spring. Code: `modifiers/spring` (no UI) and `modifiers/types/spring` (panel).

- **No state.** `SpringCurve.left(age)` is what is still left of a movement some ticks after it. `SpringPose` adds up every step of the `MotionPath`, each one times what is left of it. The same tick gives the same picture after a jump, in the video and at any frame rate.
- **Window.** The time it takes to fade, 40 ticks at most (`SpringCurve.MAX_WINDOW`). A slow spring with a lot of bounce would swing for longer: it is brought to rest at the end of the window instead of being cut.
- **Whole ticks.** What a film moves turns or stops on them, so `MotionTrack.ticks` looks at all of them in windows of up to 40 ticks.
- **Body parts.** With "Include body parts" they go along with the form as one thing.
- **Limbs.** With "Keep on the joint" the joint stays, and what the limb would be left behind swings it. With "Separate bones" each bone has a spring of its own, on the joint of the one it hangs from, and each one is slower than the one before (`chain_delay`).
- **Physics.** Bones with physics cannot be worked out in the past: the spring uses their pose before it.

A new modifier that looks at the past and is not a `MotionModifier` implements `FollowsMotion`, or the past is not kept for it.
