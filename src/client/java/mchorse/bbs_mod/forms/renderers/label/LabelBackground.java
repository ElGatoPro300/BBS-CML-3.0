package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.platform.BuiltMesh;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.platform.Vertices;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import org.joml.Matrix4f;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The faces of the box behind a label. */
public final class LabelBackground
{
    private static final ResourceLocation WHITE = Ids.of("minecraft", "textures/misc/white.png");
    /** What the program leaves out of an image is under this, as the one of the game does. */
    private static final float LEAST_ALPHA = 0.1F;

    private LabelBackground()
    {}

    /** @param holed whether what it is written to has all that the vertices of an entity have, for the holes of a dissolve to be in one of them */
    public static void writeQuad(VertexConsumer consumer, Matrix4f matrix, float[] corners, Color color, boolean holed)
    {
        for (int i = 0; i < corners.length; i += 2)
        {
            Vertices.position(consumer, matrix, corners[i], corners[i + 1], 0F);
            Vertices.color(consumer, color.r, color.g, color.b, color.a);

            if (holed)
            {
                Vertices.texture(consumer, 0F, 0F);
                Vertices.overlay(consumer, OverlayTexture.NO_OVERLAY);
                Vertices.light(consumer, LightTexture.FULL_BRIGHT);
                Vertices.normal(consumer, 0F, 0F, 1F);
            }

            Vertices.end(consumer);
        }
    }

    /** A color is an image that is all white. The faintest one is seen too. */
    public static void drawHoled(BuiltMesh built, HoleBatch batch)
    {
        GpuProgram program = BBSPrograms.getFlatImage();
        Uniform least = program.bbs$uniform("LeastAlpha");

        RenderSystem.setShaderTexture(0, WHITE);
        Programs.use(BBSPrograms::getFlatImage);
        least.set(0F);
        batch.during(program, () -> Meshes.draw(built));
        least.set(LEAST_ALPHA);
    }
}
