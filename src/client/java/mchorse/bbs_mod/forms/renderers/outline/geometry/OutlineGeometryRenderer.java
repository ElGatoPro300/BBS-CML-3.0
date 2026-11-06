package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Draws the Outline (Geometry) of a cubic model: the shell of its cubes, from the outermost layer to the innermost, around the
 * body. It takes two passes around the draw of the body: the color of the shells before it, without writing depth, so the body
 * covers what is not the rim; and the depth of the outermost shell after it, so a shader pack that reads the depth buffer does
 * not take the rim for the sky. Both are skipped while the shadow map of a shader pack is drawn.
 */
public final class OutlineGeometryRenderer
{
    private OutlineGeometryRenderer()
    {}

    /** @return whether the model has a shell: only the cubes of a cubic model get one */
    public static boolean supports(ModelInstance instance)
    {
        return instance != null && instance.model instanceof Model && !BBSRendering.isIrisShadowPass() && BBSShaders.getOutlineGeometry() != null;
    }

    /**
     * Draws the color of the shells, outermost first.
     *
     * @param stack   the stack the body is drawn with
     * @param opacity the opacity of the form, which the alpha of every style is multiplied by
     */
    public static void drawColor(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity)
    {
        List<OutlineGeometryLayer> layers = table.formLayers();

        if (layers.isEmpty() || !supports(instance))
        {
            return;
        }

        Collections.reverse(layers);

        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();

        try
        {
            for (OutlineGeometryLayer layer : layers)
            {
                int color = layer.style().color();
                float alpha = (color >>> 24) / 255F * opacity;

                if (alpha > 0F)
                {
                    draw(instance, stack, layer.inflate(), (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha);
                }
            }
        }
        finally
        {
            restore(cull, blend, depthTest, depthFunc, depthMask);
        }
    }

    /** Writes the depth of the outermost shell where the body is not in front of it, and no color. */
    public static void drawDepth(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table)
    {
        List<OutlineGeometryLayer> layers = table.formLayers();

        if (layers.isEmpty() || !supports(instance))
        {
            return;
        }

        OutlineGeometryLayer outermost = layers.get(layers.size() - 1);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.enableCull();

        try
        {
            draw(instance, stack, outermost.inflate(), 1F, 1F, 1F, 1F);
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
            restore(cull, blend, depthTest, depthFunc, depthMask);
        }
    }

    private static void draw(ModelInstance instance, MatrixStack stack, float inflate, float r, float g, float b, float a)
    {
        Model model = (Model) instance.model;
        Map<ModelGroup, ModelVAO> shells = instance.getOutlineShells().get(model, inflate);

        CubicRenderer.processRenderModel(new ShellRenderer(BBSShaders.getOutlineGeometry(), shells, r, g, b, a), null, stack, model);
    }

    private static void restore(boolean cull, boolean blend, boolean depthTest, int depthFunc, boolean depthMask)
    {
        if (cull)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        if (blend)
        {
            RenderSystem.enableBlend();
        }
        else
        {
            RenderSystem.disableBlend();
        }

        if (depthTest)
        {
            RenderSystem.enableDepthTest();
        }
        else
        {
            RenderSystem.disableDepthTest();
        }

        RenderSystem.depthFunc(depthFunc);
        RenderSystem.depthMask(depthMask);
    }

    /** Draws the shell of each group with the matrix of the group, the same way the body draws its VAO. */
    private static final class ShellRenderer implements ICubicRenderer
    {
        private final ShaderProgram program;
        private final Map<ModelGroup, ModelVAO> shells;
        private final float r;
        private final float g;
        private final float b;
        private final float a;

        private ShellRenderer(ShaderProgram program, Map<ModelGroup, ModelVAO> shells, float r, float g, float b, float a)
        {
            this.program = program;
            this.shells = shells;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
        }

        @Override
        public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
        {
            ModelVAO shell = this.shells.get(group);

            if (shell != null)
            {
                ModelVAORenderer.render(this.program, shell, stack, this.r, this.g, this.b, this.a, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
            }

            return false;
        }
    }
}
