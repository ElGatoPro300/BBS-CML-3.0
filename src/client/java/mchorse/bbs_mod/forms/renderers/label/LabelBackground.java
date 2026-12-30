package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** The faces of the box behind a label. */
public final class LabelBackground
{
    private static final Identifier WHITE = new Identifier("textures/misc/white.png");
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
                consumer.texture(0F, 0F);
                consumer.overlay(OverlayTexture.DEFAULT_UV);
                consumer.light(LightmapTextureManager.MAX_LIGHT_COORDINATE);
                consumer.normal(0F, 0F, 1F);
            }

            consumer.next();
        }
    }

    /** A color is an image that is all white. The faintest one is seen too. */
    public static void drawHoled(BuiltBuffer built, HoleBatch batch)
    {
        ShaderProgram program = BBSShaders.getFlatImage();
        GlUniform least = program.getUniform("LeastAlpha");

        RenderSystem.setShaderTexture(0, WHITE);
        RenderSystem.setShader(BBSShaders::getFlatImage);
        least.set(0F);
        batch.during(program, () -> BufferRenderer.drawWithGlobalProgram(built));
        least.set(LEAST_ALPHA);
    }
}
