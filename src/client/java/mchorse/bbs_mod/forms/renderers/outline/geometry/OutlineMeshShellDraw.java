package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;

/**
 * The draw of the hull of the meshes of a group (the OBJ parts of a cubic model, see {@link OutlineMeshHull}) for one layer, as the walk of the shells of a cubic model draws the shell of its
 * cubes (docs/architecture/outline-geometry-obj-meshes-blueprint.md, OM2). Render thread only.
 */
final class OutlineMeshShellDraw
{
    private OutlineMeshShellDraw()
    {}

    /**
     * @return the limb the layers of a group are looked up by: a group made by the split of the materials of an OBJ part ({@code <group>/material_<n>}) takes the ones of the group it came from,
     *         which is the bone a modifier names (P-OM7)
     */
    static String limbOf(ModelInstance instance, ModelGroup group)
    {
        return instance == null ? group.id : instance.materialOwners.getOrDefault(group.id, group.id);
    }

    /**
     * @return the image the body draws the group with, which the hull is cut by (P-OM4): the texture the form gives the bone, else the one of the material when the form draws with the texture of
     *         the model, else the texture of the form
     */
    static Link imageOf(ModelInstance instance, ModelGroup group, Link form)
    {
        Link bone = OutlineBoneTextures.bones().get(group.id);

        if (bone != null)
        {
            return bone;
        }

        Link material = instance == null ? null : instance.materialTextures.get(group.id);
        boolean original = form == null || instance == null || form.equals(instance.texture);

        return material != null && original ? material : form;
    }

    /**
     * Runs the draw of the glint over the hull cut by an image (the one of the group): in the second slot, which the own program of the glint reads as its mask, and as the mask by alpha
     * of the glint program of a pack (where the patch reached it). The UV of the hull are the ones of the mesh. Nothing to cut by: the draw as it is.
     */
    static void glintMasked(GlProgram program, Link image, Runnable draw)
    {
        Texture texture = image == null ? null : BBSModClient.getTextures().getTexture(image);

        if (texture == null || texture == BBSModClient.getTextures().getError())
        {
            draw.run();

            return;
        }

        int slot = ShaderDrawScope.getShaderTexture(1);

        ShaderDrawScope.setShaderTexture(1, texture.id);

        try (GlintAlphaMask mask = new GlintAlphaMask(program, texture.id))
        {
            draw.run();
        }
        finally
        {
            ShaderDrawScope.setShaderTexture(1, slot);
        }
    }

    /**
     * Draws the hull at a width with what the paint of the layer asks for (see {@link OutlineLayerPaint.ShellDraw}): the colors of the sides, the gradient by UV or by the colors of the vertices.
     * The hull keeps the winding of the mesh, so its front faces are culled and the inner ones show, as for the hull of a BOBJ mesh.
     */
    static void draw(OutlineMeshHull hull, float width, boolean walls, OutlineGradientPaint.Vertices painter, GlProgram program, PoseStack stack, float r, float g, float b, float a, int light, int overlay, float[] faces)
    {
        OutlineMeshHull.Shell shell = hull.shell(width);
        ModelVAO vao = shell.vao();
        OutlineGradientPaint.Vertices painted = faces == null ? painter : null;
        boolean byUv = painted != null && painted.byTexture();
        boolean openGl = GlState.isOpenGl();
        int cull = openGl ? GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) : GL11.GL_BACK;

        if (faces != null)
        {
            vao.useFaceColors(faces);
        }
        else if (byUv)
        {
            vao.useVertexUv(OutlineGradientPaint.vertexUv(painted, vao.getPositions()));
        }
        else if (painted != null)
        {
            vao.useVertexColors(OutlineGradientPaint.vertexColors(painted, vao.getPositions()));
        }

        if (openGl)
        {
            GL11.glCullFace(GL11.GL_FRONT);
        }

        try
        {
            ModelVAORenderer.renderRange(program, vao, stack, r, g, b, a, light, overlay, 0, walls ? hull.vertexCount() : hull.firstWall());
        }
        finally
        {
            if (openGl)
            {
                GL11.glCullFace(cull);
            }

            if (byUv)
            {
                vao.clearVertexUv();
            }
            else if (faces != null || painted != null)
            {
                vao.clearFaceColors();
            }
        }
    }
}
