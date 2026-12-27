# Outline (Geometry) on the OBJ meshes of cubic models — blueprint

> **Status:** **Plan approved by the author (November 2026, P-OM1 to P-OM7 accepted). OM0 ✅ (reading, docs only), OM1 ✅ (compiled), OM2 ✅ (compiled; to be tested on a composite by the user who reported it), OM3 ✅ (compiled, same), OM4 ✅ (reviewed, no change needed), OM5 ✅ (compiled), OM6 ✅ (reviewed, no change needed), OM7 ✅ (compiled), OM8 ✅ (closure). **The series is closed**; what is left is the test on a real composite.** One phase per request: implement a phase, stop, wait for the author to test and commit; each phase is marked ✅ here when it lands.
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
| **OM0** ✅ | High | **Reading spike (docs only).** Confirm on a real composite: the data of `ModelMesh` (positions, normals, UV per triangle, `origin`, `rotate`), how shape keys deform it (`CubicCubeRenderer#renderMesh`), whether `OutlineHullLayout` takes it as it is, the cost of the weld on the largest OBJ at hand, and where the textures of the materials are bound (`CubicTextureRenderer`). Write the findings here. | — |
| **OM1** ✅ | High | **The hull of a mesh.** `OutlineMeshHull` (static, like `OutlineRecordedHull`), one per `ModelMesh`, VAOs per width (rounded as the other sets, oldest dropped), owned by the `ModelInstance` and deleted with it; posed again when the snapshot of the shape keys changes (P-OM2). No drawing yet. | — |
| **OM2** ✅ | High | **Drawing: solid color.** `ShellRenderer#renderGroup` stops skipping groups without cubes; each mesh of the group is drawn with `OutlineLayerPaint#drawLayer(meshed = true)` with its mesh transform; `volumeOf` counts the bounds of the meshes for the order; color pass and depth pass; scopes (P-OM7); opacity per limb. World without a pack. | A composite with an outline on an OBJ part and on a cube part: both outlined, the OBJ part follows its shape keys, Limb and Form scopes |
| **OM3** ✅ | High | **Color modes and textures.** Rainbow (one color and over the model), gradient (vertex positions of the hull, gradient texture by UV), Faces (P-OM5), texture modes (Replace, Multiply, Add, Screen, Mix) and the cut by the alpha of the material image (P-OM4): `bindImage`, `glowSilhouette` and the halo capture with the image of the mesh. | Every mode on an OBJ part, a material with transparent texels |
| **OM4** ✅ | High | **Glow, halo and bloom.** The halo (capture with the own program for layers that vary), negative glow, luminous base; with a shader pack: the pack program route (`usesPackProgram`, `PackBodyMask`, `PackEmission` boost) as the cube shells get it. | Luminous and glowing outlines on an OBJ part, with and without a pack, every color mode |
| **OM5** ✅ | High | **Color modifiers of the form.** The redraws `FIRST` (tint, paint, grade: the shells through the program of the effect, gradient in vertices), `PAINT` (luminous paint and glow of the form over the outline) on the mesh hull, with and without a pack. | A composite with a tint, a paint, a grade and a glow, and an outline on its OBJ part |
| **OM6** ✅ | Medium | **Framebuffer form.** Everything of FP13 to FP16 on the mesh hull inside a buffer: own emission of layers that vary (scoped per draw), `OutlineEmission` of `model.fsh` for the `FIRST` redraw, the flat redraw of solid layers, the cut of the glow by the silhouette of the material image; the CPU path of a model with shape keys (FP18). | The same composite inside a framebuffer form with a pack: bloom in the colors of the outline, nothing outside the visible texels |
| **OM7** ✅ | Medium | **Glint, translucency, body parts, soft queue.** Glint over the mesh hull (`Redraw.PLAIN`, mask by the material image), translucent forms (soft queue, `ModelFormSoftDraw`), premask of the group and body parts, UI previews; the outline must not show in the picking pass. | Glint on an OBJ part with an outline; a translucent composite; a composite as a body part of another form |
| **OM8** ✅ | Low | **Closure.** Performance on large OBJ meshes (weld and push per width and per change of shape keys), limits written down, the coverage table of the outline blueprint updated. | — |

