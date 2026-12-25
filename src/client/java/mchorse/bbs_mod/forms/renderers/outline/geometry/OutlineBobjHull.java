package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedMesh;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The outline of a BOBJ model (an emoticon, a skinned mesh): the mesh pushed outwards along its normals by the width, drawn with the
 * front faces culled, so that what is seen of it is the far side and its rim peeks out past the silhouette of the body, as the shell
 * of a cube does. The normals of a mesh are usually hard (a vertex per face at every edge), which would open gaps in the hull, so the
 * hull uses its own normals, the ones of the vertices that share a position averaged, deformed by the same skinning as the mesh. The
 * hull is made on the CPU (the pose of the armature, the positions pushed out by the width) and uploaded as a VAO of the same layout as
 * the shells of the cubes, so every pass of the outline, and every program an effect gives, can draw it. Render thread only.
 */
public final class OutlineBobjHull
{
    /** The ways of cutting its faces that are kept at once. */
    private static final int MAX_CUTS = 3;

    private final BOBJModel model;
    private final BOBJLoader.CompiledData data;
    /** The normals of the hull at rest. */
    private final float[] smooth;
    private final BOBJSkinning skinning;
    private final float[] positions;
    private final float[] normals;
    private final OutlineBobjShells whole;
    private final List<BoneTextureRanges.Range> wholeRanges;
    /** The hulls of the mesh with its faces cut by a geometry modifier, the last ones. */
    private final LinkedHashMap<SkinnedCut, OutlineBobjShells> cuts = new LinkedHashMap<>(8, 0.75F, true);
    /** The one that has the pose there is now, or {@code null} before the first. */
    private OutlineBobjShells drawn;
    /** The mesh with the normals of the hull, for the geometry modifiers that move its points, and what they did to the pose there is now. */
    private SkinnedMesh skin;
    private GeometryKey deformKey;

    public OutlineBobjHull(BOBJModel model)
    {
        this.model = model;
        this.data = model.getMeshData();
        this.smooth = OutlineWeld.smooth(this.data.posData, this.data.normData);
        this.skinning = new BOBJSkinning(this.data.posData, this.smooth, this.data.boneIndexData, this.data.weightData);
        this.positions = new float[this.data.posData.length];
        this.normals = new float[this.data.normData.length];
        this.wholeRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        this.whole = new OutlineBobjShells(new OutlineHullLayout(this.data.posData, this.data.normData, this.data.texData, this.data.boneIndexData, this.data.weightData), this.wholeRanges);
    }

