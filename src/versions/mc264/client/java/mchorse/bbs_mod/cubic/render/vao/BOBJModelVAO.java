package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.bobj.BOBJVertexAlpha;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedLayer;
import mchorse.bbs_mod.cubic.render.OuterLayerPasses;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedHoles;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedMesh;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

public class BOBJModelVAO
{
    public BOBJLoader.CompiledData data;
    public BOBJArmature armature;

    /** The vertices of the file. */
    private final int count;
    private final BOBJMeshBuffers whole = new BOBJMeshBuffers();
    /** The ones of the mesh with its faces cut, made the first time a geometry modifier cuts them, and the cut they have. */
    private BOBJMeshBuffers pieces;
    private SkinnedCut piecesCut;
    /** The ones that have the pose there is now, and how its faces are cut, or {@code null} when they are not. */
    private BOBJMeshBuffers drawn = this.whole;
    private SkinnedCut cut;
    private List<BoneTextureRanges.Range> wholeRanges;
    private List<BoneTextureRanges.Range> pieceRanges;

    private final float[] tmpVertices;
    private final float[] tmpNormals;
    private final BOBJSkinning skinning;
    /** The mesh for the geometry modifiers that move its points, made the first time one does, and what they did to the one that is there now. */
    private SkinnedMesh skin;
    private GeometryKey deformKey;
    /** What they left while the mesh has the pose it was made for; {@code null} when they did nothing to it. */
    private SkinnedMesh.Shape moved;
    /** What the mesh loses, and how that is left out as it is drawn; {@code null} for nothing. */
    private SkinnedHoles.Told told;
    private SkinnedHoleDraw holes;
    private boolean geometryDirty = true;

    /* Per-vertex alpha: the alpha of the bones reaches the vertices through their weights, see BOBJVertexAlpha */
    private float[] boneAlphas;
    private float[] lastBoneAlphas;
    private float[] vertexAlphas;
    private float lowestAlpha = 1F;
    private float lowestVisibleAlpha = 1F;
    private boolean vertexAlphaActive;
    /** Whether every vertex has no opacity (the alphas of the bones that deform them), as of the last update. */
    private boolean everyVertexHidden;
    /** Whether the next draws ignore the alpha of the bones (the silhouette of a body that is hidden). */
    private boolean solidAlpha;
    /** How many times the alphas of the vertices changed. */
    private int alphaVersion;

    /** The bones a draw is restricted to: the back faces a camera inside them sees. */
    private boolean[] boneFilter;
    private final BOBJBoneBoxes boxes;

    public BOBJModelVAO(BOBJLoader.CompiledData data)
    {
        this.data = data;
        this.armature = this.data.mesh.armature;
        this.skinning = new BOBJSkinning(data.posData, data.normData, data.boneIndexData, data.weightData);

        this.boxes = new BOBJBoneBoxes(data, this.armature);
        this.count = data.normData.length / 3;
        this.tmpVertices = new float[data.posData.length];
        this.tmpNormals = new float[data.normData.length];
        this.whole.fill(data.texData, this.skinning.createPickingData());
        this.whole.setPose(data.posData, data.normData);
    }

    public void delete()
    {
        if (this.pieces != null)
        {
            this.pieces.delete();
        }

        this.whole.delete();
    }

    /**
     * Update this mesh. This method is responsible for applying
     * matrix transformations to vertices and normals according to its
     * bone owners and these bone influences.
     */
    public void updateMesh(StencilMap stencilMap)
    {
        Matrix4f[] shapes = this.armature.shapes();
        BoneDeform[] deforms = this.armature.deforms();
        GeometryKey deformKey = SkinnedMesh.key(deforms);
        boolean poseChanged = this.skinning.updatePose(this.armature.matrices, shapes) | !Objects.equals(this.deformKey, deformKey);
        boolean updateGeometry = poseChanged || this.geometryDirty || !this.supportsPoseReuse();

        this.deformKey = deformKey;

        /* The vertices are deformed on the CPU, only when the pose or the source geometry changed. */
        if (!updateGeometry)
        {
            return;
        }

        this.told = this.tell(deforms);
        this.skinning.deform(this.tmpVertices, this.tmpNormals);
        this.processData(this.tmpVertices, this.tmpNormals);

        SkinnedMesh.Shape shape = deforms == null ? new SkinnedMesh.Shape(this.tmpVertices, this.tmpNormals) : this.deform(this.skin(), deforms, this.told, this.tmpVertices, this.tmpNormals);

        this.use(shape.cut());
        this.moved = deforms == null ? null : shape;
        this.holes = this.told == null ? null : new SkinnedHoleDraw(this.told, this.cut);
        this.drawn.setSpots(this.holes == null ? null : this.holes.spots());
        this.drawn.setPose(shape.positions(), shape.normals());
        this.geometryDirty = false;
    }

