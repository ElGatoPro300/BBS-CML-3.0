package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.rendering.armor.SoftArmorLayers;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.forms.renderers.utils.ReversedWindingConsumer;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

/**
 * One piece of armor drawn on a soft form: the trim seen from inside, the
 * armor, the trim seen from outside, then the glint, each as its own draw of
 * its own render layer (a layer is never switched in the middle of a mesh).
 * The order is {@link SoftArmorPolicy.Layer}. This is the live, unsorted pass;
 * {@link SoftArmorDeferred} queues the same layers per cube.
 */
final class SoftArmorPass
{
    private SoftArmorPass()
    {}

    /** A texture of the armor and the tint it is drawn with (dye on the base layer, none on the overlay). */
    record Surface(Identifier texture, float red, float green, float blue)
    {}

    /**
     * @param trim  the trim sprite of the piece, or {@code null}
     * @param glint whether the stack is enchanted
     */
    static void render(ModelPart part, MatrixStack matrices, VertexConsumerProvider.Immediate consumers, int light, float alpha, List<Surface> surfaces, Sprite trim, boolean glint)
    {
        boolean depth = SoftArmorPolicy.writesDepth(alpha);

        if (trim != null)
        {
            drawShell(part, matrices, consumer(SoftArmorPolicy.Layer.TRIM_INNER, consumers, null, trim, alpha, depth), light, SoftArmorPolicy.Layer.TRIM_INNER);
            consumers.draw();
        }

        for (Surface surface : surfaces)
        {
            drawShell(part, matrices, consumer(SoftArmorPolicy.Layer.BASE, consumers, surface, null, alpha, depth), light, SoftArmorPolicy.Layer.BASE);
            consumers.draw();
        }

        if (trim != null)
        {
            drawShell(part, matrices, consumer(SoftArmorPolicy.Layer.TRIM_OUTER, consumers, null, trim, alpha, depth), light, SoftArmorPolicy.Layer.TRIM_OUTER);
            consumers.draw();
        }

        if (glint && SoftArmorPolicy.glintVisible(alpha))
        {
            glintColor(alpha);

            try
            {
                drawShell(part, matrices, consumer(SoftArmorPolicy.Layer.GLINT, consumers, null, null, alpha, depth), light, SoftArmorPolicy.Layer.GLINT);
                consumers.draw();
            }
            finally
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
        }
    }

    /** The consumer that writes the vertices of {@code layer} into its own render layer. */
    static VertexConsumer consumer(SoftArmorPolicy.Layer layer, VertexConsumerProvider.Immediate consumers, Surface surface, Sprite trim, float alpha, boolean depthWrite)
    {
        return switch (layer)
        {
            case TRIM_INNER -> new ReversedWindingConsumer(tinted(trim.getTextureSpecificVertexConsumer(consumers.getBuffer(SoftArmorLayers.trim(depthWrite))), 1F, 1F, 1F, alpha));
            case TRIM_OUTER -> tinted(trim.getTextureSpecificVertexConsumer(consumers.getBuffer(SoftArmorLayers.trim(depthWrite))), 1F, 1F, 1F, alpha);
            case BASE -> tinted(consumers.getBuffer(SoftArmorLayers.base(surface.texture(), depthWrite)), surface.red(), surface.green(), surface.blue(), alpha);
            case GLINT -> consumers.getBuffer(SoftArmorLayers.glint());
        };
    }

    /** The glint layer has no vertex color: its strength is the shader color at the draw. Restore it after. */
    static void glintColor(float alpha)
    {
        float factor = SoftArmorPolicy.glintFactor(alpha);

        RenderSystem.setShaderColor(factor, factor, factor, 1F);
    }

    private static VertexConsumer tinted(VertexConsumer consumer, float red, float green, float blue, float alpha)
    {
        return new RecolorVertexConsumer(consumer, new Color(red, green, blue, alpha));
    }

    private static void drawShell(ModelPart part, MatrixStack matrices, VertexConsumer consumer, int light, SoftArmorPolicy.Layer layer)
    {
        matrices.push();
        matrices.scale(layer.scale(), layer.scale(), layer.scale());
        part.render(matrices, consumer, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }
}
