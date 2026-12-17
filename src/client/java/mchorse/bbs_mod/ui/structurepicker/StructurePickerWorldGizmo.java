package mchorse.bbs_mod.ui.structurepicker;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.client.structurepicker.StructurePickerClient;
import mchorse.bbs_mod.client.structurepicker.StructurePickerRay;
import mchorse.bbs_mod.client.structurepicker.StructurePickerSession;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoDrawMode;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;

import java.util.EnumSet;
import java.util.List;

/**
 * Hosts the shared BBS translation gizmo over the active structure region's points or box,
 * and handles viewport ray-picking for Point 1, Point 2, and regions.
 */
public final class StructurePickerWorldGizmo implements GizmoViewport
{
    public enum Target
    {
        POS1,
        POS2,
        BOX
    }

    private static final Gizmo.HandleMask TRANSLATE_ONLY = Gizmo.HandleMask.of(
        EnumSet.of(Gizmo.Op.MOVE, Gizmo.Op.SCREEN),
        EnumSet.noneOf(Axis.class)
    );

    private final UIStructurePickerPreview preview;
    private final Runnable onChanged;
    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final GizmoInteraction interaction = new GizmoInteraction(this);
    private final Matrix4f lastProjection = new Matrix4f();
    private final Matrix4f lastView = new Matrix4f();
    private final Vector3d lastCameraPos = new Vector3d();
    private final Transform dragTransform = new Transform();
    private final UIPropTransform transformHost = new UIPropTransform();

    private Target target = Target.POS1;
    private boolean captured;
    private boolean dragging;
    private int dragRegionIndex = -1;
    private StructurePickerRegion dragBaseRegion;
    private final Vector3d dragBaseWorld = new Vector3d();

    public StructurePickerWorldGizmo(UIStructurePickerPreview preview, Runnable onChanged)
    {
        this.preview = preview;
        this.onChanged = onChanged;

        this.transformHost.setTransform(this.dragTransform);
        this.transformHost.callbacks(this::onDragStart, this::onDragUpdate, this::onDragEnd);
        this.transformHost.setVisible(false);
    }

    public UIPropTransform getTransformHost()
    {
        return this.transformHost;
    }

    public Target getTarget()
    {
        return this.target;
    }

    public void setTarget(Target target)
    {
        if (target != null && this.target != target)
        {
            this.stopDragOnly();
            this.target = target;
        }
    }

    public void beginFrame()
    {
        this.captured = false;
    }

    public void captureWorld(Vec3d cameraPos, Matrix4f projection, Matrix4f view)
    {
        this.lastCameraPos.set(cameraPos.x, cameraPos.y, cameraPos.z);
        this.lastProjection.set(projection);
        this.lastView.set(view);
        this.captured = true;
    }

    public void render(UIContext context)
    {
        StructurePickerSession session = StructurePickerClient.get().getSession();
        int index = session.getSingleSelectedIndex();

        if (!this.captured)
        {
            this.stencil.clearPicking();
            session.setHovered(-1);

            return;
        }

        this.updateHover(context, session);

        if (index < 0 || !UIBaseMenu.shouldRenderAxes())
        {
            this.stencil.clearPicking();

            return;
        }

        StructurePickerRegion region = session.getRegions().get(index);

        if (!region.isBox() && this.target != Target.BOX)
        {
            this.target = Target.BOX;
        }

        Vector3d worldPos = this.getActiveWorldPos(region);
        Area area = this.getGizmoArea();

        if (area.w <= 0 || area.h <= 0)
        {
            this.stencil.clearPicking();

            return;
        }

        Matrix4f placement = new Matrix4f(this.lastView).translate(
            (float) (worldPos.x - this.lastCameraPos.x),
            (float) (worldPos.y - this.lastCameraPos.y),
            (float) (worldPos.z - this.lastCameraPos.z)
        );
        MatrixStack matrices = new MatrixStack();

        MatrixStackUtils.multiply(matrices, placement);

        GizmoDrawMode previousMode = Gizmo.INSTANCE.getMode();
        boolean switchMode = !previousMode.allows(Gizmo.Element.TRANSLATE);

        if (switchMode)
        {
            Gizmo.INSTANCE.setMode(GizmoDrawMode.TRANSLATE);
        }

        try
        {
            Gizmo.INSTANCE.setViewportHeight(area.h);
            Gizmo.INSTANCE.captureVisual(matrices, TRANSLATE_ONLY);
            this.renderStencil(context, area, matrices);
            this.interaction.renderGizmo(context);
        }
        finally
        {
            if (switchMode)
            {
                Gizmo.INSTANCE.setMode(previousMode);
            }
        }

        this.interaction.update(context);
        this.interaction.renderReadout(context);
    }

