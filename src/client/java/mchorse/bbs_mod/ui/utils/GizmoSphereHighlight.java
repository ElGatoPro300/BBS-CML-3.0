package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Projects the gizmo trackball sphere to screen space and renders its frosted overlay
 * and offscreen hover highlight mask.
 */
final class GizmoSphereHighlight
{
    private final StencilFormFramebuffer sphereHighlight = new StencilFormFramebuffer();
    private final Matrix4f lastMaskMatrix = new Matrix4f();
    private final Matrix4f lastMaskProjection = new Matrix4f();
    private int lastMaskX;
    private int lastMaskY;
    private int lastMaskW;
    private int lastMaskH;
    private boolean maskValid;

    boolean computeScreenCenter(
        boolean hasLastSphereMatrix,
        Matrix4f lastSphereMatrix,
        Matrix4f projection,
        float areaX,
        float areaY,
        float areaW,
        float areaH,
        Vector2f out
    )
    {
        return this.projectSpherePoint(hasLastSphereMatrix, lastSphereMatrix, projection, areaX, areaY, areaW, areaH, 0F, 0F, 0F, out);
    }

    float computeScreenRadius(
        boolean hasLastSphereMatrix,
        Matrix4f lastSphereMatrix,
        float lastSphereLocalRadius,
        Matrix4f projection,
        float areaX,
        float areaY,
        float areaW,
        float areaH
    )
    {
        if (!hasLastSphereMatrix || lastSphereLocalRadius <= 0F)
        {
            return 0F;
        }

        Vector2f center = new Vector2f();

        if (!this.computeScreenCenter(hasLastSphereMatrix, lastSphereMatrix, projection, areaX, areaY, areaW, areaH, center))
        {
            return 0F;
        }

        float r = lastSphereLocalRadius;
        float[] xs = {r, 0F, 0F};
        float[] ys = {0F, r, 0F};
        float[] zs = {0F, 0F, r};
        float maxSq = 0F;

        for (int i = 0; i < 3; i++)
        {
            Vector2f edge = new Vector2f();

            if (!this.projectSpherePoint(hasLastSphereMatrix, lastSphereMatrix, projection, areaX, areaY, areaW, areaH, xs[i], ys[i], zs[i], edge))
            {
                continue;
            }

            float dx = edge.x - center.x;
            float dy = edge.y - center.y;
            float d = dx * dx + dy * dy;

            if (d > maxSq)
            {
                maxSq = d;
            }
        }

        return (float) Math.sqrt(maxSq);
    }

