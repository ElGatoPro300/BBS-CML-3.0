package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.InverseView;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The silhouette of the body of a mob, for the outline of a mob that is not opaque. A translucent body does not hide the faces of the shell that stand behind it, so
 * they would show through it; the shell discards its fragments where this mask is set (the same mask the model form uses, {@link OutlineBodyMask}). A mob is drawn by the
 * game, so the body cannot be drawn into the mask: the boxes of its cuboids are (a box has the same silhouette as the shell that is seen from inside, at no
 * inflate), flat, with the own program. The holes of the texture are not cut out of it.
 */
final class OutlineMobMask
{
    private OutlineMobMask()
    {}

    /**
     * @param boxes the triangles of the boxes of the cuboids, as drawn (three floats a vertex)
     * @param count how many vertices
     * @return the id of the texture of the mask, or 0 when it could not be made
     */
    static int render(float[] boxes, int count)
    {
        ShaderProgram program = BBSShaders.getOutlineGeometry();

        if (program == null || count <= 0)
        {
            return 0;
        }

        return OutlineBodyMask.render(() ->
        {
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

            for (int i = 0; i < count; i++)
            {
                builder.vertex(boxes[i * 3], boxes[i * 3 + 1], boxes[i * 3 + 2])
                    .color(255, 255, 255, 255)
                    .texture(0F, 0F)
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                    .normal(0F, 1F, 0F);
            }

            BuiltBuffer built = builder.endNullable();

            if (built == null)
            {
                return;
            }

            GlUniform view = program.getUniform("ViewRotationMat");

            if (view != null)
            {
                view.set(InverseView.get());
            }

            OutlineGeometryPaint.plain(program);
            OutlineGeometryPaint.noTexture(program);
            OutlineGeometryPaint.lit(program, false);
            OutlineGeometryPaint.mask(program, false);

            RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> program);
            BufferRenderer.drawWithGlobalProgram(built);
        });
    }
}