    /** @return the faces of a bone as they were drawn, a copy, or {@code null} when nothing is done to them, or what is there now is not the pose of the armature: the draw waits, or was another one */
    public GeometrySurface.Faces facesOf(int bone)
    {
        BoneDeform[] deforms = this.armature.deforms();

        if (this.geometryDirty || deforms == null || this.moved == null || !this.skinning.isPosed(this.armature.matrices) || !Objects.equals(this.deformKey, SkinnedMesh.key(deforms)))
        {
            return null;
        }

        return this.skin().facesOf(bone, this.moved);
    }

    /** Draws from now on the mesh with its faces cut, or the one of the file for {@code null}. */
    private void use(SkinnedCut cut)
    {
        this.cut = cut;
        this.drawn = this.whole;

        if (cut == null)
        {
            return;
        }

        this.pieces = this.pieces == null ? new BOBJMeshBuffers() : this.pieces;
        this.drawn = this.pieces;

        if (this.piecesCut != cut)
        {
            int[] picking = this.skinning.createPickingData();
            int[] nearest = cut.nearest();
            int[] picked = new int[nearest.length * 2];

            for (int i = 0; i < picked.length; i++)
            {
                picked[i] = picking[nearest[i / 2] * 2 + i % 2];
            }

            this.pieces.fill(cut.mix(this.data.texData, 2), picked);
            this.piecesCut = cut;
            this.pieceRanges = null;
        }
    }

    private List<BoneTextureRanges.Range> ranges()
    {
        if (this.wholeRanges == null)
        {
            this.wholeRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        }

        if (this.cut == null)
        {
            return this.wholeRanges;
        }

        if (this.pieceRanges == null)
        {
            this.pieceRanges = BoneTextureRanges.cut(this.wholeRanges, this.cut::first);
        }

        return this.pieceRanges;
    }

    /** Draws with other texture coordinates, made of a copy of the ones the mesh has now. */
    protected void withTexCoords(UnaryOperator<float[]> change, Runnable draw)
    {
        this.drawn.withTexCoords(change.apply(this.drawn.uvs().clone()), draw);
    }

    private SkinnedMesh skin()
    {
        if (this.skin == null)
        {
            this.skin = this.createSkin(this.bindNormals());
        }

        return this.skin;
    }

    /** @param normals the ones the geometry modifiers turn: something that is drawn over the mesh has its own, and is cut as the mesh is */
    public SkinnedMesh createSkin(float[] normals)
    {
        return new SkinnedMesh(this.bindPositions(), this.bindNormals(), normals, this.data.texData, this.data.boneIndexData, this.data.weightData, this.placedPositions(), this.units());
    }

    /** @return what the mesh loses, for something that goes around it to lose the same when it is drawn, or {@code null} for nothing */
    public SkinnedHoles.Told tell(BoneDeform[] deforms)
    {
        return deforms == null ? null : this.skin().holes(deforms, this.facesToCut());
    }

    /**
     * Does what the geometry modifiers do to the points of a mesh made with {@link #createSkin}.
     *
     * @param told what {@link #tell} gave
     */
    public SkinnedMesh.Shape deform(SkinnedMesh skin, BoneDeform[] deforms, SkinnedHoles.Told told, float[] positions, float[] normals)
    {
        return skin.deform(deforms, told, positions, normals, this.facesToCut());
    }

    /** How many faces are cut in all that is drawn with this mesh, see {@link SkinnedMesh#facesToCut}. */
    protected int facesToCut()
    {
        return this.skin().facesToCut();
    }

    /** The vertices as they are drawn when the model has no pose, in blocks. */
    protected float[] placedPositions()
    {
        return this.bindPositions();
    }

