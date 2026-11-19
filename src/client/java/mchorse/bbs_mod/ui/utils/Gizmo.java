package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.film.views.GizmoViewState;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.DragStrategy;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;

import java.util.EnumSet;
import java.util.function.Supplier;

public class Gizmo
{
    public final static int STENCIL_X = 1;
    public final static int STENCIL_Y = 2;
    public final static int STENCIL_Z = 3;
    public final static int STENCIL_XZ = 4;
    public final static int STENCIL_XY = 5;
    public final static int STENCIL_ZY = 6;
    public final static int STENCIL_SCALE_X = 7;
    public final static int STENCIL_SCALE_Y = 8;
    public final static int STENCIL_SCALE_Z = 9;
    public final static int STENCIL_SCALE_XZ = 10;
    public final static int STENCIL_SCALE_XY = 11;
    public final static int STENCIL_SCALE_ZY = 12;
    public final static int STENCIL_ROTATE_X = 13;
    public final static int STENCIL_ROTATE_Y = 14;
    public final static int STENCIL_ROTATE_Z = 15;
    public final static int STENCIL_TRACKBALL = 16;
    public final static int STENCIL_VIEW = 17;
    public final static int STENCIL_SCREEN = 18;
    public final static int STENCIL_SCALE_ALL = 19;

    public final static int STENCIL_MAX = STENCIL_SCALE_ALL;

    private final static float INNER_SCALE = 0.6F;

    public final static Gizmo INSTANCE = new Gizmo();

    private int index;
    private int mouseX;
    private int mouseY;

    private TransformGesture currentGesture;

    private final Matrix4f lastRenderMatrix = new Matrix4f();
    private boolean hasLastRenderMatrix;

    private final Matrix4f bakedRotationMatrix = new Matrix4f();
    private DragStrategy bakedGesture;

    private final Matrix4f lastCameraView = new Matrix4f();
    private boolean hasLastCameraView;

    private final GizmoRings rings = new GizmoRings();
    /** Trackball radius in the distance-scaled gizmo stack (visual / lastSphereMatrix). */
    private float lastSphereLocalRadius;
    /** {@link GizmoSize} factor applied when {@link #lastSphereLocalRadius} was captured. */
    private float lastDistanceScale = 1F;

    private final Matrix4f lastSphereMatrix = new Matrix4f();
    private boolean hasLastSphereMatrix;

    private final StencilFormFramebuffer sphereHighlight = new StencilFormFramebuffer();
    private boolean sphereHovered;

    /** Camera-facing axis signs for translate/scale handles (2.2 {@code lastSx/Y/Z}). */
    private float lastSx = 1F;
    private float lastSy = 1F;
    private float lastSz = 1F;
    private float viewportHeight;
    private HandleMask mask = HandleMask.ALL;

    private final Matrix4f lastMaskMatrix = new Matrix4f();
    private final Matrix4f lastMaskProjection = new Matrix4f();
    private int lastMaskX;
    private int lastMaskY;
    private int lastMaskW;
    private int lastMaskH;
    private boolean maskValid;

    /* COMBINED until settings load — preserves pre-mode all-handles UX (2.2 defaulted to TRANSLATE). */
    private GizmoDrawMode mode = GizmoDrawMode.COMBINED;
    private boolean appliedDefaultMode;

    private Gizmo()
    {}

    public GizmoDrawMode getMode()
    {
        this.ensureDefaultMode();

        return this.mode;
    }

    /**
     * Sets the draw mode. Returns {@code true} when the mode changed (2.2 {@code Gizmo#setMode} contract).
     */
    public boolean setMode(GizmoDrawMode mode)
    {
        if (!BBSSettings.gizmos.get() || mode == null)
        {
            return false;
        }

        this.ensureDefaultMode();

        boolean changed = this.mode != mode;

        this.mode = mode;

        return changed;
    }

    public GizmoViewState captureView()
    {
        return new GizmoViewState(
            new Matrix4f(this.lastRenderMatrix),
            this.hasLastRenderMatrix,
            new Matrix4f(this.lastCameraView),
            this.hasLastCameraView,
            new Matrix4f(this.lastSphereMatrix),
            this.hasLastSphereMatrix,
            new Matrix4f(this.bakedRotationMatrix),
            this.bakedGesture,
            this.lastSphereLocalRadius,
            this.lastDistanceScale,
            this.lastSx,
            this.lastSy,
            this.lastSz,
            this.viewportHeight,
            this.mask,
            this.sphereHovered);
    }

    public void restoreView(GizmoViewState state)
    {
        this.lastRenderMatrix.set(state.lastRenderMatrix());
        this.hasLastRenderMatrix = state.hasLastRenderMatrix();
        this.lastCameraView.set(state.lastCameraView());
        this.hasLastCameraView = state.hasLastCameraView();
        this.lastSphereMatrix.set(state.lastSphereMatrix());
        this.hasLastSphereMatrix = state.hasLastSphereMatrix();
        this.bakedRotationMatrix.set(state.bakedRotationMatrix());
        this.bakedGesture = state.bakedGesture();
        this.lastSphereLocalRadius = state.lastSphereLocalRadius();
        this.lastDistanceScale = state.lastDistanceScale();
        this.lastSx = state.lastSx();
        this.lastSy = state.lastSy();
        this.lastSz = state.lastSz();
        this.viewportHeight = state.viewportHeight();
        this.mask = state.mask();
        this.sphereHovered = state.sphereHovered();
    }