## 6. Risks and open questions

1. **Size.** OBJ parts can be large; the weld is linear but a hull per width and per change of shape keys costs a pass over every vertex. Animated shape keys plus an animated width would rebuild every frame: measure in OM0, consider a cap.
2. **Two-sided sheets.** OBJ exports often have thin double-sided sheets (cloth, leaves): the miter of two opposite sheets cancels (limit 2 of the BOBJ hull). Same handling as BOBJ.
3. **Mixed groups.** A group with cubes and meshes gets two kinds of shells: their order and the depth between them follow the size, as the cubes do among themselves.
4. **Materials.** The image that cuts the hull of a mesh is the one of its material, possibly a PBR variant (FP18): the silhouette must be taken from the link of the texture, not from the variant.
5. **Classes near their limit.** `OutlineGeometryRenderer` (about 800 lines) must not grow: the drawing of mesh hulls goes in a class of its own, as `renderBobj` could have.

## 7. Phase log

### OM0 ✅: what the code says (read, no composite model was at hand)

No OBJ file was found in `run/` or in the resources, so nothing was measured in game: everything below is read in the code. The first phase that draws (OM2) must be tested on a real composite by the user who reported it.

**The data of a mesh.** `CubicModelLoader#tryLoadingOBJMeshes` reads the first `.obj` next to the model (with its `.mtl`), and the `.obj` files of `shapes/` as shape keys merged by object name. Each OBJ object becomes a `MeshesOBJ` keyed by its name: it joins the group of the `.bbs.json` with that name (a composite part hangs from a bone) or becomes a new top group. Each material of the object is one `ModelMesh`. `ModelData#fill` keeps a **triangle soup**: three entries per triangle, no indices, positions times 16 (model pixels, in the space of the model like the cubes, not relative to the group pivot), the normals of the OBJ per vertex (smooth or split at hard edges), UV times the texture size of the model (1 for a model with no `.bbs.json`, so UV in 0..1 there). `origin` and `rotate` of a `ModelMesh` stay at zero for an OBJ (they come only from a `.bbs.json` mesh); `CubicCubeRenderer#renderMesh` applies them around the origin. `ModelColorBounds` already grows the bounds with the vertices of the meshes (plus `origin`), which is what P-OM6 needs.

**Shape keys.** A shape key is a whole copy of the mesh (`ModelData` with the same counts; one with other counts is declined at load). `CubicCubeRenderer#renderMesh` moves positions, normals and UV of each vertex by `lerp(base, key, value) - base` for every key in `ShapeKeys#shapeKeys` (name to value). Any shape key, even at value 0, keeps the whole model off the VAOs (`ModelInstance#setup`). For the hull (P-OM2): the snapshot of the posed positions is the map of values; the hull is posed again when it changes, with the same sum, and the UV moved too (the cut by the texture follows them).

**Materials split the groups (important for every later phase).** `CubicMaterialLoader#finish` takes every mesh with a material out of its group and puts it in a **child group per material**, `<group>/material_<n>` (plus `_` when taken), with `materialOwners` child to owner and `materialNames` child to material. So:
- the meshes of an OBJ part are in groups with **no cubes**, which is exactly what `OutlineShellBuilder#build` and `ShellRenderer#renderGroup` skip; a mesh with no material stays in its group, maybe next to cubes (a mixed group, risk 3);
- the texture of each material group is in `ModelInstance#materialTextures` (child id to link; a solid white texture is generated for a material with no image), bound per group by `CubicTextureRenderer`; a texture the form gives a bone reaches its material children through `BoneTextures#resolve(..., materialOwners)`. The cut of P-OM4 takes the image the body draws that group with: the texture of the form for that bone if any, else the default of the material;
- **Limb scope (P-OM7):** the limbs of a modifier are the bone ids the user picked (`LimbReach`), and the children of a material are other ids. `OutlineGeometryTable#layersOf(limb)` with the id of a child would miss a Limb layer put on its owner. OM2 resolves the limb of a material group through `materialOwners` (as `ModelInstance#getPickingBone` does for picking) and asks for the layers of the owner.

