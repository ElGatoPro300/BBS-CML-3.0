package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexFormat;

/**
 * The colour effects and glints that reach one element of a rope (its strip, or a bobber) by render
 * layer. An element that nothing reaches keeps its own draw; a reached one is drawn as a textured
 * strip with the program of the entities, which the effects know how to paint.
 */
final class RopePaint
{
    private static final RopePaint NONE = new RopePaint(ColorPassPlan.EMPTY, null);

    private final ColorPassPlan plan;
    private final GlintTable glint;

    private RopePaint(ColorPassPlan plan, GlintTable glint)
    {
        this.plan = plan;
        this.glint = glint;
    }

    /**
     * @param element the render layers of the element
     * @param thread  whether it is a thread, too thin for the glint of the game to show as it blends
     */
    static RopePaint of(Form form, RenderLayerSet element, boolean thread)
    {
        ColorPassPlan plan = VanillaFormColorPass.wholePlanOf(form).forElement(element);
        GlintTable table = GlintModifierPlans.tableOf(form);
        GlintTable glint = table == null ? null : table.forElement(element).onRope(thread);

        if (glint != null && glint.isEmpty())
        {
            glint = null;
        }

        return plan.isEmpty() && glint == null ? NONE : new RopePaint(plan, glint);
    }

    /** @return the opacity of the element after the alphas of the colour effects */
    float alpha(float opacity)
    {
        return this.plan.alphaOfForm(opacity);
    }

    /** @return whether the element has to be drawn through {@link #draw}; the shadow pass of a pack only takes its opacity */
    boolean paints()
    {
        return !BBSRendering.isIrisShadowPass() && (this.glint != null || !this.plan.forLimb(null).isEmpty());
    }

    /**
     * @param texture the picture of the element, white for one without
     * @param matrix  what the points of the strip are multiplied by, {@code null} for none
     * @param light   the light of the element, for what asks for one light for all of it
     * @param opacity the opacity the element is drawn with, which fades the glint
     */
    void draw(RopeStrip strip, Identifier texture, Matrix4f matrix, int light, float opacity)
    {
        MatrixStack root = new MatrixStack();

        if (matrix != null)
        {
            root.peek().getPositionMatrix().set(matrix);
        }

        ColorBounds bounds = strip.bounds();

        /* The layer of the game for the entities that blend: it keeps its own state, which is put back when it is drawn */
        VanillaFormColorPass.run(this.plan.forLimb(null).visibleIn(bounds), bounds, root, Color.white(), light, (program, shade, illumination) ->
        {
            RenderLayer layer = RenderLayers.entityTranslucent(texture);
            BufferBuilder builder = Tessellator.getInstance().begin(layer.getDrawMode(), layer.getVertexFormat());

            emit(builder, strip, layer.getVertexFormat(), matrix, shade, illumination == light ? -1 : illumination);
            Draw.flush(builder, layer);
        });
    }

    /**
     * @param shade what the colors of the strip are multiplied by, {@code null} for white (the glint takes no color of the element)
     * @param light one light for all the strip, or -1 for the one of each vertex
     */
    private static void emit(BufferBuilder builder, RopeStrip strip, VertexFormat format, Matrix4f matrix, Color shade, int light)
    {
        Matrix4f place = matrix == null ? new Matrix4f() : matrix;

        for (int i = 2; i < strip.size(); i++)
        {
            int color = shade == null ? -1 : shaded(strip.color(i), shade);

            for (int vertex = i - 2; vertex <= i; vertex++)
            {
                vertex(builder, format, place, strip, vertex, color, light < 0 ? strip.light(vertex) : light);
            }
        }

    }

    private static void vertex(VertexConsumer builder, VertexFormat format, Matrix4f matrix, RopeStrip strip, int i, int color, int light)
    {
        VertexConsumer vertex = builder.vertex(matrix, strip.x(i), strip.y(i), strip.z(i));

        if (format == VertexFormats.POSITION_TEXTURE_LIGHT_COLOR)
        {
            vertex.texture(strip.u(i), strip.v(i)).light(light).color(color);
        }
        else if (format == VertexFormats.POSITION_TEXTURE_COLOR)
        {
            vertex.texture(strip.u(i), strip.v(i)).color(color);
        }
        else
        {
            vertex.color(color).texture(strip.u(i), strip.v(i)).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(0F, 1F, 0F);
        }
    }

    private static int shaded(int argb, Color shade)
    {
        int a = Math.round((argb >>> 24) * MathUtils.clamp(shade.a, 0F, 1F));
        int r = Math.round((argb >> 16 & 0xFF) * MathUtils.clamp(shade.r, 0F, 1F));
        int g = Math.round((argb >> 8 & 0xFF) * MathUtils.clamp(shade.g, 0F, 1F));
        int b = Math.round((argb & 0xFF) * MathUtils.clamp(shade.b, 0F, 1F));

        return a << 24 | r << 16 | g << 8 | b;
    }
}
