package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidSurface;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/** A complete material/geometry draw independent of the form's temporary animation Values. */
public final class FluidMeshRenderer
{
    private FluidMeshRenderer()
    {}

    public static void draw(
        FluidSurface surface,
        MatrixStack stack,
        Supplier<ShaderProgram> shader,
        int overlay,
        int light,
        Link texture,
        Color color,
        boolean sphere,
        boolean picking
    )
    {
        draw(surface, stack, shader, overlay, light, texture, color, sphere, picking, false);
    }

    /** @param queued whether the draw is replayed from the soft queue, which sets the depth mask of the entry itself */
    public static void draw(FluidSurface surface, MatrixStack stack, Supplier<ShaderProgram> shader, int overlay,
        int light, Link texture, Color color, boolean sphere, boolean picking, boolean queued)
    {
        try (RenderPassState state = new RenderPassState())
        {
            if (texture == null || BBSModClient.getTextures().getTexture(texture) == null)
            {
                texture = Link.assets("textures/fluid.png");
            }

            BBSModClient.getTextures().bindTexture(texture);
            FormLighting.get().entity();

            ShaderProgram program = shader.get();
            GlStateManager._enableDepthTest();

            if (!queued)
            {
                GlStateManager._depthMask(true);
            }

            if (sphere)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }

            if (picking)
            {
                GlStateManager._disableBlend();
            }
            else
            {
                GlStateManager._enableBlend();
                GlStateManager._blendFuncSeparate(770, 771, 1, 0);
            }

            float red = FluidParameters.finite(color.r, 1F, 0F, 1F);
            float green = FluidParameters.finite(color.g, 1F, 0F, 1F);
            float blue = FluidParameters.finite(color.b, 1F, 0F, 1F);
            float alpha = FluidParameters.finite(color.a, 1F, 0F, 1F);

            BufferBuilder builder = Tessellator.getInstance().begin(
                VertexFormat.DrawMode.TRIANGLES,
                VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL
            );
            Vector3f normal = new Vector3f();

            for (int vertex : surface.indices())
            {
                int i = vertex * 3;
                normal.set(surface.normals()[i], surface.normals()[i + 1], surface.normals()[i + 2]);
                /* Preserve readable surface relief even when the native pass has no directional lights. */
                float shade = sphere || picking ? 1F : Math.max(0.3F,
                    Math.min(1.5F, 0.82F + 0.18F * Math.abs(normal.y) + 1.1F * normal.x + 0.7F * normal.z));
                normal.mul(stack.peek().getNormalMatrix()).normalize();

                builder.vertex(stack.peek().getPositionMatrix(), surface.positions()[i], surface.positions()[i + 1], surface.positions()[i + 2])
                    .color(Math.min(1F, red * shade), Math.min(1F, green * shade), Math.min(1F, blue * shade), alpha)
                    .texture(surface.uv()[vertex * 2], surface.uv()[vertex * 2 + 1])
                    .overlay(overlay)
                    .light(light)
                    .normal(normal.x, normal.y, normal.z);
            }

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                ImmediateDraw.draw(built, BBSShaders.pipelineOf(program), program, !picking);
            }
        }
    }
}