**The hull input.** `OutlineHullLayout(positions, normals, texCoords, bones, weights)` takes flat arrays of a triangle soup, welds by position (`OutlineWeld`, a `long` per vertex, made for structures of hundreds of thousands of vertices), pushes by the miter of `OutlineBobjMiter`, and adds copies and walls for open edges; `OutlineRecordedHull` is that with no bones. A `ModelMesh` maps to it directly: positions and normals from `baseData` (after `origin`/`rotate`), UV divided by the texture size of the model. So `OutlineMeshHull` (OM1) is `OutlineRecordedHull` with a `pose(positions)` for shape keys (`OutlineHullLayout#pose`, as the BOBJ hull uses) and one VAO per width kept like `OutlineBobjHull#shell`. One hull per material group (its meshes concatenated) rather than per mesh keeps the draws to one per group and layer, as for the shells of cubes.

**The two draw paths.** With VAOs (`CubicVAOBuilderRenderer`), the meshes of a group are one more piece of the VAO of the group after its cubes; on the CPU they are written after the cubes of the group. The silhouette, the picking pass and the body mask draw them in both paths. The walk of the shells (`CubicRenderer#processRenderModel` with `ShellRenderer`) visits every group whatever the path, so the mesh hull goes there and needs nothing of the body path.

**Cost.** Not measured (no model). The weld and the miter are linear and run once per hull; a width costs one pass over the vertices, a change of shape keys one more per width kept. Animated shape keys and an animated width together rebuild every frame (risk 1): OM1 keeps the cap of widths of the BOBJ hull and OM8 measures it.

**Changes to the plan.** OM1 builds one hull per material group, with the owner kept for the scope; OM2 resolves the layers of a material group through `materialOwners` and binds for the cut the image of that group; nothing else changes.

### OM1 ✅: the hull of the meshes of a group (compiled; nothing draws it yet, so there is nothing to see in game)

**What was built.**
- `OutlineMeshHull` (outline/geometry): the hull of all the meshes of one group (one material group of an OBJ part, see OM0), made with `OutlineHullLayout` with no bones, as `OutlineRecordedHull`. The vertices are taken as the VAO of the group has them: each vertex divided by 16 and turned by the `origin` and `rotate` of its mesh (`CubicCubeRenderer#moveToPivot`, `rotate`, `moveBackFromPivot`), the normals by the same turn, the UV divided by the texture size of the model. `OutlineHullLayout` welds them, so the hard edges of an OBJ do not split the hull.
- **Shape keys (P-OM2).** What each key adds to every position and normal at full value is kept per key (zero for the meshes that do not have it). `pose(ShapeKeys)` sums them with the values of the form (only the keys the meshes have and that are not 0), and when that set of values differs from the one of the last pose, poses the layout again (`OutlineHullLayout#pose`, `light` with the smoothed normals) and counts a new pose; every width is pushed again the next time it is asked for.
- `shell(width)`: one VAO per width in model pixels (rounded to a sixty-fourth, at most six kept, the oldest deleted), pushed by `width / 16` blocks, with its positions kept on the VAO (`ModelVAO#setPositions`) for the gradient, the sides of its vertices (`OutlineFaceSelection#sidesOf`, P-OM5) and two pieces: the hull without walls (`firstWall()` vertices) and the walls of the open edges.
- `ModelInstance#getMeshHull(group)` makes the hull of a group on the first request (`null` for a group with no mesh, kept so it is not tried again) and `delete` deletes them with the instance.

**Limits.** (1) A shape key that moves the UV moves the texture of the body but not the UV of the hull (the cut by the texture, OM3, follows the rest UV). (2) Not drawn yet (OM2).

### OM2 ✅: the hulls are drawn (compiled; test in game pending, on a composite)

