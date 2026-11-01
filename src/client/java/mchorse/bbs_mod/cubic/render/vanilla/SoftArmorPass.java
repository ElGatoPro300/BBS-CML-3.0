package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.rendering.armor.SoftArmorLayers;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.forms.renderers.utils.ReversedWindingConsumer;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.Collections;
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
     * @param trim  the paletted trim texture of the piece, or {@code null}
     * @param glint whether the stack is enchanted
     */
    static void render(ModelPart part, PoseStack matrices, MultiBufferSource.BufferSource consumers, int light, float alpha, List<Surface> surfaces, PalettedTextureManager.Handle trim, boolean glint)
    {
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        if (SoftArmorDebug.ON)
        {
            SoftArmorDebug.log("live pass alpha={} cull(before)={}", alpha, cull);
        }

        /* The culled layers keep the culling state, they do not switch it on (see SoftArmorDeferred#replay). */
        GlStateManager._enableCull();

        try
        {
            renderLayers(part, matrices, consumers, light, alpha, surfaces, trim, glint);
        }
        finally
        {
            if (!cull)
            {
                GlStateManager._disableCull();
            }
        }
    }

    private static void renderLayers(ModelPart part, PoseStack matrices, MultiBufferSource.BufferSource consumers, int light, float alpha, List<Surface> surfaces, PalettedTextureManager.Handle trim, boolean glint)
    {
        boolean depth = SoftArmorPolicy.writesDepth(alpha);

        for (SoftArmorPolicy.Layer layer : SoftArmorPolicy.Layer.values())
        {
            if (layer == SoftArmorPolicy.Layer.GLINT || (layer.isTrim() && trim == null))
            {
                continue;
            }

            for (Surface surface : layer.isBase() ? surfaces : Collections.<Surface>singletonList(null))
            {
                drawShell(part, matrices, consumer(layer, consumers, surface, trim, alpha, depth), light, layer);
                consumers.endBatch();
                RecolorVertexConsumer.clearActiveColor();
            }
        }

        if (glint && SoftArmorPolicy.glintVisible(alpha))
        {
            glintColor(alpha);

            try
            {
                for (Surface surface : surfaces)
                {
                    drawShell(part, matrices, consumer(SoftArmorPolicy.Layer.GLINT, consumers, surface, null, alpha, depth), light, SoftArmorPolicy.Layer.GLINT);
                    consumers.endBatch();
                }
            }
            finally
            {
                ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
            }
        }
    }

    /** The consumer that writes the vertices of {@code layer} into its own render layer. */
    static VertexConsumer consumer(SoftArmorPolicy.Layer layer, MultiBufferSource.BufferSource consumers, Surface surface, PalettedTextureManager.Handle trim, float alpha, boolean depthWrite)
    {
        VertexConsumer consumer = switch (layer)
        {
            case TRIM_INNER, TRIM_OUTER -> tinted(trim.wrap(consumers.getBuffer(SoftArmorLayers.trim(trim.textureLocation(), depthWrite))), 1F, 1F, 1F, alpha);
            case BASE_BACK, BASE_FRONT -> tinted(consumers.getBuffer(SoftArmorLayers.base(surface.texture(), depthWrite)), surface.red(), surface.green(), surface.blue(), alpha);
            case GLINT -> consumers.getBuffer(SoftArmorLayers.glint(surface.texture()));
        };

        return layer != SoftArmorPolicy.Layer.GLINT && layer.reversesWinding() ? new ReversedWindingConsumer(consumer) : consumer;
    }

    /** Whether a layer is drawn once per texture of the armor (the base and the glint, which uses the texture as its mask). */
    static boolean perSurface(SoftArmorPolicy.Layer layer)
    {
        return layer.isBase() || layer == SoftArmorPolicy.Layer.GLINT;
    }

    /** The glint layer has no vertex color: its strength is the shader color at the draw. Restore it after. */
    static void glintColor(float alpha)
    {
        float factor = SoftArmorPolicy.glintFactor(alpha);

        ShaderDrawScope.setColor(factor, factor, factor, 1F);
    }

    private static VertexConsumer tinted(VertexConsumer consumer, float red, float green, float blue, float alpha)
    {
        return new RecolorVertexConsumer(consumer, new Color(red, green, blue, alpha));
    }

    private static void drawShell(ModelPart part, PoseStack matrices, VertexConsumer consumer, int light, SoftArmorPolicy.Layer layer)
    {
        matrices.pushPose();
        matrices.scale(layer.scale(), layer.scale(), layer.scale());
        part.render(matrices, consumer, light, OverlayTexture.NO_OVERLAY);
        matrices.popPose();
    }
}