    /**
     * Draws the hull at a distance, for the bones of a layer, with the program given; the stack is the one the mesh is drawn with
     * (turned half a turn like the body). The alpha of each bone fades its part of the hull.
     *
     * @param width the distance from the mesh, in model pixels
     * @param bones the bones that are drawn, indexed by bone; {@code null} draws all of them
     * @param faces the color of each side (four floats a side) to give the vertices, or {@code null} for the one color of the draw
     * @param painted the gradient for a program that only reads the color of the vertices (a shader pack, an effect): the coordinate of each vertex along it as the UV (the texture of the gradient
     *                gives the exact color of each pixel) or its color, or {@code null}
     */
    public void draw(ShaderProgram program, MatrixStack stack, float width, boolean[] bones, float r, float g, float b, float a, int light, int overlay, float[] faces, OutlineGradientPaint.Vertices painted, boolean walls)
    {
        OutlineBobjShells shells = this.posed();
        OutlineBobjShells.Shell shell = shells.shell(width);
        List<BoneTextureRanges.Range> ranges = shells.ranges();
        List<BOBJBone> armature = this.model.getArmature().orderedBones;
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        GL11.glCullFace(GL11.GL_FRONT);

        boolean byUv = painted != null && faces == null && painted.byTexture();

        if (faces != null)
        {
            shell.vao.useFaceColors(faces);
        }
        else if (byUv)
        {
            shell.vao.useVertexUv(OutlineGradientPaint.vertexUv(painted, shell.positions));
        }
        else if (painted != null)
        {
            shell.vao.useVertexColors(OutlineGradientPaint.vertexColors(painted, shell.positions));
        }

        boolean[] active = this.model.getVao() == null ? null : this.model.getVao().getBoneFilter();
        BoneImages images = BoneImages.of(OutlineBoneTextures.bones(), OutlineBoneTextures.base());

        /* The ranges that follow one another and are drawn alike (the same alpha, the same texture) are one draw: a hull of a thousand ranges was a thousand draws a pass, each with its uniforms */
        int first = -1;
        int count = 0;
        float runAlpha = 0F;
        Link runTexture = null;
        String runBone = null;

        try
        {
            for (int i = 0; i < ranges.size(); i++)
            {
                BoneTextureRanges.Range range = ranges.get(i);

                /* The walls are the last ranges: a layer that does not ask for them is done */
                if (!walls && i >= shells.firstWallRange())
                {
                    break;
                }

                if (bones != null && !(range.bone() >= 0 && range.bone() < bones.length && bones[range.bone()]))
                {
                    continue;
                }

                /* The bones the body is restricted to at this moment (the limbs with the same color effects, a Limb layer of the glint, the limbs the camera is inside of) */
                if (active != null && !(range.bone() >= 0 && range.bone() < active.length && active[range.bone()]))
                {
                    continue;
                }

                boolean known = range.bone() >= 0 && range.bone() < armature.size();
                float alpha = a * (known ? armature.get(range.bone()).alpha : 1F);

                if (alpha <= 0F)
                {
                    continue;
                }

                String bone = known ? armature.get(range.bone()).name : null;
                Link texture = images == null ? null : images.textureOf(bone);

                if (count > 0 && first + count == range.first() && runAlpha == alpha && Objects.equals(runTexture, texture))
                {
                    count += range.count();

                    continue;
                }

                if (count > 0)
                {
                    this.drawRun(program, shell, stack, images, runBone, r, g, b, runAlpha, light, overlay, first, count);
                }

                first = range.first();
                count = range.count();
                runAlpha = alpha;
                runTexture = texture;
                runBone = bone;
            }

            if (count > 0)
            {
                this.drawRun(program, shell, stack, images, runBone, r, g, b, runAlpha, light, overlay, first, count);
            }
        }
        finally
        {
            if (images != null)
            {
                images.restore();
            }

            if (byUv)
            {
                shell.vao.clearVertexUv();
            }
            else if (faces != null || painted != null)
            {
                shell.vao.clearFaceColors();
            }

            GL11.glCullFace(cull);
        }
    }

    private void drawRun(ShaderProgram program, OutlineBobjShells.Shell shell, MatrixStack stack, BoneImages images, String bone, float r, float g, float b, float alpha, int light, int overlay, int first, int count)
    {
        if (images != null)
        {
            images.bind(bone);
        }

        ModelVAORenderer.renderRange(program, shell.vao, stack, r, g, b, alpha, light, overlay, first, count);
    }

    /**
     * The image each bone of the hull is drawn with. The slots that hold the texture of the form (the first one, where the program of the outline or of
     * a pack reads the image it cuts and paints by, or its silhouette; the second one, the mask of the glint) get the texture of the bone instead, and
     * only those: a slot that holds anything else (the pattern of the glint, a white image, a gradient) is left as it is.
     */
    private static final class BoneImages
    {
        private final Map<String, Link> textures;
        private final int[] original = {RenderSystem.getShaderTexture(0), RenderSystem.getShaderTexture(1)};
        private final int base;
        private final int silhouette;
        private String bound;

        private BoneImages(Map<String, Link> textures, Link base)
        {
            this.textures = textures;
            this.base = BBSModClient.getTextures().getTexture(base).id;
            this.silhouette = OutlineSilhouette.of(base);
        }

