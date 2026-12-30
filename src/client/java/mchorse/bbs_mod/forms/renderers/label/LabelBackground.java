package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

/** The faces of the box behind a label. */
public final class LabelBackground
{
    private static final Identifier WHITE = Identifier.ofVanilla("textures/misc/white.png");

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
        }
    }

    /** A color is an image that is all white. The faintest one is seen too. */
    public static void drawHoled(BuiltBuffer built, HoleBatch batch)
    {
        ShaderDrawScope.setShaderTexture(0, WHITE);
        batch.during(BBSShaders.getFlatColor(), () -> ImmediateDraw.draw(built, BBSShaders.flatColorPipeline, BBSShaders.getFlatColor()));
    }
}