**What was built.**
- **The walk.** `OutlineGeometryRenderer.ShellRenderer#renderGroup` no longer skips a group without cubes when it has meshes (`ModelInstance#getMeshHull`); its size for the order of the shells is the biggest of its cubes and the box around its meshes (`OutlineMeshHull#volume`). `drawGroup` draws, for each layer of the group, the shell of the cubes (as before) and then the hull of the meshes, through `OutlineLayerPaint#drawLayer` with `meshed = true` (the sides of the Faces mode come from the vertices, P-OM5) and the walls of the open edges only when the style asks for them. Every pass that walks the shells draws the hull: the color, the depth, the redraws of the effects and of the glow (OM3 to OM5 check each of them).
- `OutlineMeshShellDraw`: the draw of the hull at the width of the layer (front faces culled, the inner ones show, as the hull of a BOBJ mesh), with the colors of the sides or of the gradient on its vertices; the limb of a group (P-OM7: a material group takes the layers and the opacity of the bone it came from, through `materialOwners`); and the image the group is cut by (P-OM4: the texture the form gives the bone, else the one of the material when the form keeps the texture of the model, else the texture of the form).
- **One paint per image.** The hull is not cut to the texels by its geometry, so its paint (`OutlineLayerPaint` with `hull = true`) binds the image of its group; the walk keeps one paint per image, next to the one of the cubes.
- **Shape keys.** `ModelFormDrawPipeline` poses the hulls of the model with the shape keys of the form before it draws, when the form has a Geometry outline (`ModelInstance#poseMeshHulls`); a hull made later in the frame takes the same keys.

**Limits.** (1) The `ModelInstance` is shared by every form of a model: two forms of one composite with different shape key values pose the hulls twice a frame, and a shell drawn later from a queue (a soft form, after the frame) takes the pose of the form drawn last (OM7). (2) The cube shells of a mixed group (cubes and a mesh with no material) and its hull are ordered among the groups as one size. (3) Not seen in game (no composite at hand).

**To test in game (no shader pack):** a composite with a Geometry outline in Form scope, then in Limb scope on the bone an OBJ part hangs from: the OBJ part and the cubes are outlined, the outline of the OBJ part has no holes where its material is opaque and follows its shape keys; the walls option on a flat OBJ sheet.

### OM3 ✅: color modes and textures on the hull (compiled; test in game pending, on a composite)

**Reviewed: what the shared paint already gives the hull (no change).** The hull is painted by `OutlineLayerPaint` with the image of its group and `hull` on (OM2), so with the own program:
- **Solid and rainbow** (one color, or over the model): `OutlineGeometryPaint#apply` sets the color or the rainbow; the hue over the model is measured with `GroupToModel` on the positions of the hull, which are in the rest space of the model as the ones of the shells of cubes.
- **Gradient**: the row of `OutlineGradientPaint#row` in the bounds of the whole model (`ModelColorBounds` counts the meshes, P-OM6), grown by the width of the layer, on the positions of the hull.
- **Faces** (P-OM5): with `meshed` on, the sides go in the colors of the vertices (`ModelVAO#useFaceColors` with the sides of `OutlineMeshHull`), the plain mode of the program draws them.
- **Texture modes and the cut** (P-OM4): `bindImage` binds the image of the group (by its link, so a framebuffer form finds its `_s`), `OutlineGeometryPaint#texture` gives the mode and `TextureAlpha` (kept in the depth pass, so a transparent texel writes no depth either); the glow and the luminous base cut by its silhouette (`glowSilhouette` with `hull` on, FP16), the halo capture too. A material with no image gets a solid white texture at load, whose silhouette is empty: nothing is cut.
- Under a pack or with a color effect, the gradient goes by the colors of the vertices or by the gradient texture (`gradientVertices`, which keeps the silhouette bound for a hull that asks for the transparency): OM4 and OM5 check those draws.

