# Outline (Geometry) on the OBJ meshes of cubic models — blueprint

> **Status:** **Plan only (November 2026). Nothing of this is implemented.** One phase per request: implement a phase, stop, wait for the author to test and commit; each phase is marked ✅ here when it lands.
> Related: [outline-geometry-all-forms-blueprint.md](outline-geometry-all-forms-blueprint.md) (BOBJ hull OB1/OB1b, recorded hulls of blocks, items and structures), [framebuffer-pbr-blueprint.md](framebuffer-pbr-blueprint.md) (FP13 to FP18: the outline and the PBR inside a framebuffer form), [color-modifiers-blueprint.md](color-modifiers-blueprint.md).

## 1. Problem

A cubic model can carry meshes next to its cubes: the OBJ files of the model (a "composite" model, `CubicModelLoader` puts each OBJ object in a group as a `ModelMesh`, with its material and its shape keys). The Geometry outline has **no shell for those meshes**:

- `OutlineShellBuilder#build` skips every group without cubes and, in the others, builds the shell of `group.cubes` only.
- `OutlineGeometryRenderer.ShellRenderer#renderGroup` skips every group without cubes too.

So an OBJ part has no Geometry outline at all, in the world, with a shader pack, inside a framebuffer form, as a body part, with or without color modifiers. Nothing the model form got since (gradient and rainbow over the model, Faces, textures, halo, bloom with a pack, luminous base, glint over the outline, translucency, framebuffer emission FP13 to FP16) reaches it.

What already works for those meshes (read in the code, November 2026): the silhouette and the picking (`CubicCubeRenderer#renderGroup` draws the meshes in every path, the stencil one included, so `OutlineGroupShells#premask` and `OutlineBodyMask` see them), body parts (same path), the bounds of the color masks (`ModelColorBounds` reads the vertices of the meshes), the color effects and the PBR of the body (FP18: the CPU path now has the hooks of a framebuffer form).

## 2. What exists to reuse

| Piece | What it does | Use here |
|---|---|---|
| `OutlineRecordedHull` | The hull of a mesh that does not move (block, item, structure): `OutlineWeld` + `OutlineBobjMiter` + `OutlineHullLayout`, any width from one rest pose | The model of the new hull: an OBJ mesh is a static triangle mesh in the space of its group |
| `OutlineBobjHull` | The hull of a skinned mesh, posed again when the pose changes, one VAO per width (`MAX_WIDTHS`), sides per vertex from the dominant axis of the rest normal, images per bone | The way to follow shape keys (pose again when they change), the sides of the Faces mode, the cut by the texture |
| `OutlineLayerPaint#drawLayer` with `meshed = true` | Every pass of a layer on a mesh: color, depth, glow, redraws of the color effects (`FIRST`, `PAINT`, `GLOW`, `PLAIN`), gradient vertices, Faces by vertex colors, emission inside a buffer (FP14 to FP16) | Unchanged: the new hull is one more `ShellDraw` |
| `ModelVAO` (`useFaceColors`, `useVertexUv`, `useVertexColors`, positions) | The geometry the shells of cubes are drawn with | The VAO of each width of the mesh hull |
| `OutlineShellSet` | The shells of a model by width and filters, owned by the instance | Holds the mesh hulls next to the cube shells, or a sibling set |
| `glowSilhouette` / `bindImage` with `hull = true` (FP16) | The cut of the color and of the glow to the texels of the image for a hull that its geometry does not cut | The image of the material of each mesh, not the texture of the form |

## 3. The idea

Each `ModelMesh` of a group gets a hull built like `OutlineRecordedHull` (rest pose = the base data of the mesh, in the space of the mesh: `origin` and `rotate` as `CubicCubeRenderer#renderMesh` applies them), drawn per group by the `ShellRenderer` with the same `OutlineLayerPaint` as a BOBJ hull (`meshed = true`). Shape keys move the vertices: the hull is posed again when the values of the shape keys change (a snapshot of the values, like the pose counter of the BOBJ hull). A group with cubes and meshes draws both, in the order of their size.

## 4. Proposals to confirm (P-OM)

| # | Proposal | Default |
|---|---|---|
| P-OM1 | Exact hull (miter of `OutlineBobjMiter`, welded vertices, rim on open edges), as BOBJ and recorded meshes | Yes |
| P-OM2 | The hull follows the shape keys, posed again when their values change (cost: one pass over the vertices per change and width) | Yes |
| P-OM3 | The filters made for cubes ("min block", "omit inner faces") do not apply to meshes; "Walls on flat parts" governs the walls of open edges, as for BOBJ | Yes |
| P-OM4 | The cut by the texture uses the image of the material of each mesh (its default texture, or the one the form or the Material modifier gives it) | Yes |
| P-OM5 | Faces mode: the side of each vertex from the dominant axis of its rest normal, as BOBJ | Yes |
| P-OM6 | The gradient and the rainbow over the model are measured in the bounds of the whole model, meshes included (`ModelColorBounds` already does) | Yes |
| P-OM7 | Scope Limb reaches the meshes of the group of that limb; scope Form reaches all | Yes |

