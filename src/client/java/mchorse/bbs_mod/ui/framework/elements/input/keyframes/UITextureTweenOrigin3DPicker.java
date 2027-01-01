package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.tween.ModelBindingGeometry;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUITreeEventListener;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import org.lwjgl.opengl.GL11;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Interactive 3D surface origin picker for texture dissipation tweening.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public class UITextureTweenOrigin3DPicker extends UIElement implements IUITreeEventListener
{
    private static final float FOV_RADIANS = (float) Math.toRadians(40D);
    private static final float NEAR_PLANE = 0.05F;
    private static final float FAR_PLANE = 100F;
    private static final int RING_SEGMENTS = 24;
    private static final int DEFAULT_MARKER_COLOR = 0xFFAA00;

    private final Supplier<ModelForm> modelFormSupplier;
    private final Supplier<Link> textureSupplier;
    private final Supplier<TextureTweenStyle> styleSupplier;
    private final Consumer<Vector3f> onPick;
    private final boolean expandable;

    private float yaw = 35F;
    private float pitch = 20F;
    private float distance = 2.6F;
    private final Vector3f panOffset = new Vector3f();

    private boolean orbiting;
    private boolean panning;
    private boolean pickingDrag;
    private Runnable gestureStarted;
    private Runnable gestureEnded;
    private int lastMouseX;
    private int lastMouseY;
    private String initializedModelId;

    private final Area resetHitbox = new Area();
    private final Area expandHitbox = new Area();

    public UITextureTweenOrigin3DPicker(
        Supplier<ModelForm> modelFormSupplier,
        Supplier<Link> textureSupplier,
        Supplier<TextureTweenStyle> styleSupplier,
        Consumer<Vector3f> onPick
    )
    {
        this(modelFormSupplier, textureSupplier, styleSupplier, onPick, true);
    }

    public static void openOverlay(
        UIContext context,
        Supplier<ModelForm> modelFormSupplier,
        Supplier<Link> textureSupplier,
        Supplier<TextureTweenStyle> styleSupplier,
        Consumer<Vector3f> onPick,
        Runnable gestureStarted,
        Runnable gestureEnded
    )
    {
        UIOverlayPanel panel = new UIOverlayPanel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN);
        UITextureTweenOrigin3DPicker picker = new UITextureTweenOrigin3DPicker(
            modelFormSupplier,
            textureSupplier,
            styleSupplier,
            onPick,
            false
        );

        picker.gestureStarted = gestureStarted;
        picker.gestureEnded = gestureEnded;
        picker.full(panel.content);
        picker.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_TOOLTIP);

        panel.content.add(picker);
        UIOverlay.addOverlay(context, panel, 0.55F, 0.72F);
    }

    private UITextureTweenOrigin3DPicker(
        Supplier<ModelForm> modelFormSupplier,
        Supplier<Link> textureSupplier,
        Supplier<TextureTweenStyle> styleSupplier,
        Consumer<Vector3f> onPick,
        boolean expandable
    )
    {
        this.modelFormSupplier = modelFormSupplier;
        this.textureSupplier = textureSupplier;
        this.styleSupplier = styleSupplier;
        this.onPick = onPick;
        this.expandable = expandable;

        this.h(160);
    }

    public void resetCameraToFit()
    {
        ModelBindingGeometry.ExtractedGeometry extracted = this.resolveGeometry();

        this.yaw = 35F;
        this.pitch = 20F;
        this.panOffset.set(0F, 0F, 0F);

        if (extracted != null)
        {
            ModelBindingGeometry.Bounds bounds = extracted.bounds();
            float maxExtent = Math.max(bounds.extentX(), Math.max(bounds.extentY(), bounds.extentZ()));

            this.distance = Math.max(1.2F, maxExtent * 1.9F);
        }
        else
        {
            this.distance = 2.6F;
        }
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            return super.subMouseClicked(context);
        }

        if (context.mouseButton == 0 && this.resetHitbox.isInside(context))
        {
            this.resetCameraToFit();
            return true;
        }

        if (this.expandable && context.mouseButton == 0 && this.expandHitbox.isInside(context))
        {
            this.openExpandedOverlay(context);
            return true;
        }

        this.lastMouseX = context.mouseX;
        this.lastMouseY = context.mouseY;

        if (context.mouseButton == 0)
        {
            this.orbiting = true;
            return true;
        }
        else if (context.mouseButton == 1)
        {
            /* The pick of the press and of the drag after it are one gesture */
            this.startPicking();

            if (!this.pickSurfacePoint(context.mouseX, context.mouseY))
            {
                this.stopPicking();
            }

            return true;
        }
        else if (context.mouseButton == 2)
        {
            this.panning = true;
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            return super.subMouseScrolled(context);
        }

        if (this.expandable && !Window.isCtrlPressed())
        {
            return super.subMouseScrolled(context);
        }

        float factor = context.mouseWheel > 0 ? 0.88F : 1.14F;
        this.distance = Math.max(0.35F, Math.min(20F, this.distance * factor));

        return true;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.orbiting = false;
        this.panning = false;
        this.stopPicking();

        return super.subMouseReleased(context);
    }

    /* An element above it was removed: onRemove only tells the one that is taken out */
    @Override
    public void onAddedToTree(UIElement element)
    {
    }

    @Override
    public void onRemovedFromTree(UIElement element)
    {
        this.stopPicking();
    }

    @Override
    protected void onRemove(UIElement parent)
    {
        this.stopPicking();

        super.onRemove(parent);
    }

    private void startPicking()
    {
        this.stopPicking();
        this.pickingDrag = true;

        if (this.gestureStarted != null)
        {
            this.gestureStarted.run();
        }
    }

    private void stopPicking()
    {
        boolean picking = this.pickingDrag;

        this.pickingDrag = false;

        if (picking && this.gestureEnded != null)
        {
            this.gestureEnded.run();
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.updateMouseDrag(context);

        this.area.render(context.batcher, Colors.A75);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x44FFFFFF);

        ModelBindingGeometry.ExtractedGeometry extracted = this.resolveGeometry();

        if (extracted == null || extracted.triangles().isEmpty())
        {
            String label = UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN.get();

            context.batcher.text(
                label,
                this.area.mx(context.batcher.getFont().getWidth(label)),
                this.area.my() - 4,
                Colors.LIGHTEST_GRAY
            );
            super.render(context);
            return;
        }

        this.ensureCameraInitialized();
        this.render3DPreview(context, extracted);
        this.renderOverlayChrome(context);

        super.render(context);
    }

    private void openExpandedOverlay(UIContext context)
    {
        UIOverlayPanel panel = new UIOverlayPanel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN);
        UITextureTweenOrigin3DPicker expanded = new UITextureTweenOrigin3DPicker(
            this.modelFormSupplier,
            this.textureSupplier,
            this.styleSupplier,
            this.onPick,
            false
        );

        expanded.gestureStarted = this.gestureStarted;
        expanded.gestureEnded = this.gestureEnded;
        expanded.yaw = this.yaw;
        expanded.pitch = this.pitch;
        expanded.distance = this.distance;
        expanded.panOffset.set(this.panOffset);
        expanded.initializedModelId = this.initializedModelId;
        expanded.full(panel.content);
        expanded.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_TOOLTIP);

        panel.content.add(expanded);
        UIOverlay.addOverlay(context, panel, 0.55F, 0.72F);
    }

    private void updateMouseDrag(UIContext context)
    {
        int dx = context.mouseX - this.lastMouseX;
        int dy = context.mouseY - this.lastMouseY;

        this.lastMouseX = context.mouseX;
        this.lastMouseY = context.mouseY;

        if (dx == 0 && dy == 0)
        {
            return;
        }

        if (this.pickingDrag)
        {
            this.pickSurfacePoint(context.mouseX, context.mouseY);
        }
        else if (this.orbiting)
        {
            this.yaw += dx * 0.65F;
            this.pitch = Math.max(-89F, Math.min(89F, this.pitch + dy * 0.65F));
        }
        else if (this.panning)
        {
            float scale = this.distance * 0.0025F;
            Vector3f right = this.computeCameraRight();
            Vector3f up = this.computeCameraUp();

            this.panOffset.fma(-dx * scale, right);
            this.panOffset.fma(dy * scale, up);
        }
    }

    private void ensureCameraInitialized()
    {
        ModelForm form = this.modelFormSupplier.get();
        String modelId = form != null ? form.model.get() : null;

        if (modelId != null && !modelId.equals(this.initializedModelId))
        {
            this.initializedModelId = modelId;
            this.resetCameraToFit();
        }
    }

    private void render3DPreview(UIContext context, ModelBindingGeometry.ExtractedGeometry extracted)
    {
        if (this.area.w <= 1 || this.area.h <= 1)
        {
            return;
        }

        ModelBindingGeometry.Bounds bounds = extracted.bounds();
        Matrix4f projection = this.buildProjectionMatrix();
        Matrix4f view = this.buildViewMatrix(bounds);
        Vector3f hoverHit = this.resolveHoverHit(context, extracted, bounds, new Matrix4f(projection).mul(view));

        context.batcher.flush();
        context.batcher.clip(this.area, context);

        int[] previousViewport = UIUtils.currentViewport();

        try (RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            depth.prepare();
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            this.applyViewport(context);

            MatrixStackUtils.cacheMatrices();
            try
            {
                RenderSystem.setProjectionMatrix(projection, VertexSorting.ORTHOGRAPHIC_Z);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();

                this.renderGrid(view, bounds);
                this.renderModelMesh(view, extracted);
                this.renderOriginMarker3D(view, bounds);

                if (hoverHit != null)
                {
                    this.renderHoverMarker3D(view, bounds, hoverHit);
                }
            }
            finally
            {
                RenderSystem.enableCull();
                MatrixStackUtils.restoreMatrices();
            }
        }
        finally
        {
            UIUtils.restoreViewport(previousViewport);
            context.batcher.unclip(context);
        }
    }

    private void applyViewport(UIContext context)
    {
        Minecraft mc = Minecraft.getInstance();
        Matrix4f guiMatrix = context.batcher.getContext().pose().last().pose();
        float screenX = this.area.x + guiMatrix.m30();
        float screenY = this.area.y + guiMatrix.m31();

        double rx = mc.getWindow().getScreenWidth() / (double) Math.max(1, context.menu.width);
        double ry = mc.getWindow().getScreenHeight() / (double) Math.max(1, context.menu.height);
        float scale = BBSModClient.getOriginalFramebufferScale();

        int vx = (int) Math.round(screenX * rx * scale);
        int vy = (int) Math.round((mc.getWindow().getScreenHeight() - (screenY + this.area.h) * ry) * scale);
        int vw = Math.max(1, (int) Math.round(this.area.w * rx * scale));
        int vh = Math.max(1, (int) Math.round(this.area.h * ry * scale));

        RenderSystem.viewport(vx, vy, vw, vh);
    }

    private void renderGrid(Matrix4f view, ModelBindingGeometry.Bounds bounds)
    {
        float cx = (bounds.minX() + bounds.maxX()) * 0.5F;
        float cz = (bounds.minZ() + bounds.maxZ()) * 0.5F;
        float y = bounds.minY();
        float maxExtent = Math.max(1F, Math.max(bounds.extentX(), bounds.extentZ()));
        float half = Math.max(1.25F, maxExtent * 1.1F);
        int steps = 6;
        float step = (half * 2F) / steps;

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i <= steps; i++)
        {
            float offset = -half + i * step;
            boolean center = i == steps / 2;

            float zr = center ? 0.28F : 0.25F;
            float zg = center ? 0.48F : 0.25F;
            float zb = center ? 0.85F : 0.25F;
            float za = center ? 0.65F : 0.35F;

            builder.vertex(view, cx + offset, y, cz - half).color(zr, zg, zb, za).endVertex();
            builder.vertex(view, cx + offset, y, cz + half).color(zr, zg, zb, za).endVertex();

            float xr = center ? 0.85F : 0.25F;
            float xg = center ? 0.32F : 0.25F;
            float xb = center ? 0.28F : 0.25F;
            float xa = center ? 0.65F : 0.35F;

            builder.vertex(view, cx - half, y, cz + offset).color(xr, xg, xb, xa).endVertex();
            builder.vertex(view, cx + half, y, cz + offset).color(xr, xg, xb, xa).endVertex();
        }

        BufferUploader.drawWithShader(builder.end());
    }

    private void renderModelMesh(Matrix4f view, ModelBindingGeometry.ExtractedGeometry extracted)
    {
        Link textureLink = this.resolvePreviewTexture();
        Texture texture = textureLink != null ? BBSModClient.getTextures().getTexture(textureLink) : null;

        if (texture != null && texture != BBSModClient.getTextures().getError())
        {
            BBSModClient.getTextures().bindTexture(texture);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);

            for (ModelBindingGeometry.SurfaceTriangle tri : extracted.triangles())
            {
                int shade = computeTriangleShade(tri);

                builder.vertex(view, tri.x0(), tri.y0(), tri.z0()).uv(tri.u0(), tri.v0()).color(shade, shade, shade, 255).endVertex();
                builder.vertex(view, tri.x1(), tri.y1(), tri.z1()).uv(tri.u1(), tri.v1()).color(shade, shade, shade, 255).endVertex();
                builder.vertex(view, tri.x2(), tri.y2(), tri.z2()).uv(tri.u2(), tri.v2()).color(shade, shade, shade, 255).endVertex();
            }

            BufferUploader.drawWithShader(builder.end());
        }
        else
        {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            for (ModelBindingGeometry.SurfaceTriangle tri : extracted.triangles())
            {
                int shade = computeTriangleShade(tri);

                builder.vertex(view, tri.x0(), tri.y0(), tri.z0()).color(shade, shade, shade, 255).endVertex();
                builder.vertex(view, tri.x1(), tri.y1(), tri.z1()).color(shade, shade, shade, 255).endVertex();
                builder.vertex(view, tri.x2(), tri.y2(), tri.z2()).color(shade, shade, shade, 255).endVertex();
            }

            BufferUploader.drawWithShader(builder.end());
        }
    }

    private void renderOriginMarker3D(Matrix4f view, ModelBindingGeometry.Bounds bounds)
    {
        TextureTweenStyle style = this.styleSupplier.get();

        if (style == null)
        {
            return;
        }

        float wx = bounds.denormalizeX(style.originX());
        float wy = bounds.denormalizeY(style.originY());
        float wz = bounds.denormalizeZ(style.originZ());
        float maxExtent = Math.max(0.5F, Math.max(bounds.extentX(), Math.max(bounds.extentY(), bounds.extentZ())));
        float coreRadius = Math.max(0.03F, maxExtent * 0.032F);
        float ringRadius = coreRadius * 2.4F;

        int accentRgb = style.flash() ? style.flashColor() : DEFAULT_MARKER_COLOR;
        float r = ((accentRgb >>> 16) & 0xFF) / 255F;
        float g = ((accentRgb >>> 8) & 0xFF) / 255F;
        float b = (accentRgb & 0xFF) / 255F;

        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        /* Pass 1: occluded ghost behind model geometry so the user can distinguish front vs back. */
        GL11.glDepthMask(false);
        GL11.glDepthFunc(GL11.GL_GREATER);
        drawDiamond(view, wx, wy, wz, coreRadius, r, g, b, 0.32F);
        drawGuideRings(view, wx, wy, wz, ringRadius, r, g, b, 0.24F);

        /* Pass 2: crisp visible marker in front of model geometry. */
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        drawDiamond(view, wx, wy, wz, coreRadius, r, g, b, 0.95F);
        drawDiamond(view, wx, wy, wz, coreRadius * 0.55F, 1F, 1F, 1F, 0.95F);
        drawGuideRings(view, wx, wy, wz, ringRadius, r, g, b, 0.85F);
        GL11.glDepthMask(true);
    }

    private void renderHoverMarker3D(Matrix4f view, ModelBindingGeometry.Bounds bounds, Vector3f hitPoint)
    {
        float maxExtent = Math.max(0.5F, Math.max(bounds.extentX(), Math.max(bounds.extentY(), bounds.extentZ())));
        float radius = Math.max(0.02F, maxExtent * 0.022F);

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        GL11.glDepthMask(false);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        drawDiamond(view, hitPoint.x, hitPoint.y, hitPoint.z, radius, 0.45F, 0.92F, 1F, 0.78F);
        GL11.glDepthMask(true);
    }

    private void renderOverlayChrome(UIContext context)
    {
        int right = this.area.ex() - 4;

        if (this.expandable)
        {
            this.expandHitbox.set(right - 14, this.area.y + 4, 14, 14);
            boolean hoverExpand = this.expandHitbox.isInside(context);

            context.batcher.box(
                this.expandHitbox.x,
                this.expandHitbox.y,
                this.expandHitbox.ex(),
                this.expandHitbox.ey(),
                hoverExpand ? 0xAA333333 : 0x66000000
            );
            context.batcher.icon(Icons.MAXIMIZE, this.expandHitbox.mx() - 8, this.expandHitbox.my() - 8);

            right -= 18;
        }
        else
        {
            this.expandHitbox.set(0, 0, 0, 0);
        }

        this.resetHitbox.set(right - 14, this.area.y + 4, 14, 14);
        boolean hoverReset = this.resetHitbox.isInside(context);

        context.batcher.box(
            this.resetHitbox.x,
            this.resetHitbox.y,
            this.resetHitbox.ex(),
            this.resetHitbox.ey(),
            hoverReset ? 0xAA333333 : 0x66000000
        );
        context.batcher.icon(Icons.REFRESH, this.resetHitbox.mx() - 8, this.resetHitbox.my() - 8);

        TextureTweenStyle style = this.styleSupplier.get();

        if (style != null)
        {
            String coords = String.format(
                Locale.ROOT,
                "%.2f  %.2f  %.2f",
                style.originX(),
                style.originY(),
                style.originZ()
            );
            int width = context.batcher.getFont().getWidth(coords);

            context.batcher.box(this.area.x + 3, this.area.ey() - 14, this.area.x + width + 9, this.area.ey() - 3, 0x66000000);
            context.batcher.text(coords, this.area.x + 6, this.area.ey() - 12, Colors.LIGHTEST_GRAY);
        }
    }

    private Vector3f resolveHoverHit(
        UIContext context,
        ModelBindingGeometry.ExtractedGeometry extracted,
        ModelBindingGeometry.Bounds bounds,
        Matrix4f mvp
    )
    {
        if (this.orbiting || this.panning || !this.area.isInside(context))
        {
            return null;
        }

        if (this.resetHitbox.isInside(context) || (this.expandable && this.expandHitbox.isInside(context)))
        {
            return null;
        }

        return this.raycastSurface(context.mouseX, context.mouseY, extracted, mvp);
    }

    private boolean pickSurfacePoint(int mouseX, int mouseY)
    {
        ModelBindingGeometry.ExtractedGeometry extracted = this.resolveGeometry();

        if (extracted == null || extracted.triangles().isEmpty() || this.area.w <= 0 || this.area.h <= 0)
        {
            return false;
        }

        ModelBindingGeometry.Bounds bounds = extracted.bounds();
        Matrix4f mvp = this.buildProjectionMatrix().mul(this.buildViewMatrix(bounds));
        Vector3f hitPoint = this.raycastSurface(mouseX, mouseY, extracted, mvp);

        if (hitPoint == null)
        {
            return false;
        }

        Vector3f normalized = new Vector3f(
            bounds.normalizeX(hitPoint.x),
            bounds.normalizeY(hitPoint.y),
            bounds.normalizeZ(hitPoint.z)
        );

        if (this.onPick != null)
        {
            this.onPick.accept(normalized);
        }

        return true;
    }

    private Vector3f raycastSurface(
        int mouseX,
        int mouseY,
        ModelBindingGeometry.ExtractedGeometry extracted,
        Matrix4f mvp
    )
    {
        Matrix4f invMvp = new Matrix4f(mvp).invert();
        float ndcX = ((mouseX - this.area.x) / (float) this.area.w) * 2F - 1F;
        float ndcY = 1F - ((mouseY - this.area.y) / (float) this.area.h) * 2F;

        Vector4f nearPoint = invMvp.transform(new Vector4f(ndcX, ndcY, -1F, 1F));
        Vector4f farPoint = invMvp.transform(new Vector4f(ndcX, ndcY, 1F, 1F));

        if (Math.abs(nearPoint.w) < 1.0E-6F || Math.abs(farPoint.w) < 1.0E-6F)
        {
            return null;
        }

        Vector3f rayOrigin = new Vector3f(nearPoint.x / nearPoint.w, nearPoint.y / nearPoint.w, nearPoint.z / nearPoint.w);
        Vector3f rayEnd = new Vector3f(farPoint.x / farPoint.w, farPoint.y / farPoint.w, farPoint.z / farPoint.w);
        Vector3f rayDir = new Vector3f(rayEnd).sub(rayOrigin);

        if (rayDir.lengthSquared() < 1.0E-8F)
        {
            return null;
        }

        rayDir.normalize();

        float closestT = Float.POSITIVE_INFINITY;
        Vector3f hitPoint = null;

        for (ModelBindingGeometry.SurfaceTriangle tri : extracted.triangles())
        {
            float t = intersectRayTriangle(rayOrigin, rayDir, tri);

            if (t > 0F && t < closestT)
            {
                closestT = t;
                hitPoint = new Vector3f(rayOrigin).fma(t, rayDir);
            }
        }

        return hitPoint;
    }

    private Matrix4f buildProjectionMatrix()
    {
        float aspect = Math.max(0.1F, this.area.w / (float) Math.max(1, this.area.h));

        return new Matrix4f().perspective(FOV_RADIANS, aspect, NEAR_PLANE, FAR_PLANE);
    }

    private Matrix4f buildViewMatrix(ModelBindingGeometry.Bounds bounds)
    {
        float cx = (bounds.minX() + bounds.maxX()) * 0.5F + this.panOffset.x;
        float cy = (bounds.minY() + bounds.maxY()) * 0.5F + this.panOffset.y;
        float cz = (bounds.minZ() + bounds.maxZ()) * 0.5F + this.panOffset.z;

        float yawRad = (float) Math.toRadians(this.yaw);
        float pitchRad = (float) Math.toRadians(this.pitch);

        return new Matrix4f()
            .translate(0F, 0F, -this.distance)
            .rotateX(pitchRad)
            .rotateY(yawRad)
            .translate(-cx, -cy, -cz);
    }

    private Vector3f computeCameraRight()
    {
        float yawRad = (float) Math.toRadians(this.yaw);

        return new Vector3f((float) Math.cos(yawRad), 0F, (float) -Math.sin(yawRad));
    }

    private Vector3f computeCameraUp()
    {
        return new Vector3f(0F, 1F, 0F);
    }

    private ModelBindingGeometry.ExtractedGeometry resolveGeometry()
    {
        ModelForm form = this.modelFormSupplier.get();

        if (form == null)
        {
            return null;
        }

        ModelInstance instance = ModelFormRenderer.getModel(form);

        return ModelBindingGeometry.extract(instance);
    }

    private Link resolvePreviewTexture()
    {
        Link selected = this.textureSupplier.get();

        if (selected != null)
        {
            return selected;
        }

        ModelForm form = this.modelFormSupplier.get();

        if (form == null)
        {
            return null;
        }

        Link formTexture = form.texture.getOriginalValue();

        if (formTexture != null)
        {
            return formTexture;
        }

        ModelInstance instance = ModelFormRenderer.getModel(form);

        return instance != null ? instance.texture : null;
    }

    private static void drawDiamond(
        Matrix4f view,
        float cx,
        float cy,
        float cz,
        float radius,
        float r,
        float g,
        float b,
        float a
    )
    {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        emitTri(builder, view, cx, cy + radius, cz, cx + radius, cy, cz, cx, cy, cz + radius, r, g, b, a);
        emitTri(builder, view, cx, cy + radius, cz, cx, cy, cz + radius, cx - radius, cy, cz, r, g, b, a);
        emitTri(builder, view, cx, cy + radius, cz, cx - radius, cy, cz, cx, cy, cz - radius, r, g, b, a);
        emitTri(builder, view, cx, cy + radius, cz, cx, cy, cz - radius, cx + radius, cy, cz, r, g, b, a);

        emitTri(builder, view, cx, cy - radius, cz, cx, cy, cz + radius, cx + radius, cy, cz, r, g, b, a);
        emitTri(builder, view, cx, cy - radius, cz, cx - radius, cy, cz, cx, cy, cz + radius, r, g, b, a);
        emitTri(builder, view, cx, cy - radius, cz, cx, cy, cz - radius, cx - radius, cy, cz, r, g, b, a);
        emitTri(builder, view, cx, cy - radius, cz, cx + radius, cy, cz, cx, cy, cz - radius, r, g, b, a);

        BufferUploader.drawWithShader(builder.end());
    }

    private static void drawGuideRings(
        Matrix4f view,
        float cx,
        float cy,
        float cz,
        float radius,
        float r,
        float g,
        float b,
        float a
    )
    {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < RING_SEGMENTS; i++)
        {
            float a0 = (float) (i * Math.PI * 2D / RING_SEGMENTS);
            float a1 = (float) ((i + 1) * Math.PI * 2D / RING_SEGMENTS);
            float c0 = (float) Math.cos(a0) * radius;
            float s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius;
            float s1 = (float) Math.sin(a1) * radius;

            /* XY ring */
            builder.vertex(view, cx + c0, cy + s0, cz).color(r, g, b, a).endVertex();
            builder.vertex(view, cx + c1, cy + s1, cz).color(r, g, b, a).endVertex();

            /* XZ ring */
            builder.vertex(view, cx + c0, cy, cz + s0).color(r, g, b, a).endVertex();
            builder.vertex(view, cx + c1, cy, cz + s1).color(r, g, b, a).endVertex();

            /* YZ ring */
            builder.vertex(view, cx, cy + c0, cz + s0).color(r, g, b, a).endVertex();
            builder.vertex(view, cx, cy + c1, cz + s1).color(r, g, b, a).endVertex();
        }

        BufferUploader.drawWithShader(builder.end());
    }

    private static void emitTri(
        BufferBuilder builder,
        Matrix4f view,
        float x0, float y0, float z0,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float r, float g, float b, float a
    )
    {
        builder.vertex(view, x0, y0, z0).color(r, g, b, a).endVertex();
        builder.vertex(view, x1, y1, z1).color(r, g, b, a).endVertex();
        builder.vertex(view, x2, y2, z2).color(r, g, b, a).endVertex();
    }

    private static float intersectRayTriangle(Vector3f origin, Vector3f dir, ModelBindingGeometry.SurfaceTriangle tri)
    {
        float e1x = tri.x1() - tri.x0();
        float e1y = tri.y1() - tri.y0();
        float e1z = tri.z1() - tri.z0();

        float e2x = tri.x2() - tri.x0();
        float e2y = tri.y2() - tri.y0();
        float e2z = tri.z2() - tri.z0();

        float px = dir.y * e2z - dir.z * e2y;
        float py = dir.z * e2x - dir.x * e2z;
        float pz = dir.x * e2y - dir.y * e2x;

        float det = e1x * px + e1y * py + e1z * pz;

        if (Math.abs(det) < 1.0E-7F)
        {
            return -1F;
        }

        float invDet = 1F / det;
        float tx = origin.x - tri.x0();
        float ty = origin.y - tri.y0();
        float tz = origin.z - tri.z0();

        float u = (tx * px + ty * py + tz * pz) * invDet;

        if (u < 0F || u > 1F)
        {
            return -1F;
        }

        float qx = ty * e1z - tz * e1y;
        float qy = tz * e1x - tx * e1z;
        float qz = tx * e1y - ty * e1x;

        float v = (dir.x * qx + dir.y * qy + dir.z * qz) * invDet;

        if (v < 0F || u + v > 1F)
        {
            return -1F;
        }

        return (e2x * qx + e2y * qy + e2z * qz) * invDet;
    }

    private static int computeTriangleShade(ModelBindingGeometry.SurfaceTriangle tri)
    {
        float e1x = tri.x1() - tri.x0();
        float e1y = tri.y1() - tri.y0();
        float e1z = tri.z1() - tri.z0();

        float e2x = tri.x2() - tri.x0();
        float e2y = tri.y2() - tri.y0();
        float e2z = tri.z2() - tri.z0();

        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

        if (len < 1.0E-6F)
        {
            return 220;
        }

        nx /= len;
        ny /= len;
        nz /= len;

        float light = Math.abs(nx * 0.35F + ny * 0.75F + nz * 0.55F);

        return Math.max(145, Math.min(255, Math.round(155F + light * 100F)));
    }
}