**Fixed: the U of an OBJ past 1.** `outline_geometry.vsh` reads the side of a cube and whether a face is exact from the whole part of the U (`floor((u + 0.5) / 2)`, the texture U being what is left). The UV of an OBJ often go past 1 or below 0 (a texture that repeats): a U of 1.5 or more read as another side and shifted the texture by two, and from 15.5 the face was taken as exact (no cut, no color of the texture). `OutlineMeshHull#wrapU` moves the U of each triangle by a whole number so its smallest U is between 0 and 1: the textures of the mod repeat (no wrap is set, the default of OpenGL), so no texel changes, and the three vertices move together, so the image between them is the same. **Later** the program is told that the U is the one of a mesh (`PlainUv`), which is also right for a face that has more than one repetition, and `wrapU` is gone (section 4.5 of [outline-geometry-scene-meshes-blueprint.md](outline-geometry-scene-meshes-blueprint.md)).

**Limits.** (1) A triangle whose U spans more than 1.5 still crosses the code of a side (a texture repeated more than once and a half across one triangle). (2) The hull of a BOBJ mesh has the same reading of the U and was not changed (its UV come from Blender, usually between 0 and 1). (3) Not seen in game.

**To test in game (no shader pack):** on an OBJ part with an outline: rainbow (one color and over the model), gradient, Faces (each side another color), each texture mode, the cut of a material with transparent texels (the outline follows the holes, also of its glow and halo), an OBJ whose texture repeats (UV past 1).

### OM4 ✅: glow, halo and bloom, with and without a pack (reviewed in the code; no change was needed)

Every pass of the glow walks the shells with the same `ShellRenderer`, so since OM2 each of them draws the hull of the meshes too, with the paint of the image of its group (`hull` on):
- **Without a pack.** `OutlineGeometryRenderer#glow` collects the keys from the layers of every limb (`limbsOf` lists the groups of the model, the material groups included, and `drawOrder` of a material group goes through its owner, OM2) and redraws the shells with `Redraw.GLOW` through the program the color pass gives: the halo (the capture of `ModelGlowRenderer`, with the own capture program for a layer whose color varies over the model), the redraw at full brightness of a positive glow, the darkening of a negative one, and the luminous base. The redraw binds the silhouette of the image of the group (`glowSilhouette` with `hull` on, FP16), so the glow of an OBJ part is cut to its opaque texels like its color.
- **With a pack.** `OutlineGeometryRenderer#draw` picks the program of the pack (`usesPack` and `OutlineGroupShells#packReadsMask`) for every shell: the paint of the hull binds the silhouette of the image of its group as the image of the pack (`bindImage`, the branch of the pack), the gradient goes by the colors of the vertices of the hull (`gradientVertices` keeps the silhouette bound for a hull that asks for the transparency), the Faces mode by the colors of the sides, and the luminous layers get the emission boost of the pack (`PackEmission`, `OutlineGeometryRenderer#emissionOf`); `PackBodyMask` hides the hull where the body is. The hull carries inward normals (`OutlineHullLayout#inward`) and zero tangents, as the hull of a BOBJ mesh, which the pack already draws.
- **Inside a framebuffer form** (FP13 to FP16): checked in OM6.

**Limits.** (1) Not seen in game (no composite at hand). (2) The glint over the hull (`Redraw.PLAIN`) is drawn without the mask of the model for a cubic model, because the shells of cubes are cut by their geometry; the hull of a mesh is not, so the glint may show over the texels the material leaves transparent: OM7.

**To test in game:** on an OBJ part with an outline, without and with a pack (Complementary): a luminous outline, a positive glow with a halo, a negative glow, in solid, rainbow over the model, gradient and Faces; the halo and the bloom follow the holes of a material with transparent texels.

### OM5 ✅: the color modifiers of the form on the OBJ parts (compiled; test in game pending, on a composite)

