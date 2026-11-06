package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.MaskedModelColorPass;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Map;

/**
 * Draws the Outline (Geometry) of a cubic model: around the body, the shell of the cubes of every group, with the layers the
 * table gives that group (the ones of the Form scope and the ones that name its limb), nested from the outermost to the
 * innermost. It takes two passes around the draw of the body: the color of the shells before it, without writing depth, so the
 * body covers what is not the rim; and the depth of the outermost shell of each group after it, so a shader pack that reads the
 * depth buffer does not take the rim for the sky. Both are skipped while the shadow map of a shader pack is drawn.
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
     * @param light   the light coordinates the form is drawn with, which an outline that is lit takes
     * @param texture the texture of the form, whose transparency the shells follow when the style asks for it; may be {@code null}
     */
    public static void drawColor(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, int light, Link texture)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();

        try
        {
            draw(instance, stack, table, opacity, light, true, texture);
        }
        finally
        {
            saved.restore();
        }
    }

    /** Writes the depth of the outermost shell of each group where the body is not in front of it, and no color. */
    public static void drawDepth(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Link texture)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();

        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.enableCull();

        try
        {
            draw(instance, stack, table, 1F, LightmapTextureManager.MAX_LIGHT_COORDINATE, false, texture);
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
            saved.restore();
        }
    }

    private static void draw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, int light, boolean color, Link texture)
    {
        Model model = (Model) instance.model;

        /* Under a shader pack only a vanilla program goes through the pipeline of the pack (the one the body of the model uses),
         * with a white texture for its color; the own program would draw outside of it, and nothing would show */
        boolean pack = BBSRendering.useIrisWorldEntityShader(true);
        ShaderProgram program = pack ? GameRenderer.getRenderTypeEntityTranslucentCullProgram() : BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return;
        }

        int bound = RenderSystem.getShaderTexture(0);

        try
        {
            CubicRenderer.processRenderModel(new ShellRenderer(program, pack, instance, model, table, opacity, light, color, stack, texture), null, stack, model);
        }
        finally
        {
            /* The body is drawn with the texture it had bound before */
            RenderSystem.setShaderTexture(0, bound);
        }
    }

    /**
     * Draws the shell of each group with the matrix of the group, the same way the body draws its VAO: for a group, one draw per
     * layer of its limb, each at the distance of the layer.
     */
    private static final class ShellRenderer implements ICubicRenderer
    {
        private final ShaderProgram program;
        /** Whether the program is the vanilla one of a shader pack: no uniforms of its own, so the color is the one of the vertices. */
        private final boolean pack;
        private final ModelInstance instance;
        private final Model model;
        private final OutlineGeometryTable table;
        private final float opacity;
        private final int light;
        private final boolean color;
        private final Link texture;
        /** The matrix of the form: what the stack holds before the transform of any group. */
        private final Matrix4f base;

        private ShellRenderer(ShaderProgram program, boolean pack, ModelInstance instance, Model model, OutlineGeometryTable table, float opacity, int light, boolean color, MatrixStack stack, Link texture)
        {
            this.light = light;
            this.pack = pack;
            this.texture = texture;
            this.base = new Matrix4f(stack.peek().getPositionMatrix());
            this.program = program;
            this.instance = instance;
            this.model = model;
            this.table = table;
            this.opacity = opacity;
            this.color = color;
        }

        @Override
        public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
        {
            if (group.cubes.isEmpty())
            {
                return false;
            }

            /* The opacity of this limb alone (a Color Alpha modifier on a limb, a pose) fades its outline too; an invisible limb has none */
            float opacity = this.opacity * group.color.a;

            if (opacity <= 0F)
            {
                return false;
            }

            String limb = LimbTarget.boneId(group.id);
            List<OutlineGeometryLayer> layers = this.color ? this.table.drawOrder(limb) : this.outermost(limb);

            for (OutlineGeometryLayer layer : layers)
            {
                Map<ModelGroup, ModelVAO> shells = this.instance.getOutlineShells().get(this.model, layer.inflate(), this.filtersOf(layer.style()));
                ModelVAO shell = shells.get(group);

                if (shell != null)
                {
                    this.drawLayer(stack, shell, layer.style(), opacity);
                }
            }

            return false;
        }

        /** The faces that the style asks to leave out, with the texture the form is drawn with for its transparency. */
        private OutlineShellFilters filtersOf(OutlineGeometryStyle style)
        {
            return new OutlineShellFilters(style.minBlock(), style.omitInner(), style.alphaMask() ? this.texture : null, this.pack);
        }

        /** The depth pass only needs the shell that reaches farthest. */
        private List<OutlineGeometryLayer> outermost(String limb)
        {
            List<OutlineGeometryLayer> layers = this.table.layersOf(limb);

            return layers.isEmpty() ? layers : List.of(layers.get(layers.size() - 1));
        }

        /** The image the outline of a style reads: the one it names, or else the texture of the form; {@code null} when there is none. */
        private Link imageOf(OutlineGeometryStyle style)
        {
            return style.texture() != null ? style.texture() : this.texture;
        }

        /**
         * Binds the image of the outline in the first slot. A shader pack only does what its vanilla program does, which
         * multiplies the image by the color of the vertices: the Replace mode (and a form with no image) gets the white one.
         */
        private void bindImage(OutlineGeometryStyle style)
        {
            Link image = this.imageOf(style);
            boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;

            if (image != null && (textured || (!this.pack && style.alphaMask())))
            {
                BBSModClient.getTextures().bindTexture(image);
            }
            else if (this.pack)
            {
                RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }
        }

        private void drawLayer(MatrixStack stack, ModelVAO shell, OutlineGeometryStyle style, float opacity)
        {
            float[] color = {1F, 1F, 1F, 1F};
            boolean image = this.imageOf(style) != null;

            this.bindImage(style);

            if (this.color)
            {
                color = this.pack
                    ? OutlineGeometryPaint.flat(style, opacity, image)
                    : OutlineGeometryPaint.apply(this.program, style, opacity, () -> new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix()));

                if (color == null)
                {
                    return;
                }
            }
            else
            {
                OutlineGeometryPaint.plain(this.program);
            }

            if (!this.pack)
            {
                OutlineGeometryPaint.texture(this.program, style, image, !this.color);
                /* The depth pass never needs the light */
                OutlineGeometryPaint.lit(this.program, this.color && !style.luminous());
            }

            int light = this.color && !style.luminous() ? this.light : LightmapTextureManager.MAX_LIGHT_COORDINATE;

            /* Luminous under a shader pack: the redraw of the luminous paint of the color modifiers, if the program of the pack takes it;
             * a textured outline keeps the texture instead, since that redraw is one flat color */
            if (this.pack && this.color && style.luminous() && !(image && style.textureMode() != OutlineTextureMode.REPLACE) && MaskedModelColorPass.supportsRedraw(this.program))
            {
                SurfaceColor paint = new SurfaceColor(color[0], color[1], color[2], 1F, SpatialColorMask.DISABLED);
                MatrixStack root = new MatrixStack();
                float alpha = color[3];

                root.peek().getPositionMatrix().set(this.base);
                MaskedModelColorPass.renderSurface(paint, 3, ColorPassPlan.EMPTY, null, root, () -> this.program, ColorShaders.ENTITY, (selected) ->
                    ModelVAORenderer.render(selected.get(), shell, stack, 1F, 1F, 1F, alpha, light, OverlayTexture.DEFAULT_UV));

                return;
            }

            ModelVAORenderer.render(this.program, shell, stack, color[0], color[1], color[2], color[3], light, OverlayTexture.DEFAULT_UV);
        }
    }
}
