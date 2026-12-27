# Mine-imator lights through IRL CAL

Status: approved. The phases that are done have a ✅.

It touches two repositories: BBS CML 3.0 (this one) and IRL CAL (`../IRL-CAL`).

## 1. Problem

- The lights of a Mine-imator project become a `LightForm` (MI7): a level and a radius. They lose their color, cone and shadows, and reach 24 blocks at most.
- IRL CAL has point lights and spotlights with all of that, as forms of its own (`irlite:point_light`, `irlite:spotlight`). BBS cannot name them: it does not depend on the addon.
- IRL CAL still has three mixins into BBS. The rest of its connection is already the addon API.

## 2. What was found

### 2.1 Mixins of IRL CAL

| Mixin | What it takes from BBS | Versions |
|---|---|---|
| `ModelBlockLookAccess` | `ModelBlockEntityRenderer.applyLookingAnimation`, private | All |
| `StructureSizeAccess` | `StructureFormRenderer.surfaceBounds`, private | All |
| `ClassicShadowDepthMixin` | The end of `ImmediateDraw.applyDepthStencil` | 26.2, 26.3, 26.4 |

`ImmediateDraw` has no `applyDepthStencil` on the 26.4 branch, and the mixin has `require = 0` there: **it does nothing on 26.4, without a warning**. Whether the shadows are wrong there has to be seen in game.

The mixins into Iris and Minecraft are not about BBS and stay.

### 2.2 The two lights, from their shaders

`d` is the distance and `R` the range.

| | Mine-imator | IRL CAL |
|---|---|---|
| Point, fade `f` | `1 - sat((d - R(1-f)) / (R f))` | `(1 - (d/R)^4)^2` |
| Spot, fade `f` | `1 - smoothstep(R(1-f), R, d)` | The same as its point |
| Cone | `1 - smoothstep(s, 1, r)`, `r` = tangent of the angle / tangent of the edge | Linear in the cosine, from the inner to the outer angle |
| Surface | Color × strength × `N·L` | Color × intensity × `N·L` × 5, then the tone mapping of the pack |
| Color | Linear, as it is | Linear, as it is |

With the usual fade of 0.5 the two curves are close (0.50 and 0.47 at three quarters of the range). With a fade of 1 they are not (0.50 and 0.88 at half of it), **and the 8 lights of `bobicraft end` have a fade of 0.99 or 1**. So the curve is worth a setting.

Two of those lights reach 81 and 64.3 blocks. The radius of a point light of IRL CAL ends at 64.

## 3. Design

### 3.1 API of BBS

| Class | Side | Use |
|---|---|---|
| `api/film/ImportedLight` | common, pure Java | What a light of another program is at a moment: kind, color, strength, range, fade, angle and softness of the cone, size, shadows, volume, gobo |
| `api/film/ImportedLightForm` | common | A form made for a light, and its tracks: a property and how to get its value from an `ImportedLight`. Numbers and colors go from one keyframe to the next; the rest jumps |
| `api/film/ImportedLights` | common | `register(Provider)`. The last one registered that answers wins; with none, the `LightForm` of today |
| `api/client/render/ModelBlockApi` | client | `getDrawnTransform(block, tickDelta)`: as it is drawn, also when it looks at the camera |
| `api/client/render/FormBoundsApi` | client | `getStructure(form)`: its box, or `null` while it is not loaded |
| `api/client/events/ImmediateDrawEvents` | client, 26.2 and later | `DEPTH`: after BBS sets the depth of a draw |

`ImportedLights` knows nothing about Mine-imator, so another importer can use it.

### 3.2 The importer

`MineimatorLights` takes the lights out of `MineimatorProps`. It reads a node into an `ImportedLight` at every frame and records the tracks with `MineimatorRecording`, so the keyframes are fitted as the others. The gobo is copied like any texture of the project.

A spotlight of Mine-imator points along its Y axis, which is the Z axis of a form: IRL CAL points there too, so nothing is turned.

With IRL CAL a light is **only** the one of IRL CAL. Two would light twice.

### 3.3 IRL CAL