    void renderHighlight(
        UIContext context,
        Matrix4f projection,
        Area area,
        boolean hasLastSphereMatrix,
        Matrix4f lastSphereMatrix,
        float lastSphereLocalRadius,
        GizmoRings rings
    )
    {
        Vector2f center = new Vector2f();

        if (!this.computeScreenCenter(hasLastSphereMatrix, lastSphereMatrix, projection, area.x, area.y, area.w, area.h, center))
        {
            return;
        }

        float radius = this.computeScreenRadius(hasLastSphereMatrix, lastSphereMatrix, lastSphereLocalRadius, projection, area.x, area.y, area.w, area.h);

        if (radius <= 0F)
        {
            return;
        }

        int margin = 4;
        int rectX = Math.max(area.x, (int) Math.floor(center.x - radius) - margin);
        int rectY = Math.max(area.y, (int) Math.floor(center.y - radius) - margin);
        int rectEndX = Math.min(area.ex(), (int) Math.ceil(center.x + radius) + margin);
        int rectEndY = Math.min(area.ey(), (int) Math.ceil(center.y + radius) + margin);
        int rw = rectEndX - rectX;
        int rh = rectEndY - rectY;

        if (rw <= 0 || rh <= 0)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        int fbWidth = context.menu instanceof DetachedPanelMenu detached
            ? detached.getWindow().getViewport().pixelWidth()
            : mc.getWindow().getFramebufferWidth();
        float pixelScale = fbWidth / (float) Math.max(1, context.menu.width);
        int pw = Math.max(1, Math.min(512, Math.round(rw * pixelScale)));
        int ph = Math.max(1, Math.min(512, Math.round(rh * pixelScale)));
        float scaleX = pw / (float) rw;
        float scaleY = ph / (float) rh;

        Texture texture;

        try (RenderPassState state = new RenderPassState())
        {
            this.sphereHighlight.setup(Link.bbs("gizmo_sphere_highlight"));
            texture = this.sphereHighlight.getFramebuffer().getMainTexture();

            if (texture.width < pw || texture.height < ph)
            {
                this.sphereHighlight.resize(Math.max(texture.width, pw), Math.max(texture.height, ph));
            }
        }

        boolean moved = !this.maskValid
            || this.lastMaskX != rectX || this.lastMaskY != rectY
            || this.lastMaskW != pw || this.lastMaskH != ph
            || !this.lastMaskMatrix.equals(lastSphereMatrix)
            || !this.lastMaskProjection.equals(projection);

        if (moved)
        {
            context.batcher.flush();

            try (RenderPassState state = new RenderPassState())
            {
                GlStateManager._disableScissorTest();
                RenderSystem.disableScissorForRenderTypeDraws();
                this.sphereHighlight.getFramebuffer().apply();
                GlStateManager._colorMask(true, true, true, true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});

                GL11.glViewport(
                    Math.round(-(rectX - area.x) * scaleX),
                    Math.round(-(area.ey() - rectY - rh) * scaleY),
                    Math.round(area.w * scaleX),
                    Math.round(area.h * scaleY)
                );

                GlStateManager._disableDepthTest();

                float baseRing = 0.22F * BBSSettings.axesScale.get();
                float radiusScale = baseRing > 1.0E-6F ? lastSphereLocalRadius / baseRing : 1F;

                rings.drawSphere(
                    lastSphereMatrix, projection,
                    Gizmo.STENCIL_TRACKBALL / 255F, 0F, 0F, 1F, radiusScale);
                this.sphereHighlight.unbind();
            }

            this.lastMaskMatrix.set(lastSphereMatrix);
            this.lastMaskProjection.set(projection);
            this.lastMaskX = rectX;
            this.lastMaskY = rectY;
            this.lastMaskW = pw;
            this.lastMaskH = ph;
            this.maskValid = true;
        }

        if (texture != null && texture.isValid())
        {
            int color = BBSSettings.stencilHighlightColor != null ? BBSSettings.stencilHighlightColor.get() : Colors.ACTIVE;

            context.batcher.drawPickerPreview(texture, Gizmo.STENCIL_TRACKBALL, color, rectX, rectY, rw, rh);
        }
    }

    void drawFrostedTrackball(MatrixStack stack, float opacity, float lastSphereLocalRadius, boolean lit, GizmoRings rings)
    {
        float baseRing = 0.22F * BBSSettings.axesScale.get();

        if (baseRing <= 1.0E-6F || lastSphereLocalRadius <= 1.0E-6F)
        {
            return;
        }

        float alpha = lit ? 0.48F : 0.14F;
        float shade = lit ? 1.0F : 0.92F;

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        rings.drawSphere(
            stack.peek().getPositionMatrix(),
            BBSRendering.getProjectionMatrix(),
            shade, shade, shade, alpha * opacity,
            lastSphereLocalRadius / baseRing
        );
        GL11.glDepthMask(true);
    }

    private boolean projectSpherePoint(
        boolean hasLastSphereMatrix,
        Matrix4f lastSphereMatrix,
        Matrix4f projection,
        float areaX,
        float areaY,
        float areaW,
        float areaH,
        float x,
        float y,
        float z,
        Vector2f out
    )
    {
        if (!hasLastSphereMatrix || projection == null)
        {
            return false;
        }

        Matrix4f mvp = new Matrix4f(projection).mul(lastSphereMatrix);
        Vector4f clip = mvp.transform(new Vector4f(x, y, z, 1F));

        if (clip.w <= 0F)
        {
            return false;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;

        out.x = areaX + (ndcX * 0.5F + 0.5F) * areaW;
        out.y = areaY + (1F - (ndcY * 0.5F + 0.5F)) * areaH;

        return true;
    }
}