    /** How big a unit of the mesh is in blocks with no pose, by the index of the bone, or {@code null} when it is a block. */
    protected float[] units()
    {
        return null;
    }

    public final float unitOf(int bone)
    {
        float[] units = this.units();

        return units == null || bone < 0 || bone >= units.length ? 1F : units[bone];
    }

    /** The mesh of the file, whatever is written over it afterwards. */
    protected float[] bindPositions()
    {
        return this.data.posData;
    }

    protected float[] bindNormals()
    {
        return this.data.normData;
    }

    /**
     * Reads the alpha of the bones of the armature (the pose it has now) and updates the alpha of the vertices, which
     * is only recomputed when a bone alpha changed.
     *
     * @return the alpha the soft gate decides with: 1 when no bone is translucent, otherwise the lowest alpha of the
     *         vertices that are visible, and a translucent value when some vertices are hidden (they must not write depth)
     */
    public float updateVertexAlpha()
    {
        this.boneAlphas = this.readBoneAlphas(this.boneAlphas);

        if (BOBJVertexAlpha.isNeutral(this.boneAlphas))
        {
            this.vertexAlphaActive = false;
            this.everyVertexHidden = false;

            return 1F;
        }

        if (!Arrays.equals(this.boneAlphas, this.lastBoneAlphas))
        {
            if (this.vertexAlphas == null)
            {
                this.vertexAlphas = new float[this.count];
            }

            this.lowestAlpha = BOBJVertexAlpha.fill(this.data.weightData, this.data.boneIndexData, this.boneAlphas, this.vertexAlphas);
            this.lowestVisibleAlpha = BOBJVertexAlpha.lowestVisible(this.vertexAlphas);
            this.everyVertexHidden = this.vertexAlphas.length > 0 && BOBJVertexAlpha.highest(this.vertexAlphas) <= SoftOpacityPolicy.MIN_VISIBLE;
            this.lastBoneAlphas = this.boneAlphas.clone();
            this.alphaVersion += 1;
        }

        this.vertexAlphaActive = true;

        return BOBJVertexAlpha.gateAlpha(this.lowestAlpha, this.lowestVisibleAlpha);
    }

    /** @return the alpha of every bone for this mesh, by bone index; {@code into} is an array to reuse, or {@code null} */
    protected float[] readBoneAlphas(float[] into)
    {
        return BOBJVertexAlpha.boneAlphas(this.armature, into);
    }

    /** @return whether every vertex of the mesh has no opacity by the alphas of the bones, as of the last {@link #updateVertexAlpha} */
    public boolean isEveryVertexHidden()
    {
        return this.everyVertexHidden;
    }

    /** Makes the next draws ignore the alpha of the bones (or stops doing it): a body that is hidden still has its silhouette. */
    public void setSolidAlpha(boolean solid)
    {
        this.solidAlpha = solid;
    }

    public boolean[] getBoneFilter()
    {
        return this.boneFilter;
    }

    /** Restricts the next draws to the vertices of these bones (indexed by bone); {@code null} draws everything. */
    public void setBoneFilter(boolean[] bones)
    {
        this.boneFilter = bones;
    }

    /** Where the vertices of each bone are at rest. */
    public BOBJBoneBoxes getBoxes()
    {
        return this.boxes;
    }

    /** Extra deformation hooks may depend on state outside the armature matrices. */
    protected boolean supportsPoseReuse()
    {
        return this.getClass() == BOBJModelVAO.class;
    }

    protected void invalidateGeometry()
    {
        this.geometryDirty = true;
    }

    protected void processData(float[] newVertices, float[] newNormals)
    {}

