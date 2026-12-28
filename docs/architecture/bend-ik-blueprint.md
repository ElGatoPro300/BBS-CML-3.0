# IK of the joint inside a limb blueprint (BI series)

> **Status:** BI1 ✅ (solver), BI2 ✅ (chains), BI3 ✅ (editor and preset), BI4 ✅ (bones for other models). Approved 2026-12-27. **Not checked in game** (section 6).

## 1. What is built

An IK chain can fold the joint inside a bone (a [bend](cubic-bends-blueprint.md)): the hand of Steve goes to its controller, the
shoulder turns and the elbow folds by itself. Before, a chain of an arm and its end could only aim the straight arm.

It is a choice of each chain, `ik_bend` in `FormBone` (`bend` in the exchange format of `BoneIKIO`), **off** by default, so scenes that
exist do not change.

## 2. Which chains

A chain of two bones, the limb and its end, where:

- the limb has a joint that folds around **one** axis, which is not the one along the limb. The torso of Steve bends around three: it stays out;
- the end is a child of the limb and goes with the half that moves;
- no other chain takes those bones.

Any other chain is solved as if the choice were off, and the editor says so in the label.

## 3. Classes

| Class | Layer | Role |
|---|---|---|
| `BendLimbSolver` | Domain | The angle of the joint and the turn of the limb for a goal and a pole |
| `BendLimbApplier` | Client | From the frames of the model to the solver, and back to `orient` and `bend` |
| `IKBones` | Client | Names of the bones of a limb for the IK, and the ones a model lacks |

The angle has a closed form: the square of the distance to the end is `base + swing * cos(turn - straight)`, also when the end is not in
line with the joint. The limits, the inversion, the rest angle and what a bend inherits count.

- **Out of reach:** the limb is straight and aims at the goal. **Too near** for the limits: folded as far as they let, aiming too.
- **Side:** the pole says where the joint sticks out. Without one, the limb turns from its pose as little as possible.
- **Both ways:** a joint that can bend to both sides keeps the one of the pose.
- **Weight:** mixes the pose with the solution, in the turn and in the angle. At 1 the angle of the pose does not count.
- Stretch, squash, the rotation of the tip and the classic solver do nothing in these chains.

## 4. Bones for other models

A target of an IK chain is a bone of the model, and a `.mimodel` has none for that. `ik_bones` in the config of a model is the
list of the limbs of section 2 that get what they lack, with the names of the player models:

| Bone | Place |
|---|---|
| `<limb>_end` | The end of the half that moves: `end_offset` of the `.mimodel`, or the end of the geometry |
| `controller_<limb>` | At the end, at the root of the model |
| `pole_<limb>` | Away from the joint to the side it folds to, child of the controller |

They are made when the model is loaded (`ModelManager.readModel`), never in the file. Taking a limb out of the list removes them,
and the keyframes on them have no effect until it is back.

It is a list because a model with a face has many more joints than limbs: the eyelids, the lips, the hair and the fingers bend too. The
toggle in the section of the bends (`UIModelIKBones`) checks the arms and the legs, known by their name (`IKBones.isArmOrLeg`), and shows
the rest to choose from.

## 5. What was checked without the game

With temporary fixtures, not kept:

- 200,000 random joints (limits, inversion, frames, ends out of line): never farther from the goal than the best angle of a search by more than 0.0001 px, always within the limits.
- The four player models, 20,000 poses each, through `ModelIKApplier`: the end reaches the controller within 0.001 px (Steve) and the elbow points to the pole. About 8 microseconds for a limb.
- 187 `.mimodel` files, 450 limbs with bones made by `ik_bones`: 0.002 px at worst, and no bone that was there moved.

## 6. Left

- [ ] In game: a hand and a foot with the preset `ik_bends`, with and without shaders; worn armor and held items.
- [ ] In game: `ik_bones` in a `.mimodel`, and the debug lines through the elbow.
- Not in this series: the IK of an imported Mine-imator project is still baked, since its target can be another object of the scene.