    private void ensureDefaultMode()
    {
        if (this.appliedDefaultMode)
        {
            return;
        }

        this.appliedDefaultMode = true;

        if (BBSSettings.gizmoDefaultMode != null)
        {
            this.mode = GizmoDrawMode.fromOrdinal(BBSSettings.gizmoDefaultMode.get());
        }
    }

    public boolean computeWorldOrigin(Camera camera, Vector3d out)
    {
        if (!this.hasLastRenderMatrix)
        {
            return false;
        }

        Matrix4f undoView = new Matrix4f(camera.view).invert().mul(this.lastRenderMatrix);
        Vector3f cameraRelative = undoView.getTranslation(new Vector3f());

        out.set(
            camera.position.x + cameraRelative.x,
            camera.position.y + cameraRelative.y,
            camera.position.z + cameraRelative.z
        );

        return true;
    }

    public boolean computeWorldAxes(Camera camera, Matrix3f out)
    {
        if (!this.hasLastRenderMatrix)
        {
            return false;
        }

        Matrix4f undoView = new Matrix4f(camera.view).invert().mul(this.lastRenderMatrix);

        out.set(undoView.get3x3(new Matrix3f()));

        Vector3f col = new Vector3f();

        for (int i = 0; i < 3; i++)
        {
            out.getColumn(i, col);

            float lenSq = col.lengthSquared();

            if (lenSq < 1.0E-12F)
            {
                return false;
            }

            col.div((float) Math.sqrt(lenSq));
            out.setColumn(i, col);
        }

        return true;
    }

    public String getDragReadout()
    {
        return this.currentGesture == null ? null : this.currentGesture.getReadout();
    }

    public void setSphereHovered(boolean hovered)
    {
        this.sphereHovered = hovered;
    }

    public void setViewportHeight(float viewportHeight)
    {
        this.viewportHeight = viewportHeight;
    }

    public boolean isSphereInteractive()
    {
        if (!BBSSettings.gizmos.get() || !Element.SPHERE.isVisible() || !this.mask.allows(Op.TRACKBALL))
        {
            return false;
        }

        if (this.currentGesture != null && this.currentGesture.isEditing() && !this.currentGesture.isSphereRotate())
        {
            return false;
        }

        return true;
    }

    public boolean isSphereDragging()
    {
        return this.currentGesture != null && this.currentGesture.isEditing() && this.currentGesture.isSphereRotate();
    }

    public float getSphereWorldRadius()
    {
        return this.hasLastRenderMatrix ? this.lastSphereLocalRadius * this.lastDistanceScale : 0F;
    }

    public boolean computeScreenCenter(Matrix4f projection, float areaX, float areaY, float areaW, float areaH, Vector2f out)
    {
        return this.projectSpherePoint(projection, areaX, areaY, areaW, areaH, 0F, 0F, 0F, out);
    }

