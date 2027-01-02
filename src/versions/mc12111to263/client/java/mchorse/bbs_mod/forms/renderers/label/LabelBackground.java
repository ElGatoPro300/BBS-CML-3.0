package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The faces of the box behind a label. */
public final class LabelBackground
{
    /** Its own one: the game has none since 1.21.11. */
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "textures/block/white.png");

    private LabelBackground()
    {}

    /** @param holed whether what it is written to has all that the vertices of an entity have, for the holes of a dissolve to be in one of them */
    public static void writeQuad(VertexConsumer consumer, Matrix4f matrix, float[] corners, Color color, boolean holed)
    {
        for (int i = 0; i < corners.length; i += 2)
        {
            consumer.addVertex(matrix, corners[i], corners[i + 1], 0F);
            consumer.setColor(color.r, color.g, color.b, color.a);

            if (holed)
            {
                consumer.setUv(0F, 0F);
                consumer.setOverlay(OverlayTexture.NO_OVERLAY);
                consumer.setLight(LightTexture.FULL_BRIGHT);
                consumer.setNormal(0F, 0F, 1F);
            }
        }
    }

    /** A color is an image that is all white. The faintest one is seen too. */
    public static void drawHoled(MeshData built, HoleBatch batch)
    {
        ShaderDrawScope.setShaderTexture(0, WHITE);
        batch.during(BBSPrograms.getFlatColor(), () -> ImmediateDraw.draw(built, BBSShaders.flatColorPipeline, BBSPrograms.getFlatColor()));
    }
}
