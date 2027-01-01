package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.renderer.CompiledShaderProgram;

import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * The outline of a BOBJ model (an emoticon, a skinned mesh): the mesh pushed outwards along its normals by the width, drawn with the
 * front faces culled, so that what is seen of it is the far side and its rim peeks out past the silhouette of the body, as the shell
 * of a cube does. The normals of a mesh are usually hard (a vertex per face at every edge), which would open gaps in the hull, so the
 * hull uses its own normals, the ones of the vertices that share a position averaged, deformed by the same skinning as the mesh. A model with
 * several meshes (an imported scene, one for each material) has one hull around all of them (see {@link OutlineHullSource}). The hull is made on the CPU (the pose of the armature, the positions pushed out by the width) and uploaded as a VAO of the same layout as
 * the shells of the cubes, so every pass of the outline, and every program an effect gives, can draw it. Render thread only.
 */
public final class OutlineBobjHull
{
    /** The ways of cutting its faces that are kept at once. */
    private static final int MAX_CUTS = 3;

    private final BOBJModel model;
    /** The mesh the hull goes around. */
    private final OutlineHullSource source;
    private final OutlineBobjShells whole;
    /** The hulls of the mesh with its faces cut by a geometry modifier, the last ones, by the cut of each mesh of the model. */
    private final LinkedHashMap<List<SkinnedCut>, OutlineBobjShells> cuts = new LinkedHashMap<>(8, 0.75F, true);
    /** The one that has the pose there is now, or {@code null} before the first. */
    private OutlineBobjShells drawn;
    private ShapeKeys keys;

    public OutlineBobjHull(BOBJModel model)
    {
        this.model = model;
        this.source = new OutlineHullSource(model);
        this.whole = this.source.whole();
    }

    /** Sets the shape keys of the form about to be drawn: the hull is shared by all the forms of a model. */
    public void shape(ShapeKeys keys)
    {
        this.keys = keys;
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
     * @param images the image of each part of the hull, or {@code null} when all of it has the one that is bound
     */
    void draw(CompiledShaderProgram program, PoseStack stack, float width, boolean[] bones, float r, float g, float b, float a, int light, int overlay, float[] faces, OutlineGradientPaint.Vertices painted, boolean walls, OutlineHullImages images)
    {
        OutlineBobjShells shells = this.posed();
        OutlineBobjShells.Shell shell = shells.shell(width);
        List<OutlineBobjShells.Part> parts = shells.parts();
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

        /* The parts that follow one another and are drawn alike (the same alpha, the same image) are one draw: a hull of a thousand parts was a thousand draws a pass, each with its uniforms */
        int first = -1;
        int count = 0;
        float runAlpha = 0F;
        Link runImage = null;

        if (images != null)
        {
            images.begin();
        }

        try
        {
            for (int i = 0; i < parts.size(); i++)
            {
                OutlineBobjShells.Part part = parts.get(i);

                /* The walls are the last parts: a layer that does not ask for them is done */
                if (!walls && i >= shells.firstWall())
                {
                    break;
                }

                if (bones != null && !(part.bone() >= 0 && part.bone() < bones.length && bones[part.bone()]))
                {
                    continue;
                }

                /* The bones the body is restricted to at this moment (the limbs with the same color effects, a Limb layer of the glint, the limbs the camera is inside of) */
                if (active != null && !(part.bone() >= 0 && part.bone() < active.length && active[part.bone()]))
                {
                    continue;
                }

                boolean known = part.bone() >= 0 && part.bone() < armature.size();
                float alpha = a * (known ? armature.get(part.bone()).alpha : 1F);

                if (alpha <= 0F)
                {
                    continue;
                }

                String bone = known ? armature.get(part.bone()).name : null;
                Link image = images == null ? null : images.of(part.mesh(), bone);

                if (count > 0 && first + count == part.first() && runAlpha == alpha && Objects.equals(runImage, image))
                {
                    count += part.count();

                    continue;
                }

                if (count > 0)
                {
                    this.drawRun(program, shell, shells.holes(), stack, images, runImage, r, g, b, runAlpha, light, overlay, first, count);
                }

                first = part.first();
                count = part.count();
                runAlpha = alpha;
                runImage = image;
            }

            if (count > 0)
            {
                this.drawRun(program, shell, shells.holes(), stack, images, runImage, r, g, b, runAlpha, light, overlay, first, count);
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

    private void drawRun(CompiledShaderProgram program, OutlineBobjShells.Shell shell, OutlineHullHoles holes, PoseStack stack, OutlineHullImages images, Link image, float r, float g, float b, float alpha, int light, int overlay, int first, int count)
    {
        if (images != null)
        {
            images.bind(image);
        }

        if (holes == null)
        {
            ModelVAORenderer.renderRange(program, shell.vao, stack, r, g, b, alpha, light, overlay, first, count);

            return;
        }

        holes.draw(shell.vao, first, count, (from, size) -> ModelVAORenderer.renderRange(program, shell.vao, stack, r, g, b, alpha, light, overlay, from, size));
    }

    /** The hull in the pose the model has now, made again when it changed. */
    private OutlineBobjShells posed()
    {
        if (this.source.update(this.keys) || this.drawn == null)
        {
            OutlineHullSource.Posed posed = this.source.pose();

            this.drawn = posed.cuts() == null ? this.whole : this.cut(posed.cuts());
            this.drawn.pose(posed.positions(), posed.normals(), posed.holes(), posed.counts());
        }

        return this.drawn;
    }

    private OutlineBobjShells cut(List<SkinnedCut> cuts)
    {
        OutlineBobjShells shells = this.cuts.get(cuts);

        if (shells == null)
        {
            if (this.cuts.size() >= MAX_CUTS)
            {
                this.cuts.remove(this.cuts.keySet().iterator().next()).delete();
            }

            shells = this.source.cut(cuts);
            this.cuts.put(cuts, shells);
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