    public float computeScreenRadius(Matrix4f projection, float areaX, float areaY, float areaW, float areaH)
    {
        if (!this.hasLastSphereMatrix || this.lastSphereLocalRadius <= 0F)
        {
            return 0F;
        }

        Vector2f center = new Vector2f();

        if (!this.computeScreenCenter(projection, areaX, areaY, areaW, areaH, center))
        {
            return 0F;
        }

        /* lastSphereMatrix already includes distanceScale; radius is in that same space. */
        float r = this.lastSphereLocalRadius;
        float[] xs = {r, 0F, 0F};
        float[] ys = {0F, r, 0F};
        float[] zs = {0F, 0F, r};
        float maxSq = 0F;

        for (int i = 0; i < 3; i++)
        {
            Vector2f edge = new Vector2f();

            if (!this.projectSpherePoint(projection, areaX, areaY, areaW, areaH, xs[i], ys[i], zs[i], edge))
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

    private boolean projectSpherePoint(Matrix4f projection, float areaX, float areaY, float areaW, float areaH, float x, float y, float z, Vector2f out)
    {
        if (!this.hasLastSphereMatrix || projection == null)
        {
            return false;
        }

        Matrix4f mvp = new Matrix4f(projection).mul(this.lastSphereMatrix);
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

    public void renderSphereHighlight(UIContext context, Matrix4f projection, Area area)
    {
        if (!this.sphereHovered || !this.hasLastSphereMatrix || !this.isSphereInteractive()
            || !BBSSettings.gizmos.get() || projection == null || area == null)
        {
            return;
        }

        Vector2f center = new Vector2f();

        if (!this.computeScreenCenter(projection, area.x, area.y, area.w, area.h, center))
        {
            return;
        }

        float radius = this.computeScreenRadius(projection, area.x, area.y, area.w, area.h);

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
            || !this.lastMaskMatrix.equals(this.lastSphereMatrix)
            || !this.lastMaskProjection.equals(projection);

        if (moved)
        {
            context.batcher.flush();
            try (RenderPassState state = new RenderPassState())
            {
                GlStateManager._disableScissorTest();
                this.sphereHighlight.getFramebuffer().bind();
                this.sphereHighlight.getFramebuffer().clear();

                RenderSystem.viewport(
                    Math.round(-(rectX - area.x) * scaleX),
                    Math.round(-(area.ey() - rectY - rh) * scaleY),
                    Math.round(area.w * scaleX),
                    Math.round(area.h * scaleY)
                );

                RenderSystem.disableDepthTest();

                float baseRing = 0.22F * BBSSettings.axesScale.get();
                float radiusScale = baseRing > 1.0E-6F ? this.lastSphereLocalRadius / baseRing : 1F;

                /* drawSphere overwrites shader color — encode stencil id in the vertex tint. */
                this.rings.drawSphere(
                    this.lastSphereMatrix, projection,
                    STENCIL_TRACKBALL / 255F, 0F, 0F, 1F, radiusScale);
                RenderSystem.enableDepthTest();

                this.sphereHighlight.unbind();
            }

            this.lastMaskMatrix.set(this.lastSphereMatrix);
            this.lastMaskProjection.set(projection);
            this.lastMaskX = rectX;
            this.lastMaskY = rectY;
            this.lastMaskW = pw;
            this.lastMaskH = ph;
            this.maskValid = true;
        }

        ShaderProgram previewProgram = BBSShaders.getPickerPreviewProgram();
        GlUniform target = previewProgram.getUniform("Target");

        if (target != null)
        {
            target.set(STENCIL_TRACKBALL);
        }

        GlUniform highlight = previewProgram.getUniform("HighlightColor");

        if (highlight != null)
        {
            int color = BBSSettings.stencilHighlightColor.get();

            highlight.set(Colors.getR(color), Colors.getG(color), Colors.getB(color), Colors.getA(color));
        }

        RenderSystem.enableBlend();
        context.batcher.texturedBox(BBSShaders::getPickerPreviewProgram, texture.id, Colors.WHITE, rectX, rectY, rw, rh, 0, ph, pw, 0, texture.width, texture.height);
    }

    public boolean start(int index, int mouseX, int mouseY, UIPropTransform transform)
    {
        return this.start(index, mouseX, mouseY, transform, null);
    }

    public boolean start(int index, int mouseX, int mouseY, UIPropTransform transform, GizmoDrag drag)
    {
        if (!BBSSettings.gizmos.get())
        {
            return false;
        }

        Handle handle = Handle.byIndex(index);

        if (handle == null || !this.mask.allows(handle))
        {
            return false;
        }

        this.index = index;
        this.mouseX = mouseX;
        this.mouseY = mouseY;

        this.currentGesture = transform == null ? null : transform.getGesture();

        if (this.currentGesture != null)
        {
            TransformGesture gesture = this.currentGesture;

            switch (handle.op)
            {
                case MOVE:
                case SCALE:
                case ROTATE:
                    gesture.enableMode(handle.op.transformOp, handle.axis, handle.axis2, drag);
                    break;
                case SCALE_ALL:
                    gesture.enableUniformScale(drag);
                    break;
                case SCREEN:
                    gesture.enableScreenTranslate(drag);
                    break;
                case TRACKBALL:
                    if (Element.SPHERE.isVisible())
                    {
                        gesture.enableSphereRotate(drag);
                    }
                    break;
                case VIEW:
                    gesture.enableViewRotate(drag);
                    break;
            }
        }

        return true;
    }

    public void trackGesture(TransformGesture gesture)
    {
        this.currentGesture = gesture;
    }

    public TransformGesture getTrackedGesture()
    {
        return this.currentGesture;
    }

    public void clearTrackedGesture(TransformGesture gesture)
    {
        if (this.currentGesture == gesture)
        {
            this.currentGesture = null;
            this.bakedGesture = null;

            if (this.index < STENCIL_X || this.index > STENCIL_MAX)
            {
                this.index = -1;
            }
        }
    }

    public void stop()
    {
        this.index = -1;

        TransformGesture gesture = this.currentGesture;

        if (gesture == null)
        {
            return;
        }

        /* Hotkey modal (G/S/R) confirms only via LMB / Enter. Generic mouse-up
         * (orbit, UI chrome, menu release) must not commit the preview. */
        if (gesture.isHotkeyMode())
        {
            return;
        }

        gesture.accept();
        this.currentGesture = null;
    }

    public void render(MatrixStack stack)
    {
        this.render(stack, HandleMask.ALL);
    }

    public void render(MatrixStack stack, HandleMask mask)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        this.ensureDefaultMode();
        this.mask = mask == null ? HandleMask.ALL : mask;

        stack.push();
        this.removePlacementScale(stack);
        this.captureRenderMatrix(stack);
        this.drawGizmo(stack);
        stack.pop();
    }

    public void captureVisual(MatrixStack stack)
    {
        this.captureVisual(stack, HandleMask.ALL);
    }

    public void captureVisual(MatrixStack stack, HandleMask mask)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        this.ensureDefaultMode();
        this.mask = mask == null ? HandleMask.ALL : mask;

        stack.push();
        this.removePlacementScale(stack);
        this.captureRenderMatrix(stack);
        stack.pop();
    }

    public void renderInterface(UIContext context, Matrix4f projection, Area area)
    {
        if (BBSRendering.isIrisShadowPass() || !this.hasLastRenderMatrix
            || context == null || projection == null || area == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        this.setViewportHeight(area.h);

        context.batcher.flush();

        MatrixStackUtils.cacheMatrices();
        RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_Z);

        /* Match form preview / 2.2 film overlay — not UIUtils.viewportArea (GUI scale only). */
        UIUtils.viewportAreaModelPreview(area, context.menu.width, context.menu.height);

        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, this.lastRenderMatrix);

        RenderSystem.disableDepthTest();
        this.drawGizmo(stack);
        RenderSystem.enableDepthTest();

        RenderSystem.viewport(0, 0, mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        MatrixStackUtils.restoreMatrices();

        RenderSystem.depthFunc(GL11.GL_ALWAYS);
    }

    /** Compute sphere placement from the last stencil render matrix without drawing. */
    public void updateSpherePlacement()
    {
        if (!this.hasLastRenderMatrix || !BBSSettings.gizmos.get())
        {
            return;
        }

        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, this.lastRenderMatrix);
        this.applyBakedRotation(stack);

        float distanceScale = this.getDistanceScale(stack);

        stack.push();
        stack.scale(distanceScale, distanceScale, distanceScale);
        this.updateFlipSigns(stack);

        GizmoHandleLayout.Layout layout = GizmoHandleLayout.layout(
            this.activeDragHandle(), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, false);

        this.lastDistanceScale = distanceScale;
        this.lastSphereLocalRadius = GizmoHandleLayout.trackballRadius(layout);
        this.lastSphereMatrix.set(stack.peek().getPositionMatrix());
        this.hasLastSphereMatrix = true;
        stack.pop();
    }

