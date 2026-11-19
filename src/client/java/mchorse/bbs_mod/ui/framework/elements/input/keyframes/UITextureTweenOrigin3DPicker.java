package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.tween.ModelBindingGeometry;
import mchorse.bbs_mod.graphics.window.MeshMode;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenSettings;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Interactive 3D surface origin picker for texture dissipation tweening.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public class UITextureTweenOrigin3DPicker extends UIElement
{
    private static final float FOV_RADIANS = (float) Math.toRadians(40D);
    private static final float NEAR_PLANE = 0.05F;
    private static final float FAR_PLANE = 100F;

    private final Supplier<ModelForm> modelFormSupplier;
    private final Supplier<Link> textureSupplier;
    private final Supplier<TextureTweenSettings> settingsSupplier;
    private final Consumer<Vector3f> onPick;

    private float yaw = 35F;
    private float pitch = 20F;
    private float distance = 2.6F;
    private final Vector3f panOffset = new Vector3f();

    private boolean orbiting;
    private boolean panning;
    private boolean pickingDrag;
    private int lastMouseX;
    private int lastMouseY;
    private String initializedModelId;

    private final Area resetHitbox = new Area();

    public UITextureTweenOrigin3DPicker(
        Supplier<ModelForm> modelFormSupplier,
        Supplier<Link> textureSupplier,
        Supplier<TextureTweenSettings> settingsSupplier,
        Consumer<Vector3f> onPick
    )
    {
        this.modelFormSupplier = modelFormSupplier;
        this.textureSupplier = textureSupplier;
        this.settingsSupplier = settingsSupplier;
        this.onPick = onPick;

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

        this.lastMouseX = context.mouseX;
        this.lastMouseY = context.mouseY;

        if (context.mouseButton == 0)
        {
            this.orbiting = true;
            return true;
        }
        else if (context.mouseButton == 1)
        {
            if (this.pickSurfacePoint(context.mouseX, context.mouseY))
            {
                this.pickingDrag = true;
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
        if (!this.area.isInside(context) || !Window.isCtrlPressed())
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
        this.pickingDrag = false;

        return super.subMouseReleased(context);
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
        ModelBindingGeometry.Bounds bounds = extracted.bounds();
        Matrix4f mvp = this.buildMvpMatrix(bounds);

        context.batcher.flush();
        context.batcher.clip(this.area, context);

        Link textureLink = this.resolvePreviewTexture();
        Texture texture = textureLink != null ? BBSModClient.getTextures().getTexture(textureLink) : null;

        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (texture != null && texture != BBSModClient.getTextures().getError())
        {
            BBSModClient.getTextures().bindTexture(texture);
            RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
            BufferBuilder builder = RenderBackend.beginPositionTexColor(MeshMode.TRIANGLES);

            for (ModelBindingGeometry.SurfaceTriangle tri : extracted.triangles())
            {
                int shade = computeTriangleShade(tri);

                emitTexturedTriangle(builder, mvp, tri, shade);
            }

            RenderBackend.drawBuffer(builder);
        }
        else
        {
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferBuilder builder = RenderBackend.beginPositionColor(MeshMode.TRIANGLES);

            for (ModelBindingGeometry.SurfaceTriangle tri : extracted.triangles())
            {
                int shade = computeTriangleShade(tri);

                emitColoredTriangle(builder, mvp, tri, shade, shade, shade, 255);
            }

            RenderBackend.drawBuffer(builder);
        }

        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        RenderSystem.enableCull();

        this.renderOriginMarker(context, bounds, mvp);

        context.batcher.unclip(context);
    }

    private void renderOriginMarker(UIContext context, ModelBindingGeometry.Bounds bounds, Matrix4f mvp)
    {
        TextureTweenSettings settings = this.settingsSupplier.get();

        if (settings == null)
        {
            return;
        }

        float wx = bounds.denormalizeX(settings.getOriginX());
        float wy = bounds.denormalizeY(settings.getOriginY());
        float wz = bounds.denormalizeZ(settings.getOriginZ());
        Vector4f clip = new Vector4f(wx, wy, wz, 1F).mul(mvp);

        if (clip.w <= 1.0E-4F)
        {
            return;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        int sx = Math.round(this.area.x + (ndcX * 0.5F + 0.5F) * this.area.w);
        int sy = Math.round(this.area.y + (0.5F - ndcY * 0.5F) * this.area.h);

        int accent = Colors.A100 | 0xFFAA00;

        context.batcher.box(sx - 6, sy - 1, sx + 7, sy + 2, Colors.A100);
        context.batcher.box(sx - 1, sy - 6, sx + 2, sy + 7, Colors.A100);
        context.batcher.box(sx - 5, sy, sx + 6, sy + 1, accent);
        context.batcher.box(sx, sy - 5, sx + 1, sy + 6, accent);
        context.batcher.outline(sx - 3, sy - 3, sx + 4, sy + 4, Colors.WHITE);
    }

    private void renderOverlayChrome(UIContext context)
    {
        this.resetHitbox.set(this.area.ex() - 18, this.area.y + 4, 14, 14);
        boolean hoverReset = this.resetHitbox.isInside(context);

        context.batcher.box(
            this.resetHitbox.x,
            this.resetHitbox.y,
            this.resetHitbox.ex(),
            this.resetHitbox.ey(),
            hoverReset ? 0xAA333333 : 0x66000000
        );
        context.batcher.icon(Icons.REFRESH, this.resetHitbox.mx() - 8, this.resetHitbox.my() - 8);
    }

    private boolean pickSurfacePoint(int mouseX, int mouseY)
    {
        ModelBindingGeometry.ExtractedGeometry extracted = this.resolveGeometry();

        if (extracted == null || extracted.triangles().isEmpty() || this.area.w <= 0 || this.area.h <= 0)
        {
            return false;
        }

        ModelBindingGeometry.Bounds bounds = extracted.bounds();
        Matrix4f mvp = this.buildMvpMatrix(bounds);
        Matrix4f invMvp = new Matrix4f(mvp).invert();

        float ndcX = ((mouseX - this.area.x) / (float) this.area.w) * 2F - 1F;
        float ndcY = 1F - ((mouseY - this.area.y) / (float) this.area.h) * 2F;

        Vector4f nearPoint = invMvp.transform(new Vector4f(ndcX, ndcY, -1F, 1F));
        Vector4f farPoint = invMvp.transform(new Vector4f(ndcX, ndcY, 1F, 1F));

        if (Math.abs(nearPoint.w) < 1.0E-6F || Math.abs(farPoint.w) < 1.0E-6F)
        {
            return false;
        }

        Vector3f rayOrigin = new Vector3f(nearPoint.x / nearPoint.w, nearPoint.y / nearPoint.w, nearPoint.z / nearPoint.w);
        Vector3f rayEnd = new Vector3f(farPoint.x / farPoint.w, farPoint.y / farPoint.w, farPoint.z / farPoint.w);
        Vector3f rayDir = new Vector3f(rayEnd).sub(rayOrigin);

        if (rayDir.lengthSquared() < 1.0E-8F)
        {
            return false;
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

    private Matrix4f buildMvpMatrix(ModelBindingGeometry.Bounds bounds)
    {
        float aspect = Math.max(0.1F, this.area.w / (float) Math.max(1, this.area.h));
        Matrix4f projection = new Matrix4f().perspective(FOV_RADIANS, aspect, NEAR_PLANE, FAR_PLANE);

        float cx = (bounds.minX() + bounds.maxX()) * 0.5F + this.panOffset.x;
        float cy = (bounds.minY() + bounds.maxY()) * 0.5F + this.panOffset.y;
        float cz = (bounds.minZ() + bounds.maxZ()) * 0.5F + this.panOffset.z;

        float yawRad = (float) Math.toRadians(this.yaw);
        float pitchRad = (float) Math.toRadians(this.pitch);

        Matrix4f view = new Matrix4f()
            .translate(0F, 0F, -this.distance)
            .rotateX(pitchRad)
            .rotateY(yawRad)
            .translate(-cx, -cy, -cz);

        return projection.mul(view);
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

    private static void emitTexturedTriangle(
        BufferBuilder builder,
        Matrix4f mvp,
        ModelBindingGeometry.SurfaceTriangle tri,
        int shade
    )
    {
        Vector4f c0 = new Vector4f(tri.x0(), tri.y0(), tri.z0(), 1F).mul(mvp);
        Vector4f c1 = new Vector4f(tri.x1(), tri.y1(), tri.z1(), 1F).mul(mvp);
        Vector4f c2 = new Vector4f(tri.x2(), tri.y2(), tri.z2(), 1F).mul(mvp);

        if (c0.w <= 1.0E-4F || c1.w <= 1.0E-4F || c2.w <= 1.0E-4F)
        {
            return;
        }

        float invW0 = 1F / c0.w;
        float invW1 = 1F / c1.w;
        float invW2 = 1F / c2.w;

        RenderBackend.vertexPosTexColor(builder, c0.x * invW0, c0.y * invW0, c0.z * invW0, tri.u0(), tri.v0(), shade, shade, shade, 255);
        RenderBackend.vertexPosTexColor(builder, c1.x * invW1, c1.y * invW1, c1.z * invW1, tri.u1(), tri.v1(), shade, shade, shade, 255);
        RenderBackend.vertexPosTexColor(builder, c2.x * invW2, c2.y * invW2, c2.z * invW2, tri.u2(), tri.v2(), shade, shade, shade, 255);
    }

    private static void emitColoredTriangle(
        BufferBuilder builder,
        Matrix4f mvp,
        ModelBindingGeometry.SurfaceTriangle tri,
        int r,
        int g,
        int b,
        int a
    )
    {
        Vector4f c0 = new Vector4f(tri.x0(), tri.y0(), tri.z0(), 1F).mul(mvp);
        Vector4f c1 = new Vector4f(tri.x1(), tri.y1(), tri.z1(), 1F).mul(mvp);
        Vector4f c2 = new Vector4f(tri.x2(), tri.y2(), tri.z2(), 1F).mul(mvp);

        if (c0.w <= 1.0E-4F || c1.w <= 1.0E-4F || c2.w <= 1.0E-4F)
        {
            return;
        }

        float invW0 = 1F / c0.w;
        float invW1 = 1F / c1.w;
        float invW2 = 1F / c2.w;
        float rf = r / 255F;
        float gf = g / 255F;
        float bf = b / 255F;
        float af = a / 255F;

        RenderBackend.vertexPosColor(builder, c0.x * invW0, c0.y * invW0, c0.z * invW0, rf, gf, bf, af);
        RenderBackend.vertexPosColor(builder, c1.x * invW1, c1.y * invW1, c1.z * invW1, rf, gf, bf, af);
        RenderBackend.vertexPosColor(builder, c2.x * invW2, c2.y * invW2, c2.z * invW2, rf, gf, bf, af);
    }
}