- `fade` in the point light and the spotlight: 0 is the curve of today, so old films do not change; from 0 to 1 it is the fade of Mine-imator.
- `soft_cone` in the spotlight: the edge of Mine-imator instead of the linear one. Off by default.
- They travel in `area.y` and `area.z` of the light, which are 0 in the ones that are not an area light. The size of the struct does not change.
- The radius of a point light goes up to 128.
- The formula changes in the surface, the outline and the volume, in the 8 patches. **Packs that are already patched have to be patched again**; until then they show the old curve.
- `ImportedLightForms` makes the two forms. The two accessor mixins go away; `ClassicShadowDepthMixin` goes with L5.

| Mine-imator | IRL CAL |
|---|---|
| Range / 16 | `radius` or `range` |
| Fade | `fade` |
| `LIGHT_SPOT_RADIUS` (whole angle) | `radius` of the spotlight, the same |
| Sharpness `s` | `inner_radius` = 2·atan(s·tan(angle / 2)) |
| Strength | `intensity` × 0.2, as IRL CAL lights a surface with 5 times it. Measured in game, see below |
| Color | Each channel squared, see below |
| `LIGHT_SIZE` / 16 | `bulb_size` |
| `LIGHT_VOLUME_STRENGTH` | `beam_strength`; 0 when the project has no light volumes |
| Gobo of a spotlight | `cookie` |

Left out: the specular strength of each light, the light groups, and the offset and repeat of a gobo.

## 4. Phases

One commit each. IRL CAL goes on a branch of its own until all its versions compile.

| Phase | Repository | Done when |
|---|---|---|
| ✅ **L1** | BBS | The API, in `docs/ADDONS.md`. It compiles |
| ✅ **L2** | IRL CAL | No mixin into BBS. It compiles for 1.21.1 against the new BBS |
| ✅ **L3** | IRL CAL | Fade and cone in the forms, the editor, the 8 patches and all the languages. Its checks pass |
| ✅ **L4** | BBS and IRL CAL | The lights of the 6 real projects are the ones of IRL CAL, with keyframes; without the addon nothing changes |
| **L5** | Both | The API in the branches of the other versions, with the depth event from 26.2 on, and IRL CAL compiles for the 9 |

The curves are checked with numbers, both formulas side by side. The brightness needs the game, with shaders, next to a render of Mine-imator.

Checked without the game, on 1.21.1:

- The fade and the cone, run on the GPU from the text of the 8 patches, against the formulas of Mine-imator: 0.0003 apart at worst. The usual curve is the same as before (0.0001).
- The library of lights of the 8 patches compiles on the GPU with no error that it did not have before. The whole packs were not compiled.
- The lights of the 6 real projects (8 points in `bobicraft end`, a spotlight in `Genesis`) and of a made one with everything animated: the numbers at every frame are the ones of the project within the tolerance of the keyframes, and the spotlight points at the same place within 0.5 degrees. Without IRL CAL they are the same `LightForm` as before.

Checked in game with Complementary Reimagined (1.21.1, at night, a floor of end stone):

- **Strength.** A white point light 3 blocks over the floor gives it 0.9 of the light of the formula of Mine-imator at strength 0.5, 0.95 at 1 and 0.7 at 2, where the tone mapping of the pack holds it back. So the 0.2 stays.
- **Color.** The pack adds a light to the one that is there before it makes both linear, so colors were washed out: `#FF8CE2` was nearly white. With each channel squared the floor is 9 levels of 255 from the formula on average (13 before), and most of that is the same in the three channels. The picker of an imported light shows the deeper color.
- **`bobicraft end`.** The floor is on average (210, 202, 203) at frame 2 and (198, 168, 191) at frame 102. By the formula, with the exposure, gamma and color correction of its camera, Mine-imator gives (215, 190, 174) and (225, 146, 181), and burns more of it.

Not checked: the other packs, a real render of Mine-imator, the beams, and which way up a gobo is.

## 5. Risks

- **An IRL CAL without the mixins needs the BBS that has the API.** With an older one it would fail when it draws, so its `fabric.mod.json` has to refuse it by version. That needs a new version number of BBS.
- A film imported with IRL CAL needs it to be opened, as any film with its lights.
- Lights of IRL CAL are only seen with shaders on and a patched pack.
- The brightness depends on the pack: one constant cannot be exact in all of them.
- Patches change by hand in 8 files. The formula is the same text in all of them, so a check can compare it.

## 6. Decisions

1. **The number of the version.** BBS 3.1, and IRL CAL asks for 3.1 or later.
2. **The other versions of Minecraft.** Everything on 1.21.1 first (L1 to L4), seen in game, and then L5.
