package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.ModelViews;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.platform.ProjectionKind;
import mchorse.bbs_mod.platform.RenderTargets;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

/** The chroma sky with the packs that draw a sky of their own over the one of the game. */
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
        /* The backdrop must stay behind replays; never inherit whatever depth func the previous draw left. */
        try (RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            depth.prepare();
            BufferBuilder builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            Draw.fillQuad(builder, stack, -width, -height, 0F, width, -height, 0F,
                width, height, 0F, -width, height, 0F, color.r, color.g, color.b, 1F);
            Programs.use(Programs::positionColor);
            Meshes.draw(builder);
        }
    }

    /**
     * Puts the colour where the frame that a pack has just composed has nothing in front: the pack drew its own sky there.
     * It is a wall as far as the depth goes, so what was drawn in the world, the hand too, keeps its place.
     */
    public static void fillBehindPack()
    {
        if (!BBSRendering.isChromaSkyEnabled() || !BBSRendering.isIrisShadersEnabled())
        {
            return;
        }

        Color color = getActiveColor();

        try (RenderPassState state = new RenderPassState(); RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            RenderTargets.bindMain();
            depth.prepare();
            GlState.disableBlend();
            GlState.disableCull();
            DrawLook.setColor(1F, 1F, 1F, 1F);
            DrawLook.saveProjection();
            ProjectionKind.ORTHOGRAPHIC.set(DepthConvention.ortho(new Matrix4f(), -1F, 1F, -1F, 1F, 0F, 1F));
            ModelViews.pushIdentity();
            ModelViews.apply();

            try
            {
                BufferBuilder builder = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

                Draw.fillQuad(builder, new PoseStack(), -1F, -1F, -1F, 1F, -1F, -1F, 1F, 1F, -1F, -1F, 1F, -1F, color.r, color.g, color.b, 1F);
                Programs.use(Programs::positionColor);
                Meshes.draw(builder);
            }
            finally
            {
                ModelViews.pop();
                ModelViews.apply();
                DrawLook.restoreProjection();
            }
        }
    }

    private ChromaSkyRenderer()
    {}
}