**Reviewed: the redraws reach the hull (no change).** `OutlineGeometryRenderer#redraw` walks the shells with the program of the effect (`Redraw.FIRST` for the first draw of a form with a tint, a paint or a grade; `Redraw.PAINT` for its luminous paint and its glow over the outline), so since OM2 the hull of the meshes is redrawn too, with the paint of the image of its group: the program of the effect reads the color of the vertices, so the gradient goes by the colors of the vertices of the hull (or the gradient texture), the Faces mode by the colors of the sides, and the image bound is the silhouette of the material (a hull that asks for the transparency keeps it), which the program of the model discards by. Inside a framebuffer form the `FIRST` redraw writes the colors of a layer that varies as emission (`OutlineEmission`, FP15): checked in OM6.

**Fixed: the effects with Limb scope did not reach the OBJ parts (body and outline).** `ColorLimbDraw#run` splits the draw of the model by the effects of each group, and `ColorLimbAlpha#apply` writes the alpha of each group, both by the id of the group: a material group (`<bone>/material_<n>`, OM0) is not the bone a modifier names, so a tint, a paint, a grade, a glow or an alpha in Limb scope on the bone an OBJ part hangs from left the part (its body, and so its outline, which follows the draw of the body) without the effect. Both now take the instance of the model (the call sites in `ModelFormMeshPass`, `ModelFormShellPass` and `ModelFormWorldDraw` pass it) and look a group up by its owner (`materialOwners`); the alpha keeps the id of the group as the key of the originals it returns. A model with no material group is drawn as before.

**Limits.** (1) The glint in Limb scope (`GlintModelPass`, the visible groups of a Limb layer) and the Visual outline in Limb scope (`OutlineCaptureGroup`) look the groups up by their own id the same way: OM7 for the glint; the Visual outline is another modifier, noted here. (2) Not seen in game.

**To test in game (no pack, then with a pack):** a composite with a tint, a paint, a grade and a glow on the whole form, then each in Limb scope on the bone an OBJ part hangs from: the OBJ part and its outline take them (rainbow over the model, gradient and Faces keep their colors under the tint); a Color Alpha in Limb scope fades the OBJ part and its outline; a model with no OBJ part looks as before.

### OM6 ✅: inside a framebuffer form (reviewed in the code; no change was needed)

The hull of the meshes is painted by the same `OutlineLayerPaint` as the shells of cubes (with `hull` and `meshed` on, OM2) and drawn through `ModelVAORenderer#renderRange`, which calls `FramebufferEmission#onProgram` and `afterDraw` around it, so everything of the series FP13 to FP18 reaches it as it is:
- **Own colors as emission (FP13, FP14).** A luminous or glowing layer that varies over the model (gradient, rainbow over the model) asks for its emission in `OutlineGeometryPaint#apply`; the emission belongs to its draw alone (`emissionOff` after it, and for the depth pass and the plain draws), and `onProgram` takes the outline as an emitter only while the first attachment takes color.
- **Faces on a mesh (FP16).** The branch of the faces with `meshed` on asks for the emission of the colors of the vertices, which is the branch the hull takes.
- **Color effects of the form (FP15).** The `FIRST` redraw goes through the program of the model, whose `OutlineEmission` writes the color the hull is drawn with (`OutlineGeometryPaint#modelEmission`).
- **Solid layers.** The flat redraw of the luminous base and of the glow (`OutlineGeometryRenderer#glow`, `Redraw.GLOW`) walks the groups with meshes too, cut by the silhouette of the image of the group (`glowSilhouette` with `hull` on).
- **Pose and CPU path.** `ModelFormDrawPipeline` poses the hulls with the shape keys of the form before it draws, inside a buffer as outside; the hull has VAO of its own, so the CPU path of a model with shape keys (FP18, `FramebufferEmission#drawCpuMesh`) is only the one of its body.
- **Glint over the hull under a pack.** The additive blend of the glint is set right before the draw of the VAO (`GlintModelPass#beforeDraw` in `ModelVAO`), which covers the hull.

**Limits.** Not seen in game (no composite at hand).

**To test in game (shader pack):** a composite inside a framebuffer form with a luminous outline on its OBJ part in solid, gradient, rainbow over the model and Faces, with and without a glow, and with a tint: the bloom has the colors of the outline and stays on the opaque texels of the material.