    private void drawGizmo(MatrixStack stack)
    {
        this.applyBakedRotation(stack);

        float distanceScale = this.getDistanceScale(stack);

        stack.push();
        stack.scale(distanceScale, distanceScale, distanceScale);

        if (BBSSettings.gizmos.get())
        {
            this.updateFlipSigns(stack);

            GizmoHandleLayout.Layout layout = GizmoHandleLayout.layout(
                this.activeDragHandle(), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, false);

            /* Visual / pick space (already distance-scaled). Hover uses lastSphereMatrix. */
            this.lastDistanceScale = distanceScale;
            this.lastSphereLocalRadius = GizmoHandleLayout.trackballRadius(layout);
            this.lastSphereMatrix.set(stack.peek().getPositionMatrix());
            this.hasLastSphereMatrix = true;
            this.drawOccludedGizmo(stack);
        }
        else
        {
            Draw.coolerAxes(stack, 0.25F, 0.008F);
        }

        stack.pop();
        this.drawInfiniteLine(stack);
    }

    private void drawOccludedGizmo(MatrixStack stack)
    {
        float opacity = BBSSettings.gizmoOpacity.get();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);

        GL11.glDepthRange(1D, 1D);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.colorMask(false, false, false, false);
        this.drawAxes(stack);

        GL11.glDepthRange(0D, 1D);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, opacity);
        this.drawAxes(stack);

        /* Frosted trackball after handles — visual only, never in the depth-prime pass. */
        this.drawFrostedTrackball(stack, opacity);

        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.setShaderColor(1F, 1F, 1F, opacity);
        GizmoPie.draw(stack, this.currentGesture, this.ringDragGesture());
        RenderSystem.depthMask(true);

        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }

    /**
     * Translucent white trackball. Kept out of stencil so bones under the sphere stay pickable.
     * Hover (when no other handle wins the pick) brightens slightly.
     */
    private void drawFrostedTrackball(MatrixStack stack, float opacity)
    {
        if (!Element.SPHERE.isVisible() || !this.mask.allows(Op.TRACKBALL))
        {
            return;
        }

        float baseRing = 0.22F * BBSSettings.axesScale.get();

        if (baseRing <= 1.0E-6F || this.lastSphereLocalRadius <= 1.0E-6F)
        {
            return;
        }

        boolean lit = this.isSphereDragging() || this.sphereHovered;
        float alpha = lit ? 0.48F : 0.14F;
        float shade = lit ? 1.0F : 0.92F;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        this.rings.drawSphere(
            stack.peek().getPositionMatrix(),
            RenderSystem.getProjectionMatrix(),
            shade, shade, shade, alpha * opacity,
            this.lastSphereLocalRadius / baseRing
        );
        RenderSystem.depthMask(true);
    }

    private float getDistanceScale(MatrixStack stack)
    {
        return GizmoSize.getScale(stack.peek().getPositionMatrix(), RenderSystem.getProjectionMatrix(), this.viewportHeight);
    }

    private void drawInfiniteLine(MatrixStack stack)
    {
        int debugIndex = this.currentGesture != null && this.currentGesture.isEditing()
            ? this.currentGesture.getDebugLineStencilIndex()
            : this.index;

        if (debugIndex < STENCIL_X || debugIndex > STENCIL_ZY)
        {
            return;
        }

        float lengthMul = BBSSettings.gizmoGuideLength == null ? 2F : BBSSettings.gizmoGuideLength.get();
        float thicknessMul = BBSSettings.gizmoGuideThickness == null ? 2F : BBSSettings.gizmoGuideThickness.get();
        float alpha = BBSSettings.gizmoGuideOpacity == null ? 0.35F : BBSSettings.gizmoGuideOpacity.get();

        stack.push();
        this.orientGuide(stack);

        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        float size = 50F * lengthMul;
        float t = 0.0025F * thicknessMul;

        if (debugIndex == STENCIL_X || debugIndex == STENCIL_XZ || debugIndex == STENCIL_XY)
        {
            Draw.fillBox(builder, stack, -size, -t, -t, size, t, t, Colors.setA(Colors.RED, alpha));
        }

        if (debugIndex == STENCIL_Y || debugIndex == STENCIL_XY || debugIndex == STENCIL_ZY)
        {
            Draw.fillBox(builder, stack, -t, -size, -t, t, size, t, Colors.setA(Colors.GREEN, alpha));
        }

        if (debugIndex == STENCIL_Z || debugIndex == STENCIL_XZ || debugIndex == STENCIL_ZY)
        {
            Draw.fillBox(builder, stack, -t, -t, -size, t, t, size, Colors.setA(Colors.BLUE, alpha));
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            BufferRenderer.drawWithGlobalProgram(built);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        }

        stack.pop();
    }

    /**
     * Camera-facing axis signs. Uses gizmo-local camera position (inverse MV, same as 2.2)
     * plus a small hysteresis band so handles do not flicker when the camera skims a plane.
     */
    private void updateFlipSigns(MatrixStack stack)
    {
        if (BBSSettings.gizmoFlipAxes != null && !BBSSettings.gizmoFlipAxes.get())
        {
            this.lastSx = 1F;
            this.lastSy = 1F;
            this.lastSz = 1F;

            return;
        }

        /* Keep signs stable while a handle or trackball drag is active (2.2: index == -1). */
        if (this.index >= STENCIL_X && this.index <= STENCIL_MAX)
        {
            return;
        }

        if (this.currentGesture != null && this.currentGesture.isEditing())
        {
            return;
        }

        Matrix4f matrix = stack.peek().getPositionMatrix();
        Matrix4f inverse = new Matrix4f(matrix);

        if (!Float.isFinite(inverse.determinant()) || Math.abs(inverse.determinant()) < 1.0E-8F)
        {
            return;
        }

        inverse.invert();

        Vector4f cam = inverse.transform(new Vector4f(0F, 0F, 0F, 1F));
        float dist = (float) Math.sqrt(cam.x * cam.x + cam.y * cam.y + cam.z * cam.z);
        float band = Math.max(0.02F, dist * 0.02F);

        this.lastSx = this.flipSignWithHysteresis(cam.x, this.lastSx, band);
        this.lastSy = this.flipSignWithHysteresis(cam.y, this.lastSy, band);
        this.lastSz = this.flipSignWithHysteresis(cam.z, this.lastSz, band);
    }

    private float flipSignWithHysteresis(float camComponent, float previous, float band)
    {
        if (camComponent > band)
        {
            return 1F;
        }

        if (camComponent < -band)
        {
            return -1F;
        }

        return previous;
    }

    private void orientGuide(MatrixStack stack)
    {
        TransformGesture gesture = this.currentGesture;
        GizmoDrag drag = gesture == null ? null : gesture.drag();

        if (drag == null || !this.hasLastCameraView)
        {
            return;
        }

        Matrix4f matrix = stack.peek().getPositionMatrix();
        Vector3f translation = matrix.getTranslation(new Vector3f());
        Matrix3f basis = this.lastCameraView.get3x3(new Matrix3f()).mul(drag.frameBasis(gesture.space()));

        matrix.set(new Matrix4f(basis).setTranslation(translation));
    }

    private Handle activeDragHandle()
    {
        TransformGesture gesture = this.currentGesture;

        if (!BBSSettings.hideInactiveHandles.get() || gesture == null || !gesture.isEditing())
        {
            return null;
        }

        TransformOp op = gesture.getOp();
        Axis axis = gesture.getAxis();

        if (op == TransformOp.ROTATE)
        {
            if (gesture.isSphereRotate()) return Handle.TRACKBALL;
            if (gesture.isViewRotate()) return Handle.VIEW;
            if (axis == Axis.X) return Handle.ROTATE_X;
            if (axis == Axis.Y) return Handle.ROTATE_Y;
            if (axis == Axis.Z) return Handle.ROTATE_Z;

            return null;
        }

        if (op == TransformOp.TRANSLATE && gesture.isScreenTranslate())
        {
            return Handle.SCREEN;
        }

        if (op == TransformOp.SCALE && gesture.isScaleAll())
        {
            return Handle.SCALE_ALL;
        }

        Op handleOp = op == TransformOp.SCALE ? Op.SCALE : Op.MOVE;
        Axis axis2 = gesture.getAxis2();

        for (Handle handle : Handle.values())
        {
            if (handle.op != handleOp)
            {
                continue;
            }

            boolean matches = axis2 == null
                ? handle.axis == axis && handle.axis2 == null
                : (handle.axis == axis && handle.axis2 == axis2) || (handle.axis == axis2 && handle.axis2 == axis);

            if (matches)
            {
                return handle;
            }
        }

        return null;
    }

    private float innerScale()
    {
        return Element.ROTATE.isVisible() && this.mask.allows(Op.ROTATE) ? INNER_SCALE : 1F;
    }

    private static float dimmed(float channel, boolean constrained)
    {
        return constrained ? channel * 0.25F + 0.3F : channel;
    }

    public void renderStencil(MatrixStack stack)
    {
        this.renderStencil(stack, HandleMask.ALL);
    }

    public void renderStencil(MatrixStack stack, StencilMap map)
    {
        this.renderStencil(stack, HandleMask.ALL);
    }

    public void renderStencil(MatrixStack stack, StencilMap map, HandleMask mask)
    {
        this.renderStencil(stack, mask);
    }

    public void renderStencil(MatrixStack stack, HandleMask mask)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (!BBSSettings.gizmos.get())
        {
            return;
        }

        this.mask = mask == null ? HandleMask.ALL : mask;

        stack.push();
        this.removePlacementScale(stack);
        this.captureRenderMatrix(stack);
        this.drawStencilAxes(stack);
        stack.pop();
    }

    private void drawStencilAxes(MatrixStack stack)
    {
        this.applyBakedRotation(stack);

        float distanceScale = this.getDistanceScale(stack);

        stack.push();
        stack.scale(distanceScale, distanceScale, distanceScale);
        this.drawStencilHandles(stack);
        stack.pop();
    }

    public void renderStencilInterface(UIContext context, Matrix4f projection, Area area)
    {
        if (BBSRendering.isIrisShadowPass() || !this.hasLastRenderMatrix
            || context == null || projection == null || area == null || !BBSSettings.gizmos.get())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();

        this.setViewportHeight(area.h);

        MatrixStackUtils.cacheMatrices();
        RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_Z);

        UIUtils.viewportAreaModelPreview(area, context.menu.width, context.menu.height);

        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, this.lastRenderMatrix);

        this.drawStencilAxes(stack);

        RenderSystem.viewport(0, 0, mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        MatrixStackUtils.restoreMatrices();
    }

    private void removePlacementScale(MatrixStack stack)
    {
        Matrix4f matrix = stack.peek().getPositionMatrix();
        Vector3f translation = matrix.getTranslation(new Vector3f());
        Matrix3f basis = GizmoDrag.basisOf(matrix);

        matrix.set(new Matrix4f(basis).setTranslation(translation));
        stack.peek().getNormalMatrix().set(basis);
    }

    private void captureRenderMatrix(MatrixStack stack)
    {
        this.lastRenderMatrix.set(stack.peek().getPositionMatrix());
        this.hasLastRenderMatrix = true;
    }

    public void forgetPlacement()
    {
        this.hasLastRenderMatrix = false;
        this.hasLastSphereMatrix = false;
        this.hasLastCameraView = false;
        this.lastSphereLocalRadius = 0F;
        this.lastDistanceScale = 1F;
    }

    /**
     * Compose a camera-relative gizmo placement with the active view matrix.
     * If {@code captured} already includes the view (Iris / baked MV), composing again
     * collapses the origin toward the camera — keep the baked matrix in that case (2.2).
     */
    public static Matrix4f composeVisualMatrix(Matrix4f captured, Matrix4f cameraMatrix, Matrix4f dest)
    {
        Matrix4f baked = new Matrix4f(captured);
        Matrix4f composed = new Matrix4f(cameraMatrix).mul(captured);
        float bakedDist = viewOriginLengthSq(baked);
        float composedDist = viewOriginLengthSq(composed);

        if (bakedDist > 1.0E-6F && composedDist < bakedDist * 0.49F)
        {
            dest.set(baked);
        }
        else
        {
            dest.set(composed);
        }

        return dest;
    }

    /**
     * Bake {@link RenderSystem#getModelViewMatrix()} into a world/entity placement for
     * overlay capture. Uses {@link #composeVisualMatrix} so a second bake (Iris stack that
     * already contains the view) cannot collapse camera distance and shrink keep-screen-size ~2×.
     */
    public static void bakeModelViewForCapture(Matrix4f placement)
    {
        if (placement == null)
        {
            return;
        }

        Matrix4f composed = new Matrix4f();

        composeVisualMatrix(placement, new Matrix4f(RenderSystem.getModelViewMatrix()), composed);
        placement.set(composed);
    }

    private static float viewOriginLengthSq(Matrix4f view)
    {
        float x = view.m30();
        float y = view.m31();
        float z = view.m32();

        return x * x + y * y + z * z;
    }

    public void reorientForSpace(MatrixStack stack, TransformSpace space, Matrix4f cameraView, Matrix3f globalAxes)
    {
        this.hasLastCameraView = cameraView != null;

        if (cameraView != null)
        {
            this.lastCameraView.set(cameraView);
        }

        if (space == null || space == TransformSpace.LOCAL || space == TransformSpace.PARENT || cameraView == null)
        {
            return;
        }

        Matrix4f matrix = stack.peek().getPositionMatrix();
        Vector3f translation = matrix.getTranslation(new Vector3f());
        Matrix3f basis = GizmoDrag.stackBasisForSpace(space, cameraView, globalAxes);

        matrix.set(new Matrix4f(basis).setTranslation(translation));
    }

    private void applyBakedRotation(MatrixStack stack)
    {
        DragStrategy gesture = this.ringDragGesture();

        if (gesture == null)
        {
            this.bakedGesture = null;

            return;
        }

        if (this.bakedGesture != gesture)
        {
            this.bakedRotationMatrix.set(stack.peek().getPositionMatrix());
            this.bakedGesture = gesture;
        }

        stack.peek().getPositionMatrix().set(this.bakedRotationMatrix);
    }

    private DragStrategy ringDragGesture()
    {
        TransformGesture gesture = this.currentGesture;

        if (gesture == null
            || !gesture.isEditing()
            || gesture.getOp() != TransformOp.ROTATE
            || gesture.isSphereRotate()
            || gesture.isViewRotate())
        {
            return null;
        }

        return gesture.getStrategy();
    }

    private void drawAxes(MatrixStack stack)
    {
        GizmoHandleLayout.Layout layout = GizmoHandleLayout.layout(
            this.activeDragHandle(), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, false);

        Handle active = layout.active;

        BufferBuilder builder = null;
        boolean building = false;

        if (layout.showRotate)
        {
            boolean constrained = this.currentGesture != null && this.currentGesture.rotationConstrained();

            GizmoHandleLayout.collectRings(layout, new GizmoHandleLayout.RingSink()
            {
                @Override
                public void ring(Handle handle, Axis axis, float radius, float ringThickness, int color)
                {
                    Gizmo.this.rings.drawOccluded(stack, axis, radius, ringThickness,
                        dimmed(Colors.getR(color), constrained),
                        dimmed(Colors.getG(color), constrained),
                        dimmed(Colors.getB(color), constrained));
                }

                @Override
                public void viewRing(Handle handle, int color)
                {
                    float alpha = Colors.getA(color) * BBSSettings.gizmoOpacity.get() * (constrained ? 0.35F : 1F);
                    float thickness = GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness;
                    float radius = layout.ringRadius * GizmoRings.VIEW_RING_SCALE;

                    Gizmo.this.rings.drawBillboard(stack, radius, thickness,
                        Colors.getR(color), Colors.getG(color), Colors.getB(color), alpha);
                }
            });
        }

        if (layout.showsBoxes())
        {
            builder = Tessellator.getInstance().getBuffer();
            builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            building = true;

            final BufferBuilder b = builder;

            GizmoHandleLayout.collectHandles(layout, new GizmoHandleLayout.HandleSink()
            {
                @Override
                public void box(Handle handle, float x1, float y1, float z1, float x2, float y2, float z2, int color)
                {
                    Draw.fillBox(b, stack, x1, y1, z1, x2, y2, z2, color);
                }

                @Override
                public void cone(Handle handle, float apexX, float apexY, float apexZ, float baseX, float baseY, float baseZ, float radius, int segments, int color)
                {
                    Draw.cone(b, stack, apexX, apexY, apexZ, baseX, baseY, baseZ, radius, segments, color);
                }
            });
        }

        if (active == null)
        {
            float centreHalf = GizmoHandleLayout.idleCentreHalf(layout);

            if (!building)
            {
                builder = Tessellator.getInstance().getBuffer();
                builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
                building = true;
            }

            Draw.fillBox(builder, stack, -centreHalf, -centreHalf, -centreHalf, centreHalf, centreHalf, centreHalf, Colors.WHITE);
        }

        if (building && builder != null)
        {
            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, BBSSettings.gizmoOpacity.get());
                RenderSystem.setShader(GameRenderer::getPositionColorProgram);
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }
    }

    private void drawStencilHandles(MatrixStack stack)
    {
        GizmoHandleLayout.Layout layout = GizmoHandleLayout.layout(
            this.activeDragHandle(), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, true);

        RenderSystem.disableDepthTest();

        if (layout.showRotate)
        {
            GizmoHandleLayout.collectRings(layout, new GizmoHandleLayout.RingSink()
            {
                @Override
                public void ring(Handle handle, Axis axis, float radius, float ringThickness, int color)
                {
                    Gizmo.this.rings.drawOccluded(stack, axis, radius, ringThickness, handle.index / 255F, 0F, 0F);
                }

                @Override
                public void viewRing(Handle handle, int color)
                {
                    float thickness = GizmoHandleLayout.RING_THICKNESS_FACTOR * layout.scale * layout.thickness;
                    float radius = layout.ringRadius * GizmoRings.VIEW_RING_SCALE;

                    Gizmo.this.rings.drawBillboard(stack, radius, thickness, handle.index / 255F, 0F, 0F, 1F);
                }
            });
        }

        if (layout.showsBoxes())
        {
            BufferBuilder builder = Tessellator.getInstance().getBuffer();
            builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

            GizmoHandleLayout.collectHandles(layout, new GizmoHandleLayout.HandleSink()
            {
                @Override
                public void box(Handle handle, float x1, float y1, float z1, float x2, float y2, float z2, int color)
                {
                    Draw.fillBox(builder, stack, x1, y1, z1, x2, y2, z2, handle.index / 255F, 0F, 0F, 1F);
                }

                @Override
                public void centreMask(float half)
                {
                    Draw.fillBox(builder, stack, -half, -half, -half, half, half, half, 0F, 0F, 0F, 1F);
                }
            });

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                RenderSystem.setShader(GameRenderer::getPositionColorProgram);
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }

        RenderSystem.enableDepthTest();
    }

    public static enum Element
    {
        TRANSLATE(() -> BBSSettings.gizmoShowTranslate),
        SCALE(() -> BBSSettings.gizmoShowScale),
        ROTATE(() -> BBSSettings.gizmoShowRotate),
        VIEW_ROTATE(() -> BBSSettings.gizmoShowViewRotate),
        SPHERE(() -> BBSSettings.gizmoShowSphere);

        private final Supplier<ValueBoolean> setting;

        Element(Supplier<ValueBoolean> setting)
        {
            this.setting = setting;
        }

        public boolean isVisible()
        {
            if (!Gizmo.INSTANCE.getMode().allows(this))
            {
                return false;
            }

            ValueBoolean value = this.setting.get();

            return value == null || value.get();
        }
    }

    public static final class HandleMask
    {
        public static final HandleMask ALL = new HandleMask(EnumSet.allOf(Op.class), EnumSet.allOf(Axis.class));

        private final EnumSet<Op> ops;
        private final EnumSet<Axis> rotateAxes;

        public static HandleMask of(EnumSet<Op> ops, EnumSet<Axis> rotateAxes)
        {
            return new HandleMask(ops, rotateAxes);
        }

        private HandleMask(EnumSet<Op> ops, EnumSet<Axis> rotateAxes)
        {
            this.ops = EnumSet.copyOf(ops);
            this.rotateAxes = EnumSet.copyOf(rotateAxes);
        }

        public boolean allows(Op op)
        {
            return this.ops.contains(op);
        }

        public boolean allowsRotateAxis(Axis axis)
        {
            return this.rotateAxes.contains(axis);
        }

        public boolean allows(Handle handle)
        {
            if (handle == null || !this.allows(handle.op))
            {
                return false;
            }

            return handle.op != Op.ROTATE || this.allowsRotateAxis(handle.axis);
        }
    }

    public static enum Op
    {
        MOVE(TransformOp.TRANSLATE),
        SCALE(TransformOp.SCALE),
        SCALE_ALL(TransformOp.SCALE),
        ROTATE(TransformOp.ROTATE),
        VIEW(TransformOp.ROTATE),
        TRACKBALL(TransformOp.ROTATE),
        SCREEN(TransformOp.TRANSLATE);

        public final TransformOp transformOp;

        Op(TransformOp transformOp)
        {
            this.transformOp = transformOp;
        }
    }

    public static enum Handle
    {
        MOVE_X(STENCIL_X, Op.MOVE, Axis.X, null),
        MOVE_Y(STENCIL_Y, Op.MOVE, Axis.Y, null),
        MOVE_Z(STENCIL_Z, Op.MOVE, Axis.Z, null),
        MOVE_XZ(STENCIL_XZ, Op.MOVE, Axis.X, Axis.Z),
        MOVE_XY(STENCIL_XY, Op.MOVE, Axis.X, Axis.Y),
        MOVE_ZY(STENCIL_ZY, Op.MOVE, Axis.Z, Axis.Y),
        SCALE_X(STENCIL_SCALE_X, Op.SCALE, Axis.X, null),
        SCALE_Y(STENCIL_SCALE_Y, Op.SCALE, Axis.Y, null),
        SCALE_Z(STENCIL_SCALE_Z, Op.SCALE, Axis.Z, null),
        SCALE_XZ(STENCIL_SCALE_XZ, Op.SCALE, Axis.X, Axis.Z),
        SCALE_XY(STENCIL_SCALE_XY, Op.SCALE, Axis.X, Axis.Y),
        SCALE_ZY(STENCIL_SCALE_ZY, Op.SCALE, Axis.Z, Axis.Y),
        ROTATE_X(STENCIL_ROTATE_X, Op.ROTATE, Axis.X, null),
        ROTATE_Y(STENCIL_ROTATE_Y, Op.ROTATE, Axis.Y, null),
        ROTATE_Z(STENCIL_ROTATE_Z, Op.ROTATE, Axis.Z, null),
        TRACKBALL(STENCIL_TRACKBALL, Op.TRACKBALL, null, null),
        VIEW(STENCIL_VIEW, Op.VIEW, null, null),
        SCREEN(STENCIL_SCREEN, Op.SCREEN, null, null),
        SCALE_ALL(STENCIL_SCALE_ALL, Op.SCALE_ALL, null, null);

        public final int index;
        public final Op op;
        public final Axis axis;
        public final Axis axis2;

        Handle(int index, Op op, Axis axis, Axis axis2)
        {
            this.index = index;
            this.op = op;
            this.axis = axis;
            this.axis2 = axis2;
        }

        public static Handle byIndex(int index)
        {
            for (Handle handle : values())
            {
                if (handle.index == index)
                {
                    return handle;
                }
            }

            return null;
        }
    }
}
