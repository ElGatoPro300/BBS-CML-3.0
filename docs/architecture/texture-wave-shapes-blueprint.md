# Wave shapes of Texture Transition — blueprint

> **Status:** **Design signed off in conversation (2026-12-05). F1 to F3 implemented (✅ in section 5), the in-game checklist of section 6 pending; F4 needs its own design.** One phase per request. Written from a read of the code; nothing run in game.
> Related: [texture-modifiers-blueprint.md](texture-modifiers-blueprint.md) (the Texture Transition modifier, the owner box of D-X7 and the pose snapshots).

## 1. Problem

The wave of a dissipation measures the way from its origin in the box of the owner **normalized to 1 × 1 × 1** (`TextureWaveSpaces#boxOf`). A box is usually taller than it is wide, so what is round in that space is an ellipsoid on the model.

## 2. Idea

A keyed **wave shape** on the modifier:

| Shape | Distance from the origin |
|---|---|
| **Sphere** (default) | The same to every side, in heights of the box |
| **Ellipse** | As before: in shares of the box, each axis its own |
| **Square** | The largest of the three axis offsets, in heights of the box (a cube) |

## 3. Decisions (signed off)

| # | Decision |
|---|---|
| D-W1 | **Square is a cube**: it bounds the depth too, as the sphere does. |
| D-W2 | **No migration**: every transition becomes a sphere. The modifier has not been in a public release. |
| D-W3 | **The shape is held** from key to key, with no morph from one into another: a morph would find a new wave on every step. |
| D-W4 | **Custom texture** (F4) is designed apart. Open: the image as a silhouette that grows with the wave, or as a gray map of the order in which texels change. |

## 4. Design

- `TextureWaveShape` (pure domain) gives the distance from the offsets in box coordinates and two ratios of the box: width over height and depth over height. The ellipse ignores them.
- The origin numbers stay in box coordinates, so the picker and the replay origin do not change.
- The wave still ends at the farthest face: the **reach** has to be found with the same shape and ratios as the texels (F2), or the waves would not end together.
- The plane of an image (a form with no surface) takes the ratios of the image (F2).
- Pixel dissolve has no wave: the row of the shape is dimmed there (F3).

## 5. Phases

| Phase | Scope | Done when |
|---|---|---|
| **F1** ✅ | `TextureWaveShape` with the three distances; `TextureTweenMask` measures through it, still always as an ellipse, so nothing changes yet. | A plain Java check of the distances; the build passes. |
| **F2** ✅ | The ratios of the box in `TextureSurface` and for the plane of an image; the shape in `TextureTweenStyle`; reach and wave cache keys by shape. | A sphere and a cube are not stretched on a tall model, billboards, mobs and body parts included, and end with the transition. Until F3 every transition is a sphere. |
| **F3** ✅ | The keyed parameter (held), the inspector, the Variables target, strings in the 22 languages. | The shape is chosen and keyed in a film. |
| **F4** | Custom texture, after its design. | — |

## 6. In-game checklist (after F3)

- A tall model, a wide model (a quadruped) and a billboard: the sphere looks round, the square square, the ellipse as before.
- The wave reaches the whole form just as the transition ends, with the origin at the center and outside the box.
- Body parts and a mob part stay in one wave.
- Origin taken from a replay.
- With and without a shader pack.