### OM7 ✅: glint, translucency, body parts and previews (compiled; test in game pending, on a composite)

**Fixed: the glint over the hull covered the transparent texels of its material.** The walk of the glint over the shells (`Redraw.PLAIN`) runs with no mask and a white image in the slot of the mask for a cubic model (`OutlineGeometryRenderer#redraw`), because the shells of cubes are cut to their texels by their geometry. The hull of meshes is not (OM2), so its glint covered the layers its material leaves empty. `OutlineMeshShellDraw#glintMasked` draws the glint of each hull with the image of its group in the slot of the mask (read by the own program of the glint) and opens the mask by alpha of the glint program of a pack (`GlintAlphaMask`, where the patch reached it); the UV of the hull are the ones of the mesh.

**Fixed: the glint in Limb scope did not reach the OBJ parts.** `GlintModelPass#limbs` keeps visible the groups whose id is a limb of the layer; a material group (`<bone>/material_<n>`, a child of its bone with meshes only) answers now to its bone (`limbOf`), as the color effects (OM5) and the outline (OM2) do. The Visual outline in Limb scope (`OutlineCaptureGroup`) has the same lookup and is left as it is (another modifier).

**Reviewed (no change).**
- **Translucent forms and limbs.** `ModelFormSoftDraw#deferBones` takes every group with cubes or meshes, the pieces of a limb include the one of its meshes (`CubicVAOBuilderRenderer`), and the outline of soft limbs goes through `shellPieces`, which walks the groups with meshes too. The alpha of a material group follows its bone (`ColorLimbAlpha`, OM5). The pose of the hulls is the one of the form drawn in the frame: the queue runs in the same frame.
- **Body parts and the silhouette of the group.** The premask and the silhouette of the body draw the meshes in every path (OM0); a composite as a body part goes through the same pipeline.
- **Picking.** The outline tables are null while a stencil map is drawn, so no hull is drawn in the picking pass.
- **UI previews.** `ModelFormUiPreview` draws through `ModelFormDrawPipeline#renderModel`, which poses the hulls.

**Limits.** (1) The hulls of a model shared by two forms with other shape keys take the pose of the form drawn last for draws queued after the frame (OM2, limit 1). (2) Not seen in game.

**To test in game:** a composite with a glint over its outline (the glint stays on the opaque texels of the OBJ part); a glint in Limb scope on the bone of an OBJ part; a translucent composite and a translucent limb with an OBJ part, with an outline; a composite as a body part; the preview of the form editor.

### OM8 ✅: closure

**Cost.** Measured on no model (none at hand); by reading: the hull of a material group is made once (`OutlineHullLayout`: weld, miter, copies and walls, linear in the vertices), a width costs one push over its vertices, and a change of the shape keys one more per width kept (at most six widths per group, the oldest deleted). The drawing is one `renderRange` per group and layer, as the shells of cubes. The case to watch is a large OBJ with animated shape keys and an animated width together, which pushes every frame; no cap was added, since nothing measured asks for one.

**Limits of the series (all of them, from the phases above).**
1. A shape key that moves the UV does not move the UV of the hull: the cut by the texture follows the rest UV (OM1).
2. The hulls belong to the `ModelInstance`, shared by every form of a model: two forms of one composite with other shape key values pose them twice a frame, and a draw queued after the frame takes the pose of the form drawn last (OM2).
3. In a group with cubes and meshes, both kinds of shells are ordered among the groups as one size (OM2).
4. A triangle whose U spans more than 1.5 crosses the code of a side of the program of the outline (OM3); the hull of a BOBJ mesh reads the U the same way and was not changed.
5. The Visual outline in Limb scope (`OutlineCaptureGroup`) looks the material groups up by their own id (OM5, OM7): another modifier.
6. Nothing of the series was seen in game: every phase has its test written in its section, to be run on a composite.

**Coverage.** The table of section 1 of [outline-geometry-all-forms-blueprint.md](outline-geometry-all-forms-blueprint.md) has a row for the OBJ meshes of cubic models.
