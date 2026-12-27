# Model runtime and format parity

Target: master, Minecraft 1.21.1. Scope approved in the conversation: many animated
actors in Films; native support for the formats supported by CML Legacy and the
local Skins and Bones addon, including animation, materials and shape keys.

Port to branch `1.21.4`: `ModelInstance` retains `ShaderProgramKey` resolution
through the client shader loader, while imported scenes receive the resolved
`ShaderProgram`. BOBJ keeps the 1.21.4 texture binding calls. Validation runners
use mapped Minecraft 1.21.4 classes and the fog check resolves namespaced shader
paths such as `bbs:core/model`. CPU/GPU skinning, Iris tangents, Mine-imator client
draw order, FBX bind poses, image decoding and actual fog shader linkage were
checked on this branch. Live world/Films comparisons with Iris on and off remain
manual validation.

Port to branch `1.21.11`: retain the branch's render pipelines, uniform blocks,
`ShaderDrawScope` and OpenGL texture bindings. Shader JSON definitions removed by
this version stay removed. Imported scene materials use the 1.21.11 GL adapter;
BOBJ retains the scoped drawing path and only enables bone ID attributes during
incremental picking. Fog uses transformed model positions for both spherical and
cylindrical distances, with inverse view rotation supplied centrally by
`ShaderDrawScope` for immediate and retained geometry. Validation runners use
mapped 1.21.11 resources; the fog check compiles the actual pipeline shaders and
uploads their real uniform blocks. CPU/GPU, Iris tangents, format readers,
Mine-imator client traversal, real FBX bind poses, image decoding and fog shader
checks pass. Build and client startup are checked separately; visual comparisons
inside worlds with Iris on and off remain manual validation.

## Functional inventory

Already registered in 3.0: BOBJ, cubic BBS JSON, Bedrock geometry JSON, OBJ and VOX.
Legacy additionally registers FBX, glTF, GLB and Mine-imator. Its Mine-imator
reader recognizes both `.mimodel` and `.miobject`. SNB packages use `.bbs.json`
with `format: "bbs_snb"`; their embedded scene is glTF data, not ordinary cubic
BBS JSON. Treat the marker as format detection, before the cubic loader.

The local references are read-only behavioral specifications:

- `../BBS-CML-LEGACY`
- `open-source/BBS-SNB-Addon-1.21.1`

Reimplement readers, adapters and render passes; do not transplant their mixins,
shared mutable render state, native dependencies or monolithic converters.

## Incremental implementation

1. CPU skinning: completed in `be7a65f6e`. Packed influences, resident pose
   comparison, immutable picking IDs, lazy tangent refresh. Numerical checks cover
   four bundled models and synthetic mixed influences; timings are CPU timings,
   not game FPS.
2. GPU skinning: transform feedback into the existing position and normal buffers.
   Keep the drawing shaders and picking IDs unchanged. Own GL resources per mesh,
   restore caller state, validate device limits and retain the CPU path for
   unsupported hardware and deformation hooks. Shader-enabled tangent generation
   must retain its existing behavior until equivalent GPU tangents are verified.
3. Shared scene domain: meshes, material slots, hierarchy, bind transforms,
   skin weights, animation tracks and morph deltas. Readers return this data with
   zero Minecraft/OpenGL dependencies. Resource lookup is supplied by an interface.
4. Native adapters: resolve assets, compile scene geometry to the model runtime,
   bind each material, apply shape weights before skinning, and convert animation
   time/coordinates explicitly. Reuse the current pose and animation system.
5. Readers: glTF/GLB, SNB, FBX, Mine-imator; retain existing loaders and precedence
   for existing assets. Register detection, import and reload together.
6. Verification: synthetic fixtures for each format and shared animation/skin/morph
   contracts; GPU readback against CPU; material and picking isolation; resource
   cleanup; import/reload; in-game Films and exports with Iris on and off.

## Contracts and boundaries

- CPU skinning remains `BOBJSkinning.updatePose(Matrix4f[])` / `deform(float[], float[])`.
- GPU deformation is a client adapter writing the same buffers, with a boolean
  eligibility check and CPU fallback; no importer needs knowledge of GL.
- Reader resource dependencies use relative asset paths and caller-owned streams;
  embedded buffers and images remain asset data.
- One material partition owns a draw range and texture bindings. Shared mesh data
  must not contain the current actor's pose, shape weights or material overrides.
