package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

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
        PoseStack stack = new PoseStack();
        /* Cancel the active model-view transform: the quad is authored in view space. */
        stack.last().pose().set(RenderSystem.getModelViewMatrix()).invert();
        stack.translate(0F, 0F, -distance);
        Matrix4f projection = DrawLook.getProjection();
        float width = distance / Math.abs(projection.m00()) * 1.01F;
        float height = distance / Math.abs(projection.m11()) * 1.01F;
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        try
        {
            GlState.enableDepthTest();
            BufferBuilder builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            Draw.fillQuad(builder, stack, -width, -height, 0F, width, -height, 0F,
                width, height, 0F, -width, height, 0F, color.r, color.g, color.b, 1F);
            Programs.use(Programs::positionColor);
            Meshes.draw(builder);
        }
        finally
        {
            if (!depth) GlState.disableDepthTest();
        }
    }

    private ChromaSkyRenderer()
    {}
}