    private void renderStencil(UIContext context, Area area, MatrixStack matrices)
    {
        if (!area.isInside(context))
        {
            this.stencil.clearPicking();

            return;
        }

        int[] viewport = UIUtils.currentViewport();
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());

        context.batcher.flush();
        RenderSystem.getModelViewStack().push();
        RenderSystem.getModelViewStack().loadIdentity();
        RenderSystem.applyModelViewMatrix();

        try
        {
            RenderSystem.setProjectionMatrix(this.lastProjection, VertexSorter.BY_Z);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            this.stencil.setup(Link.bbs("structure_picker_gizmo"));
            this.stencil.resizeGUI(area.w, area.h);
            this.stencil.apply();
            Gizmo.INSTANCE.renderStencil(matrices, TRANSLATE_ONLY);
            this.stencil.pickGUI(context, area, BBSSettings.gizmoHoverTolerance.get(), Gizmo.STENCIL_MAX);
            this.stencil.unbind();
        }
        finally
        {
            MinecraftClient.getInstance().getFramebuffer().beginWrite(false);
            UIUtils.restoreViewport(viewport);
            RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_Z);
            RenderSystem.getModelViewStack().pop();
            RenderSystem.applyModelViewMatrix();

            if (scissor)
            {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
            else
            {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    public boolean mouseClicked(UIContext context)
    {
        if (!this.captured || !this.getGizmoArea().isInside(context))
        {
            return false;
        }

        if (this.interaction.mouseClickedHandle(context))
        {
            return true;
        }

        if (context.mouseButton == 0)
        {
            return this.pickInViewport(context);
        }

        return false;
    }

    public boolean mouseReleased(UIContext context)
    {
        boolean handled = this.interaction.mouseReleased(context);

        if (this.dragging && context.mouseButton == 0)
        {
            this.interaction.stop();
            this.finishDrag();

            return true;
        }

        return handled;
    }

    public void stop()
    {
        this.stopDragOnly();
        this.stencil.clearPicking();
        this.captured = false;
        StructurePickerClient.get().getSession().setHovered(-1);
    }

    private void updateHover(UIContext context, StructurePickerSession session)
    {
        Area area = this.getGizmoArea();

        if (this.dragging || !area.isInside(context) || area.w <= 0 || area.h <= 0)
        {
            session.setHovered(-1);

            return;
        }

        if (this.stencil.hasPicked() && this.stencil.getIndex() >= Gizmo.STENCIL_X && this.stencil.getIndex() <= Gizmo.STENCIL_MAX)
        {
            session.setHovered(-1);

            return;
        }

        Vector3f dir = CameraUtils.getMouseDirection(
            this.lastProjection,
            this.lastView,
            context.mouseX,
            context.mouseY,
            area.x,
            area.y,
            area.w,
            area.h
        );

        if (dir.lengthSquared() < 1e-8F)
        {
            session.setHovered(-1);

            return;
        }

        dir.normalize();

        Vec3d origin = new Vec3d(this.lastCameraPos.x, this.lastCameraPos.y, this.lastCameraPos.z);
        Vec3d direction = new Vec3d(dir.x, dir.y, dir.z);

        session.setHovered(findClosestRegion(session, origin, direction));
    }

    private static int findClosestRegion(StructurePickerSession session, Vec3d origin, Vec3d direction)
    {
        List<StructurePickerRegion> regions = session.getRegions();
        int bestIndex = -1;
        double bestDist = Double.MAX_VALUE;

        for (int i = 0; i < regions.size(); i++)
        {
            StructurePickerRegion region = regions.get(i);
            BlockPos min = region.getMin();
            BlockPos max = region.getMax();
            double t = StructurePickerRay.intersectBox(
                origin, direction,
                min.getX(), min.getY(), min.getZ(),
                max.getX() + 1D, max.getY() + 1D, max.getZ() + 1D
            );

            if (t >= 0D && t < bestDist)
            {
                bestDist = t;
                bestIndex = i;
            }
        }

        return bestIndex;
    }

    private void stopDragOnly()
    {
        this.interaction.stop();
        this.finishDrag();
    }

    /** Picks Point 1, Point 2, or a region box directly inside the 16:9 viewport. */
    private boolean pickInViewport(UIContext context)
    {
        Area area = this.getGizmoArea();

        if (area.w <= 0 || area.h <= 0)
        {
            return false;
        }

        Vector3f dir = CameraUtils.getMouseDirection(
            this.lastProjection,
            this.lastView,
            context.mouseX,
            context.mouseY,
            area.x,
            area.y,
            area.w,
            area.h
        );

        if (dir.lengthSquared() < 1e-8F)
        {
            return false;
        }

        dir.normalize();

        Vec3d origin = new Vec3d(this.lastCameraPos.x, this.lastCameraPos.y, this.lastCameraPos.z);
        Vec3d direction = new Vec3d(dir.x, dir.y, dir.z);
        StructurePickerSession session = StructurePickerClient.get().getSession();
        int activeBox = session.getScalableIndex();

        if (activeBox >= 0)
        {
            StructurePickerRegion region = session.getRegions().get(activeBox);
            double t1 = intersectBlock(origin, direction, region.getPos1());
            double t2 = intersectBlock(origin, direction, region.getPos2());

            if (t1 >= 0D || t2 >= 0D)
            {
                Target picked = t1 >= 0D && (t2 < 0D || t1 <= t2) ? Target.POS1 : Target.POS2;

                this.setTarget(picked);
                this.notifyChanged();

                return true;
            }
        }

        int bestIndex = findClosestRegion(session, origin, direction);

        if (bestIndex < 0)
        {
            return false;
        }

        boolean additive = Window.isShiftPressed() || Window.isCtrlPressed();

        if (additive)
        {
            session.select(bestIndex, true);
        }
        else if (bestIndex == session.getSingleSelectedIndex())
        {
            this.setTarget(Target.BOX);
        }
        else
        {
            session.selectOnly(bestIndex);
            this.setTarget(Target.BOX);
        }

        this.notifyChanged();

        return true;
    }

    private static double intersectBlock(Vec3d origin, Vec3d direction, BlockPos pos)
    {
        return StructurePickerRay.intersectBox(
            origin, direction,
            pos.getX(), pos.getY(), pos.getZ(),
            pos.getX() + 1D, pos.getY() + 1D, pos.getZ() + 1D
        );
    }

    private Vector3d getActiveWorldPos(StructurePickerRegion region)
    {
        if (this.dragging)
        {
            return new Vector3d(
                this.dragBaseWorld.x + this.dragTransform.translate.x,
                this.dragBaseWorld.y + this.dragTransform.translate.y,
                this.dragBaseWorld.z + this.dragTransform.translate.z
            );
        }

        return this.getTargetWorldPos(region);
    }

    private Vector3d getTargetWorldPos(StructurePickerRegion region)
    {
        if (region.isBox() && this.target == Target.POS1)
        {
            BlockPos pos = region.getPos1();

            return new Vector3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        }

        if (region.isBox() && this.target == Target.POS2)
        {
            BlockPos pos = region.getPos2();

            return new Vector3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        }

        BlockPos min = region.getMin();
        BlockPos max = region.getMax();

        return new Vector3d(
            (min.getX() + max.getX() + 1D) * 0.5D,
            (min.getY() + max.getY() + 1D) * 0.5D,
            (min.getZ() + max.getZ() + 1D) * 0.5D
        );
    }

    private void onDragStart()
    {
        if (this.dragging)
        {
            return;
        }

        StructurePickerSession session = StructurePickerClient.get().getSession();
        int index = session.getSingleSelectedIndex();

        if (index < 0)
        {
            return;
        }

        this.dragging = true;
        this.dragRegionIndex = index;
        this.dragBaseRegion = session.getRegions().get(index);
        this.dragBaseWorld.set(this.getTargetWorldPos(this.dragBaseRegion));
        session.beginEdit();
    }

    private void onDragUpdate()
    {
        if (!this.dragging || this.dragBaseRegion == null)
        {
            return;
        }

        StructurePickerSession session = StructurePickerClient.get().getSession();

        if (this.dragRegionIndex < 0 || this.dragRegionIndex >= session.getRegions().size())
        {
            return;
        }

        int dx = Math.round(this.dragTransform.translate.x);
        int dy = Math.round(this.dragTransform.translate.y);
        int dz = Math.round(this.dragTransform.translate.z);

        StructurePickerRegion updated;

        if (this.dragBaseRegion.isBox() && this.target == Target.POS1)
        {
            updated = this.dragBaseRegion.withPos1(this.dragBaseRegion.getPos1().add(dx, dy, dz));
        }
        else if (this.dragBaseRegion.isBox() && this.target == Target.POS2)
        {
            updated = this.dragBaseRegion.withPos2(this.dragBaseRegion.getPos2().add(dx, dy, dz));
        }
        else
        {
            updated = this.dragBaseRegion.offset(dx, dy, dz);
        }

        session.replace(this.dragRegionIndex, updated);
        this.notifyChanged();
    }

    private void onDragEnd()
    {
        this.finishDrag();
    }

    private void finishDrag()
    {
        if (!this.dragging)
        {
            return;
        }

        this.dragging = false;
        this.dragRegionIndex = -1;
        this.dragBaseRegion = null;
        this.dragTransform.identity();
        this.transformHost.setTransform(this.dragTransform);
        StructurePickerClient.get().getSession().endEdit();
        this.notifyChanged();
    }

    private void notifyChanged()
    {
        if (this.onChanged != null)
        {
            this.onChanged.run();
        }
    }

    private GizmoDrag buildDrag()
    {
        StructurePickerSession session = StructurePickerClient.get().getSession();
        int index = session.getSingleSelectedIndex();

        if (!this.captured || index < 0)
        {
            return null;
        }

        StructurePickerRegion region = session.getRegions().get(index);
        Vector3d worldPos = this.getTargetWorldPos(region);

        this.dragTransform.identity();
        this.transformHost.setTransform(this.dragTransform);

        Camera camera = new Camera();

        camera.position.set(this.lastCameraPos.x, this.lastCameraPos.y, this.lastCameraPos.z);
        camera.view.set(this.lastView);
        camera.projection.set(this.lastProjection);

        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(camera, this.getGizmoArea());

        if (drag == null)
        {
            return null;
        }

        Matrix4f parentMatrix = new Matrix4f().translate((float) worldPos.x, (float) worldPos.y, (float) worldPos.z);

        drag.setJacobian(GizmoDrag.computeTranslateJacobian(this.dragTransform, () ->
            new Matrix4f(parentMatrix).mul(this.dragTransform.createMatrix()).getTranslation(new Vector3f())));
        drag.setFrameAxes(new Matrix4f(parentMatrix).mul(this.dragTransform.createMatrix()), parentMatrix);

        return drag;
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.stencil;
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.lastProjection;
    }

    @Override
    public Area getGizmoArea()
    {
        return this.preview.getViewport();
    }

    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        GizmoDrag drag = this.buildDrag();

        return drag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.transformHost, drag);
    }

    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {}
}
