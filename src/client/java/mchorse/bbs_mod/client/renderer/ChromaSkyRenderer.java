package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/** Camera-facing chroma fallback for packs that generate their own sky. */
public final class ChromaSkyRenderer
{
    public static Color getActiveColor()
    {
        Integer override = BBSRendering.getChromaSkyColorArgb();

        return Color.rgba(override == null ? BBSSettings.chromaSkyColor.get() : override);
    }

    public static void renderBillboard()
    {
        float distance = BBSRendering.getChromaSkyBillboard();
        if (!BBSRendering.isChromaSkyEnabled() || distance <= 0F) return;
        Color color = getActiveColor();
        MatrixStack stack = new MatrixStack();
        /* Cancel the active model-view transform: the quad is authored in view space. */
        stack.peek().getPositionMatrix().set(RenderSystem.getModelViewMatrix()).invert();
        stack.translate(0F, 0F, -distance);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        float width = distance / Math.abs(projection.m00()) * 1.01F;
        float height = distance / Math.abs(projection.m11()) * 1.01F;
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        try
        {
            RenderSystem.enableDepthTest();
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            Draw.fillQuad(builder, stack, -width, -height, 0F, width, -height, 0F,
                width, height, 0F, -width, height, 0F, color.r, color.g, color.b, 1F);
            RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
            BufferRenderer.drawWithGlobalProgram(builder.end());
        }
        finally
        {
            if (!depth) RenderSystem.disableDepthTest();
        }
    }

    private ChromaSkyRenderer()
    {}
}
