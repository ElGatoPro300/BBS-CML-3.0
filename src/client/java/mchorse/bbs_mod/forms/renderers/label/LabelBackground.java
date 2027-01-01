package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import org.joml.Matrix4f;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The faces of the box behind a label. */
public final class LabelBackground
{
    private static final ResourceLocation WHITE = new ResourceLocation("textures/misc/white.png");
    /** What the program leaves out of an image is under this, as the one of the game does. */
    private static final float LEAST_ALPHA = 0.1F;

    private LabelBackground()
    {}

    /** @param holed whether what it is written to has all that the vertices of an entity have, for the holes of a dissolve to be in one of them */
    public static void writeQuad(VertexConsumer consumer, Matrix4f matrix, float[] corners, Color color, boolean holed)
    {
        for (int i = 0; i < corners.length; i += 2)
        {
            consumer.vertex(matrix, corners[i], corners[i + 1], 0F);
            consumer.color(color.r, color.g, color.b, color.a);

            if (holed)
            {
                consumer.uv(0F, 0F);
                consumer.overlayCoords(OverlayTexture.NO_OVERLAY);
                consumer.uv2(LightTexture.FULL_BRIGHT);
                consumer.normal(0F, 0F, 1F);
            }

            consumer.endVertex();
        }
    }

    /** A color is an image that is all white. The faintest one is seen too. */
    public static void drawHoled(RenderedBuffer built, HoleBatch batch)
    {
        ShaderInstance program = BBSShaders.getFlatImage();
        Uniform least = program.getUniform("LeastAlpha");

        RenderSystem.setShaderTexture(0, WHITE);
        RenderSystem.setShader(BBSShaders::getFlatImage);
        least.set(0F);
        batch.during(program, () -> BufferUploader.drawWithShader(built));
        least.set(LEAST_ALPHA);
    }
}
