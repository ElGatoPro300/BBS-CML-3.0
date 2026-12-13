# How to use the Texture Overlay and Texture Transition modifiers

> Operator guide. Design, phases and findings: [texture-modifiers-blueprint.md](texture-modifiers-blueprint.md).

Both are modifiers of the **Overlay** category: they live in the stack of a **film replay** or of an **animation state**. The texture track of a form is a plain track (one image held up to the next key); everything that mixes or animates textures is done here.

## Texture Overlay: a layer

1. Add **Texture Overlay** to a replay or an animation state.
2. Unfold its tracks: there is one per texture of the form and of each body part, and one per material of a model with materials.
3. Key an image on the tracks you want. A track with no key, or before its first key, or with an empty key, lets what is below through.

| Control | What it does |
|---|---|
| **Envelope** | Opacity of the layer. |
| **Hide underlying textures** (off by default) | Off: transparent texels show the textures below. On: the image takes their place, transparency included; with the envelope under 1 they fade out gradually. |
| **Scope** | *Form* reaches the form and its body parts; *Limbs* only the ticked ones. |

**Order.** The stack is walked top first and each layer is laid over what the ones before it made. A transition under an opaque layer keeps playing; it shows where the layer lets it.

## Texture Transition: a layer that moves between its keys

The same tracks and controls. The **segment between two keys of a track** is the transition: move the keys to change its length, and the interpolation of the first key shapes it. Inside a segment, a key with no image counts as transparent, so a texture can appear or vanish.

| Parameter | What it does |
|---|---|
| **Transition** | Off, Color (default), Pixel Dissolve or Dissipation. Between two keys of this parameter one way fades into the other. |
| **Pixel block** | Side of the blocks. Each form also has a **Pixel block** track of its own, for textures of other resolutions. |
| **Reverse order** | The blocks change in the opposite order. |
| **Flash**, its color | A flash on the blocks that are changing. |
| **Flash emits light**, **Emission strength**, **PBR Format** | The same glow written to the PBR maps. |
| **Replace with next texture** | Dissipation turns each block into the next image instead of removing it. Without it the form stays gone until a later segment. |
| **Edge hardness** | From a soft edge to a pixel-hard one. |

**Transition** and **PBR Format** hold: their first key gets a constant interpolation, and a later key takes the one of the key before it. Give a key another interpolation to blend into the next choice.

Every parameter can be keyed and is a Variables target; a rule on **Time** moves the tick the modifier reads its own keys at.

### One wave over the whole form (Dissipation)

The form and its body parts share **one origin and one reach**, so the wave crosses them as one and ends with the segment. Align the keys of the tracks for a uniform wave, or shift them to make a part go earlier or later.

- **Origin from: Numbers.** X, Y, Z from 0 to 1 across the box of the owner's model at rest, Y up; -2 to 3 start outside it. The **Scatter Origin** button opens the 3D picker.
- **Origin from: Replay.** The wave starts at the feet of another replay of the film, read from its movement keys. Between two keys of **Origin replay** it goes from one to the other. Without a film or that replay the numbers are used.
- **Layout of the body parts.** Rest pose by default. **Capture pose here** keys a *Pose snapshot*: the body parts are placed as the film has them at that tick, and so are the bones of the models of cubes, BOBJ, scenes and mobs (a raised arm is crossed where it is raised), until the next key. **Back to rest pose** keys the return.

Model, mob, billboard and extruded forms take part. Other forms dissolve over their own image.

### Copies

A modifier **above** an Array or a Trail runs at the time of each copy. One **below** runs at the present unless **later modifiers use the copy's time** is on. A modifier that is added after the Array or the Trail goes below it: move it above for each copy to have its own time.

## Example

Two Transitions: the lower one a Color blend between a red and a blue skin, the upper one a Dissipation to an empty key with **Hide underlying textures** off. Where the wave of the upper one has made holes, the lower blend shows as it is at that tick.

## Limits

| Limit | What happens |
|---|---|
| Hosts | Replay and animation state only; the form editor and live forms have no keys to read. |
| Old tweens | Films that had tween settings on the texture track load without them. |
| Pose snapshot, origin from a replay | Films only; animation states use the rest layout and the origin numbers. |
| Pose snapshot | Poses the bones of models of cubes, of BOBJ and of scenes (glTF, FBX): each texel is moved by the bones that skin it, as the mesh is, and a mesh that hangs from a node goes with it. Mobs follow the pose of their parts (head, arms, legs...) as the form has them at the key; the faces are tied to the part that draws them, one part a face. Morph targets are not counted. The pivot of a bone is taken as at rest, and the bone offset of a BOBJ is not counted. An edit that does not notify the film is not looked at again. |
| Mobs | Only the main skin texture changes; the other layers (wool, clothing, eyes) stay as the data of the mob says, drawn over it. A mob with a texture of its own (set on the form or its texture track) hides them, as it always did. The wave uses the pose of a new entity and needs a world. Body parts on a mob bone sit at its origin in the rest layout. |
| Billboard, extruded | The flat quad at rest (no camera facing, curve or thickness); its shape comes from the first image of the track. |
| Video, label and other forms | Dissolve over their own image. Framebuffer contents do not take part. |
| 3D picker | Shows the owner model only. |
| Replay origin | Feet of the replay; anchors and movement modifiers are not seen. From far away the wave arrives late in the segment. |
| Textures that cannot be mixed (missing file, video) | The topmost layer from half opacity up is shown whole. |
| Animated textures | The frame shown now is mixed; `.mcmeta` frame interpolation is not read. |
| Replay origin and copies | The copies of an Array aim the wave as the original does: their own offset and turn are not counted. |
| Cost | Textures are made on the CPU: it grows with layers, texture size, body parts and copies that are at different times. A replay origin that moves makes new waves. |
