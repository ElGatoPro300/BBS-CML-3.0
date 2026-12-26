package mchorse.bbs_mod.forms.renderers.strip;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Supplier;

/**
 * The colour effects and glints that reach one thing drawn as a strip (a rope, a bobber, some motion lines) by render
 * layer. It is drawn as a textured strip with the program of the entities, which the effects know how to paint; a rope
 * that nothing reaches keeps a draw of its own.
 */
public final class StripPaint
{
    /** Nothing reaches it. */
    public static final StripPaint NONE = new StripPaint(ColorPassPlan.EMPTY, null);

    private final ColorPassPlan plan;
    private final GlintTable glint;

    private StripPaint(ColorPassPlan plan, GlintTable glint)
    {
        this.plan = plan;
        this.glint = glint;
    }

    /**
     * @param element the render layers of the element
     * @param thread  whether it is as thin as a thread, too thin for the glint of the game to show as it blends
     */
    public static StripPaint of(Form form, RenderLayerSet element, boolean thread)
    {
        ColorPassPlan plan = VanillaFormColorPass.wholePlanOf(form).forElement(element);
        GlintTable table = GlintModifierPlans.tableOf(form);
        GlintTable glint = table == null ? null : table.forElement(element).onRope(thread);

        if (glint != null && glint.isEmpty())
        {
            glint = null;
        }

        return plan.isEmpty() && glint == null ? NONE : new StripPaint(plan, glint);
    }

    /** @return the opacity of the element after the alphas of the colour effects */
    public float alpha(float opacity)
    {
        return this.plan.alphaOfForm(opacity);
    }

    /** @return whether the element has to be drawn through {@link #draw}; the shadow pass of a pack only takes its opacity */
    public boolean paints()
    {
        return !BBSRendering.isIrisShadowPass() && (this.glint != null || !this.plan.forLimb(null).isEmpty());
    }

    /** Draws a strip whose triangles have one color each, with the program of the game. */
    public void draw(RenderStrip strip, int texture, Matrix4f matrix, int light, float opacity)
    {
        this.draw(strip, texture, matrix, light, opacity, GameRenderer::getRenderTypeEntityTranslucentProgram, false);
    }

    /**
     * @param texture the picture of the element, white for one without
     * @param matrix  what the points of the strip are multiplied by, {@code null} for none
     * @param light   the light of the element, for what asks for one light for all of it
     * @param opacity the opacity the element is drawn with, which fades the glint
     * @param plain   the program where no effect has one of its own
     * @param smooth  as in {@link StripDraw#emit}
     */
    public void draw(RenderStrip strip, int texture, Matrix4f matrix, int light, float opacity, Supplier<ShaderProgram> plain, boolean smooth)
    {
        MatrixStack root = new MatrixStack();

        if (matrix != null)
        {
            root.peek().getPositionMatrix().set(matrix);
        }

        ColorBounds bounds = strip.bounds();

        StripDraw.asEntity(() ->
        {
            VanillaFormColorPass.run(this.plan.forLimb(null).visibleIn(bounds), bounds, root, Color.white(), light, plain, (program, shade, illumination) ->
            {
                ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

                RenderSystem.setShaderTexture(0, texture);
                RenderSystem.setShader(() -> effect != null ? effect : plain.get());
                StripDraw.emit(strip, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, matrix, shade, illumination == light ? -1 : illumination, smooth);
            });

            if (this.glint != null)
            {
                GlintModelPass.render(this.glint, opacity, GlintFamily.ENTITY, null, root, texture, light, (program, tint, illumination) ->
                {
                    MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
                    RenderSystem.setShader(program);
                    StripDraw.emit(strip, program.get().getFormat(), matrix, null, illumination, false);
                });
            }
        });
    }
}