- Cache keys account for source and dependency changes. A reused VAO compares its
  resident pose, rather than assuming one update per frame is sufficient.
- Render-thread creation/deletion and full binding restoration are mandatory.
- Existing user assets and model IDs retain their meaning. `.bbs.json` detection
  must distinguish SNB from cubic JSON without claiming every JSON file.

## Risks and acceptance limits

FBX axes, units, pre/post rotations, pivots and animation interpolation require
separate checks. glTF accessor offsets, strides, normalized/sparse data, quaternion
tracks, inverse bind matrices and embedded resources require explicit decoding.
Morphs must deform normals as well as positions and invalidate resident geometry.
GPU eligibility must not bypass extra simple-model joint processing.

Do not report a format complete based on recognizing its extension, or report
shader compatibility based only on a standalone OpenGL context. Preserve full
animation quality and cadence. Do not change Gradle configuration for this work.

## Implemented and verified

- GPU adapter and automatic CPU fallback; limits come from the device. On this
  machine the vertex-uniform palette limit is 256 bones. Simple joint hooks,
  morphing primitives and shader-enabled tangent passes retain CPU deformation.
- Pure readers for binary FBX 7.x and ASCII FBX, glTF 2 / GLB, SNB packages,
  `.mimodel` and `.miobject`. Native BOBJ, OBJ, VOX, BBS and Bedrock loaders remain.
- Shared hierarchy, inverse binds, material partitions, morph deltas and track
  sampling. Native pose editing and attachments use the same bone interfaces.
- Import collects dependencies before copying, retains their relative paths and
  creates a unique destination. Scene dependency changes invalidate cached models.
- Content-addressed material images use the existing texture/PBR manager. glTF
  metallic/roughness is converted to the runtime's LabPBR-style specular channels;
  this is an approximation between material models, not a glTF PBR renderer.
- Reproducible checks: `python tools/check_model_scenes.py [scene paths...]` and
  `python tools/check_bobj_skinning.py --gpu`, after compiling. These cover core
  numeric contracts and actual GPU buffer readback. Seven real FBX/glTF scenes and
  a real Mine-imator model were also read from the local development assets.
- The synthetic 128 x 24,000 mixed-weight vertex workload measured approximately
  40.8 ms CPU versus 3.9 ms GPU submission/completion. These are deformation-only
  timings; neither scene drawing nor game FPS is included.

The native runtime uses four strongest bone influences. glTF `JOINTS_1` weights
participate in selecting those four. Triangle strips/fans and FBX concave polygons
are triangulated. Unknown required glTF extensions (for example compressed mesh
extensions) are rejected rather than silently misread. Missing FBX images preserve
the mesh and material factor and produce a diagnostic.

Build, reader fixtures, native GPU comparisons and a client startup pass were
performed. Visual parity, live world shadows, Films playback/export and FPS with
specific Iris packs remain manual validation; standalone GL checks do not establish
those results. The reference addon is not a runtime dependency.