## 5. Phases

| Phase | Priority | What | To test in game |
|---|---|---|---|
| **OM0** | High | **Reading spike (docs only).** Confirm on a real composite: the data of `ModelMesh` (positions, normals, UV per triangle, `origin`, `rotate`), how shape keys deform it (`CubicCubeRenderer#renderMesh`), whether `OutlineHullLayout` takes it as it is, the cost of the weld on the largest OBJ at hand, and where the textures of the materials are bound (`CubicTextureRenderer`). Write the findings here. | — |
| **OM1** | High | **The hull of a mesh.** `OutlineMeshHull` (static, like `OutlineRecordedHull`), one per `ModelMesh`, VAOs per width (rounded as the other sets, oldest dropped), owned by the `ModelInstance` and deleted with it; posed again when the snapshot of the shape keys changes (P-OM2). No drawing yet. | — |
| **OM2** | High | **Drawing: solid color.** `ShellRenderer#renderGroup` stops skipping groups without cubes; each mesh of the group is drawn with `OutlineLayerPaint#drawLayer(meshed = true)` with its mesh transform; `volumeOf` counts the bounds of the meshes for the order; color pass and depth pass; scopes (P-OM7); opacity per limb. World without a pack. | A composite with an outline on an OBJ part and on a cube part: both outlined, the OBJ part follows its shape keys, Limb and Form scopes |
| **OM3** | High | **Color modes and textures.** Rainbow (one color and over the model), gradient (vertex positions of the hull, gradient texture by UV), Faces (P-OM5), texture modes (Replace, Multiply, Add, Screen, Mix) and the cut by the alpha of the material image (P-OM4): `bindImage`, `glowSilhouette` and the halo capture with the image of the mesh. | Every mode on an OBJ part, a material with transparent texels |
| **OM4** | High | **Glow, halo and bloom.** The halo (capture with the own program for layers that vary), negative glow, luminous base; with a shader pack: the pack program route (`usesPackProgram`, `PackBodyMask`, `PackEmission` boost) as the cube shells get it. | Luminous and glowing outlines on an OBJ part, with and without a pack, every color mode |
| **OM5** | High | **Color modifiers of the form.** The redraws `FIRST` (tint, paint, grade: the shells through the program of the effect, gradient in vertices), `PAINT` (luminous paint and glow of the form over the outline) on the mesh hull, with and without a pack. | A composite with a tint, a paint, a grade and a glow, and an outline on its OBJ part |
| **OM6** | Medium | **Framebuffer form.** Everything of FP13 to FP16 on the mesh hull inside a buffer: own emission of layers that vary (scoped per draw), `OutlineEmission` of `model.fsh` for the `FIRST` redraw, the flat redraw of solid layers, the cut of the glow by the silhouette of the material image; the CPU path of a model with shape keys (FP18). | The same composite inside a framebuffer form with a pack: bloom in the colors of the outline, nothing outside the visible texels |
| **OM7** | Medium | **Glint, translucency, body parts, soft queue.** Glint over the mesh hull (`Redraw.PLAIN`, mask by the material image), translucent forms (soft queue, `ModelFormSoftDraw`), premask of the group and body parts, UI previews; the outline must not show in the picking pass. | Glint on an OBJ part with an outline; a translucent composite; a composite as a body part of another form |
| **OM8** | Low | **Closure.** Performance on large OBJ meshes (weld and push per width and per change of shape keys), limits written down, the coverage table of the outline blueprint updated. | — |

## 6. Risks and open questions

1. **Size.** OBJ parts can be large; the weld is linear but a hull per width and per change of shape keys costs a pass over every vertex. Animated shape keys plus an animated width would rebuild every frame: measure in OM0, consider a cap.
2. **Two-sided sheets.** OBJ exports often have thin double-sided sheets (cloth, leaves): the miter of two opposite sheets cancels (limit 2 of the BOBJ hull). Same handling as BOBJ.
3. **Mixed groups.** A group with cubes and meshes gets two kinds of shells: their order and the depth between them follow the size, as the cubes do among themselves.
4. **Materials.** The image that cuts the hull of a mesh is the one of its material, possibly a PBR variant (FP18): the silhouette must be taken from the link of the texture, not from the variant.
5. **Classes near their limit.** `OutlineGeometryRenderer` (about 800 lines) must not grow: the drawing of mesh hulls goes in a class of its own, as `renderBobj` could have.

## 7. Phase log

(Empty: no phase implemented yet.)
