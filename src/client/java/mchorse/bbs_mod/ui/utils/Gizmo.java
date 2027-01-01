package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.film.views.GizmoViewState;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.DragStrategy;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.ProjectedSphere;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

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
    private final GizmoSphereHighlight sphereHighlight = new GizmoSphereHighlight();
    private float lastSphereLocalRadius;
    private float lastDistanceScale = 1F;

    private final Matrix4f lastSphereMatrix = new Matrix4f();
    private boolean hasLastSphereMatrix;
    private boolean sphereHovered;

    /** Camera-facing axis signs for translate/scale handles (2.2 {@code lastSx/Y/Z}). */
    private float lastSx = 1F;
    private float lastSy = 1F;
    private float lastSz = 1F;
    private float viewportHeight;
    private HandleMask mask = HandleMask.ALL;

    /* COMBINED until settings load — preserves pre-mode all-handles UX (2.2 defaulted to TRANSLATE). */
    private GizmoDrawMode mode = GizmoDrawMode.COMBINED;
    private boolean appliedDefaultMode;

    public static Matrix4f composeVisualMatrix(Matrix4f captured, Matrix4f cameraMatrix, Matrix4f dest)
    {
        return GizmoGeometryMath.composeVisualMatrix(captured, cameraMatrix, dest);
    }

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

    private Gizmo()
    {}

    public GizmoDrawMode getMode()
    {
        this.ensureDefaultMode();

        return this.mode;
    }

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
        return GizmoGeometryMath.computeWorldOrigin(this.hasLastRenderMatrix, this.lastRenderMatrix, camera, out);
    }

    public boolean computeWorldAxes(Camera camera, Matrix3f out)
    {
        return GizmoGeometryMath.computeWorldAxes(this.hasLastRenderMatrix, this.lastRenderMatrix, camera, out);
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
        return this.sphereHighlight.computeScreenCenter(this.hasLastSphereMatrix, this.lastSphereMatrix, projection, areaX, areaY, areaW, areaH, out);
    }

    public float computeScreenRadius(Matrix4f projection, float areaX, float areaY, float areaW, float areaH)
    {
        return this.sphereHighlight.computeScreenRadius(this.hasLastSphereMatrix, this.lastSphereMatrix, this.lastSphereLocalRadius, projection, areaX, areaY, areaW, areaH);
    }

    public boolean containsSpherePoint(Matrix4f projection, Area area, float mouseX, float mouseY)
    {
        if (!this.hasLastSphereMatrix || projection == null || area == null || area.w <= 0 || area.h <= 0)
        {
            return false;
        }

        float ndcX = (mouseX - area.x) / area.w * 2F - 1F;
        float ndcY = 1F - (mouseY - area.y) / area.h * 2F;

        return ProjectedSphere.contains(new Matrix4f(projection).mul(this.lastSphereMatrix), this.lastSphereLocalRadius, ndcX, ndcY);
    }

    public void renderSphereHighlight(UIContext context, Matrix4f projection, Area area)
    {
        if (!this.sphereHovered || !this.hasLastSphereMatrix || !this.isSphereInteractive()
            || !BBSSettings.gizmos.get() || projection == null || area == null)
        {
            return;
        }

        this.sphereHighlight.renderHighlight(context, projection, area, this.hasLastSphereMatrix, this.lastSphereMatrix, this.lastSphereLocalRadius, this.rings);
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
                    gesture.enableSphereRotate(drag);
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

    /** Whether something is being moved, with the gizmo or with the keys. */
    public boolean isMoving()
    {
        return this.currentGesture != null && this.currentGesture.isEditing();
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

        if (gesture == null || gesture.isHotkeyMode())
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
        GizmoGeometryMath.removePlacementScale(stack);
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
        GizmoGeometryMath.removePlacementScale(stack);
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
        RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);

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
            GizmoGeometryMath.activeDragHandle(this.currentGesture), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, false);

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
                GizmoGeometryMath.activeDragHandle(this.currentGesture), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, false);

            this.lastDistanceScale = distanceScale;
            this.lastSphereLocalRadius = GizmoHandleLayout.trackballRadius(layout);
            this.lastSphereMatrix.set(stack.peek().getPositionMatrix());
            this.hasLastSphereMatrix = true;

            GizmoGeometryPass.drawOccludedGizmo(
                stack,
                layout,
                this.currentGesture,
                this.ringDragGesture(),
                this.rings,
                () ->
                {
                    if (Element.SPHERE.isVisible() && this.mask.allows(Op.TRACKBALL))
                    {
                        this.sphereHighlight.drawFrostedTrackball(
                            stack,
                            BBSSettings.gizmoOpacity.get(),
                            this.lastSphereLocalRadius,
                            this.isSphereDragging() || this.sphereHovered,
                            this.rings
                        );
                    }
                }
            );
        }
        else
        {
            Draw.coolerAxes(stack, 0.25F, 0.008F);
        }

        stack.pop();

        int debugIndex = this.currentGesture != null && this.currentGesture.isEditing()
            ? this.currentGesture.getDebugLineStencilIndex()
            : this.index;

        GizmoGeometryPass.drawInfiniteLine(stack, debugIndex, this.currentGesture, this.hasLastCameraView, this.lastCameraView);
    }

    private float getDistanceScale(MatrixStack stack)
    {
        return GizmoSize.getScale(stack.peek().getPositionMatrix(), RenderSystem.getProjectionMatrix(), this.viewportHeight);
    }

    private void updateFlipSigns(MatrixStack stack)
    {
        if (BBSSettings.gizmoFlipAxes != null && !BBSSettings.gizmoFlipAxes.get())
        {
            this.lastSx = 1F;
            this.lastSy = 1F;
            this.lastSz = 1F;

            return;
        }

        if ((this.index >= STENCIL_X && this.index <= STENCIL_MAX)
            || (this.currentGesture != null && this.currentGesture.isEditing()))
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

        this.lastSx = GizmoGeometryMath.flipSignWithHysteresis(cam.x, this.lastSx, band);
        this.lastSy = GizmoGeometryMath.flipSignWithHysteresis(cam.y, this.lastSy, band);
        this.lastSz = GizmoGeometryMath.flipSignWithHysteresis(cam.z, this.lastSz, band);
    }

    private float innerScale()
    {
        return Element.ROTATE.isVisible() && this.mask.allows(Op.ROTATE) ? INNER_SCALE : 1F;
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
        if (BBSRendering.isIrisShadowPass() || !BBSSettings.gizmos.get())
        {
            return;
        }

        this.mask = mask == null ? HandleMask.ALL : mask;

        stack.push();
        GizmoGeometryMath.removePlacementScale(stack);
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

        GizmoHandleLayout.Layout layout = GizmoHandleLayout.layout(
            GizmoGeometryMath.activeDragHandle(this.currentGesture), this.mask, this.innerScale(), this.lastSx, this.lastSy, this.lastSz, true);

        GizmoGeometryPass.drawStencilHandles(stack, layout, this.rings);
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
        RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);

        UIUtils.viewportAreaModelPreview(area, context.menu.width, context.menu.height);

        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, this.lastRenderMatrix);

        this.drawStencilAxes(stack);

        RenderSystem.viewport(0, 0, mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        MatrixStackUtils.restoreMatrices();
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