Format specifications consulted:
[Khronos glTF 2.0](https://registry.khronos.org/glTF/specs/2.0/glTF-2.0.html),
[Autodesk FBX node transforms](https://help.autodesk.com/cloudhelp/2020/ENU/FBX-Developer-Help/files/nodes_and_scene_graph/fbx_nodes/FBX_Developer_Help_nodes_and_scene_graph_fbx_nodes_computing_transformation_matrix_html.html).

### FBX bind-space regression

The initial raw-file reader incorrectly applied `inverse(TransformLink)` to
`Transform`. The SDK exposes a global mesh transform, but the serialized FBX
cluster `Transform` already maps mesh coordinates into bone bind space. Applying
the inverse again folds each weighted region around its joint. Use the serialized
offset directly. This distinction is also documented in the
[Blender FBX exporter](https://projects.staging.blender.org/blender/blender-addons/src/commit/245d0134cfed3351360d8fe6e36af71140809950/io_scene_fbx/export_fbx_bin.py).

`python tools/check_model_scenes.py --bind-pose [FBX paths...]` checks rest geometry
against an independent mesh bind reconstructed as `TransformLink * Transform`.
It also checks a translated joint with mixed vertex influences. The regression
failed before the fix. After the fix, 165,879 vertices in `mATTUX/2b01.fbx` and
9,684 vertices in `CatGirl@Slide/CatGirl.fbx` preserve their expected rest geometry.
Finite-coordinate checks alone did not catch this deformation.

### Mine-imator rest-pose fidelity

The original cubic conversion dropped cumulative model/part scale, sculpted
vertices, shape colors and the initial state stored in an accompanying `.miobject`.
It also used scaled dimensions for texture coordinates and approximated extruded
planes with solid boxes. The Mine-imator adapter now resolves the object's model
resource before loading geometry, registers both files for reload, and applies
timeline defaults followed by frame-zero overrides for that model instance.
Object import dependency collection includes the referenced model and its texture.

`MineimatorGeometry` compiles unscaled UVs, shape scale/rotation/position, corner
offsets, winding inversion, plane face visibility and alpha-contour side walls.
Flat plane caps remain single quads unless a rest bend needs subdivisions. Group
scale is accumulated before rotation, following the source model semantics.
`MineimatorBend` handles directional rest deformation, angle limits, inversion and
locked child attachment. Rest geometry and pivots are compiled into native cubic
groups; subsequent BBS pose edits operate around those pivots in the compiled rest
axes. Imported material tint survives both reset and application of user poses.

Behavioral references were consulted rather than transplanted:
[Mine-imator model loader](https://github.com/stuffbydavid/Mine-imator/tree/master/GmProject/scripts/model_file_load_shape),
[Modelbench geometry](https://github.com/NimiSqrd/Modelbench/tree/master/scripts/model_shape_generate_plane_3d).

`python tools/check_model_scenes.py --mineimator [model/object paths...]` checks
scale versus UV dimensions, sculpted corners, alpha-contour walls, hidden/inverted
faces, material reset and pose multiplication, analytic rest-bend endpoints,
locked/unlocked child pivots, object instance isolation and actual model loading.
EvilNeuro, NeuroSama and EnderWoman are local validation assets. These checks do
not establish pixel parity with the reference application. Live Mine-imator bend
controls, `.miobject` animation playback, its alternate bend styles and per-shape
texture overrides are not imported by this rest-pose adapter. World/Films and
Iris-on/off visual comparisons remain manual checks.

#### UV, corner and layer follow-up

The first fidelity pass still assigned south/front and east/west UVs to opposite
cube faces. Block corner numbering also started on the wrong Z edge, pushing the
outer jacket behind its inner shirt. All six face regions and all eight sculpted
corner identities now have explicit regression fixtures. File Euler transforms
use Y-X-Z order, derived from the original engine's `matrix_build` after its Y/Z
axis conversion. Rest bends now inherit parent raw angles before angle limits and
inversion; unspecified bend width remains in source engine units.

Mine-imator facial rigs use nearly transparent planes as depth masks. Their iris
layers must draw first, then the eye masks, then opaque skin. `ModelRenderOrder`
keeps this draw order separate from the transform hierarchy; `.miobject` timeline
order breaks ties between equal depth values. `OrderedCubicRenderer` evaluates
parent transforms before sorting draws and restores the caller's matrices even
on early return. It is used only by cubic geometry drawing, leaving VAO building,
bone matrices, picking indices and other model formats on their existing paths.
The mask alpha is retained, rather than dropping low-alpha geometry at import.

#### Keys read since 2026-12-24

- `floor_box_uvs` (root): the UV of blocks and flat planes is measured in whole pixels. Extruded planes keep theirs.
- `texture_mirror_y` (blocks), `direction` of old bends, `invert` written as numbers, and lists shorter than the axes.
- `backfaces` (part, not inherited): `ModelGroup.doubleSided`. `CubicTextureRenderer` turns the culling off for that group unless
  the Material modifier says otherwise; `ModelInstance` draws group by group when a model that culls has one.
- Translucent limbs of an opaque model go to the soft queue in one entry, in layer order, when they come after its last depth mask
  (`ModelRenderOrder.getGroupsAfterMasks`). Drawn at once, their depth hid what is drawn after the model. The ones before a mask stay live.
- The normal of a sculpted face adds up its two triangles.
- Not read: `color_brightness`, `color_mix`, `wind`, `face_camera` and `item_bounce`.

The `--mineimator` checker also exercises the actual client traversal, parent
animation and stack restoration. A separate software rasterization of EvilNeuro's
compiled triangles with culling, texture alpha and depth writes shows red irises,
the dark jacket and badges. This is diagnostic evidence, not an in-game screenshot
or proof of exact reference-application parity. The local `.miobject` explicitly
hides `MouthBend` at frame zero; imported visibility is intentionally preserved.
