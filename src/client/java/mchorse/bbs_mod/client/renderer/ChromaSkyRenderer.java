package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.GameRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

/** Camera-facing chroma fallback for packs that generate their own sky. */
public final class ChromaSkyRenderer
{
    public static void renderBillboard()
    {
        float distance = BBSRendering.getChromaSkyBillboard();
        if (!BBSRendering.isChromaSkyEnabled() || distance <= 0F) return;
        Integer override = BBSRendering.getChromaSkyColorArgb();
        Color color = Color.rgba(override == null ? BBSSettings.chromaSkyColor.get() : override);
        PoseStack stack = new PoseStack();
        /* Cancel the active model-view transform: the quad is authored in view space. */
        stack.last().pose().set(RenderSystem.getModelViewMatrix()).invert();
        stack.translate(0F, 0F, -distance);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        float width = distance / Math.abs(projection.m00()) * 1.01F;
        float height = distance / Math.abs(projection.m11()) * 1.01F;
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        try
        {
            RenderSystem.enableDepthTest();
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            Draw.fillQuad(builder, stack, -width, -height, 0F, width, -height, 0F,
                width, height, 0F, -width, height, 0F, color.r, color.g, color.b, 1F);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(builder.end());
        }
        finally
        {
            if (!depth) RenderSystem.disableDepthTest();
        }
    }

    private ChromaSkyRenderer()
    {}
}
