package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.RenderClock;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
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
     * @param texture the texture of the form, whose transparency the shells follow when the style asks for it; may be {@code null}
     */
    public static void drawColor(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, Link texture)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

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
            draw(instance, stack, table, opacity, true, texture);
        }
        finally
        {
            restore(cull, blend, depthTest, depthFunc, depthMask);
        }
    }

    /** Writes the depth of the outermost shell of each group where the body is not in front of it, and no color. */
    public static void drawDepth(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Link texture)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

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
            draw(instance, stack, table, 1F, false, texture);
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
            restore(cull, blend, depthTest, depthFunc, depthMask);
        }
    }

    private static void draw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, boolean color, Link texture)
    {
        Model model = (Model) instance.model;

        CubicRenderer.processRenderModel(new ShellRenderer(BBSShaders.getOutlineGeometry(), instance, model, table, opacity, color, stack, texture), null, stack, model);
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

    /**
     * Draws the shell of each group with the matrix of the group, the same way the body draws its VAO: for a group, one draw per
     * layer of its limb, each at the distance of the layer.
     */
    private static final class ShellRenderer implements ICubicRenderer
    {
        private final ShaderProgram program;
        private final ModelInstance instance;
        private final Model model;
        private final OutlineGeometryTable table;
        private final float opacity;
        private final boolean color;
        private final Link texture;
        /** The matrix of the form: what the stack holds before the transform of any group. */
        private final Matrix4f base;

        private ShellRenderer(ShaderProgram program, ModelInstance instance, Model model, OutlineGeometryTable table, float opacity, boolean color, MatrixStack stack, Link texture)
        {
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

            String limb = LimbTarget.boneId(group.id);
            List<OutlineGeometryLayer> layers = this.color ? this.table.drawOrder(limb) : this.outermost(limb);

            for (OutlineGeometryLayer layer : layers)
            {
                Map<ModelGroup, ModelVAO> shells = this.instance.getOutlineShells().get(this.model, layer.inflate(), this.filtersOf(layer.style()));
                ModelVAO shell = shells.get(group);

                if (shell != null)
                {
                    this.drawLayer(stack, shell, layer.style());
                }
            }

            return false;
        }

        /** The faces that the style asks to leave out, with the texture the form is drawn with for its transparency. */
        private OutlineShellFilters filtersOf(OutlineGeometryStyle style)
        {
            return new OutlineShellFilters(style.minBlock(), style.omitInner(), style.alphaMask() ? this.texture : null);
        }

        /** The depth pass only needs the shell that reaches farthest. */
        private List<OutlineGeometryLayer> outermost(String limb)
        {
            List<OutlineGeometryLayer> layers = this.table.layersOf(limb);

            return layers.isEmpty() ? layers : List.of(layers.get(layers.size() - 1));
        }

        private void drawLayer(MatrixStack stack, ModelVAO shell, OutlineGeometryStyle style)
        {
            float r = 1F;
            float g = 1F;
            float b = 1F;
            float a = 1F;

            if (this.color)
            {
                boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
                boolean rainbow = style.mode() == OutlineGeometryColorMode.RAINBOW;

                this.setInt("Mode", faces ? 1 : rainbow ? 2 : 0);

                if (rainbow)
                {
                    /* The rainbow has the color of the shader; the alpha of the main color and the opacity of the form are the draw's */
                    a = (style.color() >>> 24) / 255F * this.opacity;

                    if (a <= 0F)
                    {
                        return;
                    }

                    /* The frame of the modifier (it stops when the timeline does and an export is the same every time), or the wall clock */
                    this.setFloat("Seconds", style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F);
                    this.setQuad("Rainbow", style.rainbowSpeed(), style.rainbowScale(), style.rainbowGradient() ? 1F : 0F, (float) (style.rainbowPhase() - Math.floor(style.rainbowPhase())));

                    /* The position in the model only matters with the gradient */
                    if (style.rainbowGradient())
                    {
                        this.setMatrix("GroupToModel", new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix()));
                    }
                }
                else if (faces)
                {
                    /* The sides carry their own colors; the opacity of the form is the alpha of the draw */
                    for (OutlineFace face : OutlineFace.values())
                    {
                        int argb = style.faces().get(face);

                        this.setColor("FaceColor" + face.ordinal(), (argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, (argb >>> 24) / 255F);
                    }

                    a = this.opacity;
                }
                else
                {
                    int argb = style.color();

                    r = (argb >> 16 & 255) / 255F;
                    g = (argb >> 8 & 255) / 255F;
                    b = (argb & 255) / 255F;
                    a = (argb >>> 24) / 255F * this.opacity;

                    if (a <= 0F)
                    {
                        return;
                    }
                }
            }
            else
            {
                this.setInt("Mode", 0);
            }

            ModelVAORenderer.render(this.program, shell, stack, r, g, b, a, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
        }

        private void setInt(String name, int value)
        {
            GlUniform uniform = this.program.getUniform(name);

            if (uniform != null)
            {
                uniform.set(value);
            }
        }

        private void setFloat(String name, float value)
        {
            GlUniform uniform = this.program.getUniform(name);

            if (uniform != null)
            {
                uniform.set(value);
            }
        }

        private void setQuad(String name, float x, float y, float z, float w)
        {
            GlUniform uniform = this.program.getUniform(name);

            if (uniform != null)
            {
                uniform.set(x, y, z, w);
            }
        }

        private void setMatrix(String name, Matrix4f matrix)
        {
            GlUniform uniform = this.program.getUniform(name);

            if (uniform != null)
            {
                uniform.set(matrix);
            }
        }

        private void setColor(String name, float r, float g, float b, float a)
        {
            GlUniform uniform = this.program.getUniform(name);

            if (uniform != null)
            {
                uniform.set(r, g, b, a);
            }
        }
    }
}
