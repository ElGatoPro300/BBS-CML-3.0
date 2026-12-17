package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.ProjectedSphere;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;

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

        if (projection == null)
        {
            return 0F;
        }

        return ProjectedSphere.screenRadius(new Matrix4f(projection).mul(lastSphereMatrix), lastSphereLocalRadius, areaW, areaH);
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
        int rectX = Float.isFinite(radius) ? Math.max(area.x, (int) Math.floor(center.x - radius) - margin) : area.x;
        int rectY = Float.isFinite(radius) ? Math.max(area.y, (int) Math.floor(center.y - radius) - margin) : area.y;
        int rectEndX = Float.isFinite(radius) ? Math.min(area.ex(), (int) Math.ceil(center.x + radius) + margin) : area.ex();
        int rectEndY = Float.isFinite(radius) ? Math.min(area.ey(), (int) Math.ceil(center.y + radius) + margin) : area.ey();
        int rw = rectEndX - rectX;
        int rh = rectEndY - rectY;

        if (rw <= 0 || rh <= 0)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        int fbWidth = context.menu instanceof DetachedPanelMenu detached
            ? detached.getWindow().getViewport().pixelWidth()
            : mc.getWindow().getWidth();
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
                GlState._disableScissorTest();
                RenderTypeDrawScissor.disable();
                this.sphereHighlight.getFramebuffer().apply();
                GlState._colorMask(15);
                if (GlState.isOpenGl())
                {
                    GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                }
                else
                {
                    DepthConvention.clear(GL11.GL_COLOR_BUFFER_BIT);
                }

                Matrix4f drawProjection = projection;

                if (GlState.isOpenGl())
                {
                    GlState._viewport(
                        Math.round(-(rectX - area.x) * scaleX),
                        Math.round(-(area.ey() - rectY - rh) * scaleY),
                        Math.round(area.w * scaleX),
                        Math.round(area.h * scaleY)
                    );
                }
                else
                {
                    /* Vulkan viewports cannot use negative offsets; apply the exact NDC sub-rect crop to projection instead. */
                    GlState._viewport(0, 0, pw, ph);

                    float sx = area.w / (float) rw;
                    float tx = (area.w - 2F * (rectX - area.x) - rw) / (float) rw;
                    float sy = area.h / (float) rh;
                    float ty = (area.h - 2F * (area.ey() - rectY - rh) - rh) / (float) rh;

                    drawProjection = new Matrix4f().translate(tx, ty, 0F).scale(sx, sy, 1F).mul(projection);
                }

                GlState._disableDepthTest();

                float baseRing = 0.22F * BBSSettings.axesScale.get();
                float radiusScale = baseRing > 1.0E-6F ? lastSphereLocalRadius / baseRing : 1F;

                rings.drawSphere(
                    lastSphereMatrix, drawProjection,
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

            context.batcher.drawPickerPreview(texture, Gizmo.STENCIL_TRACKBALL, color, rectX, rectY, rw, rh, pw, ph);
        }
    }

    void drawFrostedTrackball(PoseStack stack, float opacity, float lastSphereLocalRadius, boolean lit, GizmoRings rings)
    {
        float baseRing = 0.22F * BBSSettings.axesScale.get();

        if (baseRing <= 1.0E-6F || lastSphereLocalRadius <= 1.0E-6F)
        {
            return;
        }

        float alpha = lit ? 0.48F : 0.14F;
        float shade = lit ? 1.0F : 0.92F;

        GlState._enableBlend(0);
        GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlState._depthMask(false);
        rings.drawSphere(
            stack.last().pose(),
            BBSRendering.getProjectionMatrix(),
            shade, shade, shade, alpha * opacity,
            lastSphereLocalRadius / baseRing
        );
        GlState._depthMask(true);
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