    public void render(GpuProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, Map.of());
    }

    public void render(GpuProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, textures, MaterialDrawSettings.defaults());
    }

    public void render(GpuProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures, MaterialDrawSettings materials)
    {
        this.updateVertexAlpha();

        RenderPipeline resolved = ModelVAORenderer.resolveEntityPipeline(shader);
        RenderPipeline pipeline = this.holes == null ? resolved : PlacedLayer.withRoom(resolved);
        boolean holed = this.holes != null && Holes.areSupportedBy(pipeline);
        Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose());
        /* Picking gives every vertex the index of its bone as UV2 */
        int[] pickingLight = stencilMap != null && stencilMap.increment ? this.drawn.picking() : null;
        float[] alphas = this.vertexAlphaActive && !this.solidAlpha ? this.drawnAlphas() : null;
        RenderPearlModelMesh.MeshArrays whole = this.drawn.arrays(alphas, pickingLight);
        RenderPearlModelMesh.MeshArrays arrays = holed ? whole.withSpots(this.drawn.spots(), Holes.areInLight(pipeline)) : whole;
        Draw draw = new Draw(shader, pipeline, modelView, arrays, materials, ModelVAORenderer.getTexture(), r, g, b, a, stencilMap == null ? light : 0, overlay, holed);

        try (ShaderDrawScope scope = new ShaderDrawScope(pipeline, modelView))
        {
            ModelVAORenderer.setupUniforms(stack);
            this.drawLayers(draw, stack, textures, stencilMap == null);
        }
    }

    /** @return the alpha of the vertices there are now: the ones of the file, or the ones of the mesh with its faces cut */
    private float[] drawnAlphas()
    {
        return this.cut == null ? this.vertexAlphas : this.drawn.alphas(this.alphaVersion, () -> this.cut.mix(this.vertexAlphas, 1));
    }

    /** Draws the outer layer of a player skin after the rest when it can be translucent, see {@link OuterLayerPasses}. */
    private void drawLayers(Draw draw, PoseStack stack, Map<String, Link> textures, boolean visible)
    {
        int total = this.drawn.count();
        int outer = this.data.outerLayer < 0 ? -1 : this.cut == null ? this.data.outerLayer : this.cut.first(this.data.outerLayer / 3) * 3;
        boolean layered = visible && !GlintModelPass.isDrawingLayer() && !GlintModelPass.isDrawing(draw::shader) && !OutlineCubeMarking.active();

        if (!layered || outer < 0 || !OuterLayerPasses.needed(draw.materials, true))
        {
            this.drawBones(draw, textures, 0, total);

            return;
        }

        OuterLayerPasses.run(stack, () -> this.drawBones(draw, textures, 0, outer), () -> this.drawBones(draw, textures, outer, total));
    }

    /** Draws the bones that have vertices from {@code from} to {@code to}. */
    private void drawBones(Draw draw, Map<String, Link> textures, int from, int to)
    {
        MaterialTable table = draw.materials == null ? null : draw.materials.table();
        boolean perBonePbr = table != null && table.hasPerLimbOrMaterialEntries() && BBSRendering.isIrisShadersEnabled();
        boolean perBoneCulling = table != null && table.hasCulling();

        /* The program of the glint may not read the color of the vertices, so the alpha of the bones cannot reach it: each run of a bone is drawn with the strength faded by the alpha of the bone */
        boolean fading = GlintModelPass.isDrawingLayer() && this.vertexAlphaActive && !this.solidAlpha && this.boneAlphas != null;

        /* An outline around every cube draws each bone with its own mark */
        boolean marking = OutlineCubeMarking.active();

        if (textures.isEmpty() && this.boneFilter == null && !perBonePbr && !perBoneCulling && !fading && !marking)
        {
            this.drawTriangles(draw, draw.pipeline, from, to - from);

            return;
        }

        try
        {
            Run active = null;
            int first = 0;
            int count = 0;

            for (BoneTextureRanges.Range range : this.ranges())
            {
                int rangeFirst = Math.max(range.first(), from);
                int rangeCount = Math.min(range.first() + range.count(), to) - rangeFirst;

                if (rangeCount <= 0)
                {
                    continue;
                }

                Run run = null;

                /* A range of a bone the draw is not restricted to ends the run in progress */
                if (this.drawsBone(range.bone()))
                {
                    String bone = range.bone() >= 0 && range.bone() < this.armature.orderedBones.size() ? this.armature.orderedBones.get(range.bone()).name : "";
                    PbrValues pbr = perBonePbr ? table.resolve("", bone) : PbrValues.EMPTY;
                    MaterialCulling culling = perBoneCulling ? table.resolveCulling("", bone) : MaterialCulling.MODEL;
                    float alpha = fading && range.bone() >= 0 && range.bone() < this.boneAlphas.length ? this.boneAlphas[range.bone()] : 1F;

                    run = new Run(bone.isEmpty() ? null : textures.get(bone), pbr, culling, bone, alpha);
                }

                if (count > 0 && (!active.draws(run) || marking && !active.bone.equals(run.bone)))
                {
                    this.drawRun(draw, active, first, count);
                    count = 0;
                }

                if (run == null)
                {
                    continue;
                }

                if (count == 0)
                {
                    first = rangeFirst;
                    active = run;
                }

                count += rangeCount;
            }

            if (count > 0)
            {
                this.drawRun(draw, active, first, count);
            }
        }
        finally
        {
            ModelVAORenderer.bindTexture(draw.texture);
        }
    }

    private void drawRun(Draw draw, Run run, int first, int count)
    {
        /* A glint keeps its pattern: the image of the bone cuts it */
        if (run.texture != null && GlintModelPass.isDrawing(draw::shader))
        {
            GlintModelPass.withCut(run.texture, () -> this.drawRun(draw, new Run(null, run.pbr, run.culling, run.bone, run.alpha), first, count));

            return;
        }

        this.bindTexture(draw, run);
        OutlineCubeMarking.bone(this.armature, run.bone);

        /* The face culling of the Material modifier holds only for the draw of this run of bones */
        boolean previousCulling = GlState.isCullEnabled();
        boolean culling = run.culling == MaterialCulling.MODEL ? previousCulling : run.culling.resolve(previousCulling && draw.pipeline.isCull());

        setCulling(culling);

        try
        {
            GlintModelPass.fadedByLimb(run.alpha, () -> this.drawTriangles(draw, culling ? draw.pipeline : PipelineVariants.doubleSided(draw.pipeline), first, count));
        }
        finally
        {
            setCulling(previousCulling);
        }
    }

    private static void setCulling(boolean enabled)
    {
        if (enabled)
        {
            GlState.enableCull();
        }
        else
        {
            GlState.disableCull();
        }
    }

    private void bindTexture(Draw draw, Run run)
    {
        MaterialDrawSettings materials = draw.materials;
        Link resolved = run.texture != null || materials == null ? run.texture : materials.baseTexture();

        if (resolved != null && !run.pbr.isNeutral())
        {
            FormPbrBinder.bindResolved(resolved, run.pbr, materials.tableOwner(), "|" + run.bone);
        }
        else if (run.texture == null)
        {
            ModelVAORenderer.bindTexture(draw.texture);
        }
        else if (materials != null && materials.table() != null)
        {
            FormPbrBinder.bindTexture(run.texture, materials.table(), materials.tableOwner(), "", run.bone);
        }
        else
        {
            BBSModClient.getTextures().bindTexture(run.texture);
        }
    }

    private void drawTriangles(Draw draw, RenderPipeline pipeline, int first, int count)
    {
        if (draw.holed)
        {
            this.holes.draw(pipeline, draw.overlay, first, count, (order) -> this.drawTriangles(draw, pipeline, first, count, order));

            return;
        }

        this.drawTriangles(draw, pipeline, first, count, null);
    }

    private void drawTriangles(Draw draw, RenderPipeline pipeline, int first, int count, int[] order)
    {
        RenderPearlModelMesh.drawTriangles(draw.arrays, this.drawn.retained(), this.drawn.version(), DefaultVertexFormat.ENTITY, pipeline, draw.modelView,
            draw.r, draw.g, draw.b, draw.a, draw.light, draw.overlay, first, count, order);
    }

    private boolean drawsBone(int bone)
    {
        return this.boneFilter == null || bone >= 0 && bone < this.boneFilter.length && this.boneFilter[bone];
    }

    /** What every run of bones of one draw shares. */
    private record Draw(RenderPipeline shader, RenderPipeline pipeline, Matrix4f modelView, RenderPearlModelMesh.MeshArrays arrays, MaterialDrawSettings materials, int texture, float r, float g, float b, float a, int light, int overlay, boolean holed)
    {}

    /** What the bones that go in the same draw have in common; the name of the bone is the one of the first. */
    private record Run(Link texture, PbrValues pbr, MaterialCulling culling, String bone, float alpha)
    {
        private boolean draws(Run other)
        {
            return other != null && Objects.equals(this.texture, other.texture) && Objects.equals(this.pbr, other.pbr) && this.culling == other.culling && this.alpha == other.alpha;
        }
    }

    /** The skin is always moved on the CPU in this version. */
    protected boolean supportsGpuSkinning()
    {
        return false;
    }
}