        /** @return the images, or {@code null} when no bone has a texture of its own or the texture of the form is not known */
        static BoneImages of(Map<String, Link> textures, Link base)
        {
            if (textures.isEmpty() || base == null || BBSModClient.getTextures().getTexture(base) == null)
            {
                return null;
            }

            return new BoneImages(textures, base);
        }

        /** @return the texture of its own a bone has, or {@code null} */
        Link textureOf(String bone)
        {
            return bone == null ? null : this.textures.get(bone);
        }

        void bind(String bone)
        {
            if (Objects.equals(bone, this.bound))
            {
                return;
            }

            this.bound = bone;

            Link texture = bone == null ? null : this.textures.get(bone);
            Texture image = texture == null ? null : BBSModClient.getTextures().getTexture(texture);

            if (image == null)
            {
                this.restore();

                return;
            }

            if (this.original[0] == this.base)
            {
                RenderSystem.setShaderTexture(0, image.id);
            }
            else if (this.silhouette != 0 && this.original[0] == this.silhouette)
            {
                RenderSystem.setShaderTexture(0, OutlineSilhouette.of(texture));
            }

            if (this.original[1] == this.base)
            {
                RenderSystem.setShaderTexture(1, image.id);
            }
        }

        void restore()
        {
            RenderSystem.setShaderTexture(0, this.original[0]);
            RenderSystem.setShaderTexture(1, this.original[1]);
        }
    }

    /** The hull in the pose the model has now, made again when it changed. */
    private OutlineBobjShells posed()
    {
        this.model.getArmature().setupMatrices();

        Matrix4f[] shapes = this.model.getArmature().shapes();
        BoneDeform[] deforms = this.model.getArmature().deforms();
        GeometryKey deformKey = SkinnedMesh.key(deforms);

        if (this.skinning.updatePose(this.model.getArmature().matrices, shapes) | !Objects.equals(this.deformKey, deformKey) || this.drawn == null)
        {
            BOBJModelVAO body = this.model.getVao();

            this.deformKey = deformKey;
            this.skinning.deform(this.positions, this.normals);

            /* As the body does it, so both are cut alike and lose the same blocks */
            SkinnedMesh.Shape shape = deforms == null || body == null ? new SkinnedMesh.Shape(this.positions, this.normals, null, null) : body.deform(this.skin(body), deforms, shapes, this.positions, this.normals);

            this.drawn = shape.cut() == null ? this.whole : this.cut(shape.cut());
            this.drawn.pose(shape.positions(), shape.normals(), shape.kept());
        }

        return this.drawn;
    }

    private SkinnedMesh skin(BOBJModelVAO body)
    {
        if (this.skin == null)
        {
            this.skin = body.createSkin(this.smooth);
        }

        return this.skin;
    }

    private OutlineBobjShells cut(SkinnedCut cut)
    {
        OutlineBobjShells shells = this.cuts.get(cut);

        if (shells == null)
        {
            if (this.cuts.size() >= MAX_CUTS)
            {
                this.cuts.remove(this.cuts.keySet().iterator().next()).delete();
            }

            OutlineHullLayout whole = this.whole.layout();
            SkinnedCut.Pulls pulls = cut.pulls(this.data.boneIndexData, this.data.weightData);

            shells = new OutlineBobjShells(
                new OutlineHullLayout(cut.mixPlaces(whole.restPositions()), cut.mix(whole.restNormals(), 3), cut.mix(whole.restTexCoords(), 2), pulls.bones(), pulls.weights()),
                BoneTextureRanges.cut(this.wholeRanges, cut::first)
            );
            this.cuts.put(cut, shells);
        }

        return shells;
    }

    public void delete()
    {
        this.whole.delete();
        this.cuts.values().forEach(OutlineBobjShells::delete);
        this.cuts.clear();
        this.drawn = null;
    }
}
