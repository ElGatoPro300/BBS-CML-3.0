package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ik.IKHandles;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformGesture;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Matrix4f;
import org.joml.Vector2f;

/**
 * Shared gizmo interaction handler for any {@link GizmoViewport}.
 */
public class GizmoInteraction
{
    private static final int SPHERE_PICK_MIN_RADIUS_PX = 12;
    /** Drag past this (px) starts to move something; a plain click only picks. */
    private static final int DRAG_THRESHOLD_PX = 4;
    /** Frames the gizmo needs to be drawn on a bone that was just picked, before it can be dragged from there. */
    private static final int PLACEMENT_FRAMES = 2;

    private final GizmoViewport viewport;
    private final Vector2f sphereScreenCenter = new Vector2f();

    private boolean sphereHovered;
    private boolean gizmoActive;
    private boolean pendingSphere;
    private int pendingDownX;
    private int pendingDownY;
    private Form pendingPickForm;
    private String pendingPickBone;
    /** A bone that was picked with the button that is still held: moving the cursor drags it. */
    private Form grabbedForm;
    private String grabbedBone;
    private int grabbedFrames;

    public GizmoInteraction(GizmoViewport viewport)
    {
        this.viewport = viewport;
    }

    public boolean isSphereHovered()
    {
        return this.sphereHovered;
    }

    public boolean mouseClicked(UIContext context)
    {
        return this.mouseClickedHandle(context) || this.mouseClickedSphere(context);
    }

    public boolean mouseClickedHandle(UIContext context)
    {
        if (context.mouseButton != 0)
        {
            return false;
        }

        StencilFormFramebuffer stencil = this.viewport.getGizmoStencil();

        if (stencil.hasPicked() && this.isGizmoHandlePick(stencil))
        {
            return this.startGizmo(context, stencil.getIndex());
        }

        return false;
    }

    public boolean mouseClickedSphere(UIContext context)
    {
        if (context.mouseButton != 0)
        {
            return false;
        }

        this.updateSphereHover(context);

        if (!this.sphereHovered || !Gizmo.INSTANCE.isSphereInteractive() || this.isOtherBone(this.viewport.getGizmoStencil()))
        {
            return false;
        }

        /* Never start trackball on press — wait for drag past threshold (limb click-pick). */
        this.pendingSphere = true;
        this.pendingDownX = context.mouseX;
        this.pendingDownY = context.mouseY;
        this.pendingPickForm = null;
        this.pendingPickBone = null;

        StencilFormFramebuffer stencil = this.viewport.getGizmoStencil();

        if (stencil.hasPicked())
        {
            Pair<Form, String> pair = stencil.getPicked();

            if (pair != null && pair.a != null)
            {
                this.pendingPickForm = pair.a;
                this.pendingPickBone = pair.b == null ? "" : pair.b;
            }
        }

        return true;
    }

    /** Another bone than the one of the gizmo is under the cursor and can be dragged at once: the host picks it, and then {@link #grab}. */
    private boolean isOtherBone(StencilFormFramebuffer stencil)
    {
        Pair<Form, String> pair = stencil.hasPicked() ? stencil.getPicked() : null;

        return pair != null && this.canGrab(pair.a, pair.b) && this.viewport.getGrip(pair.a, pair.b) == GizmoViewport.Grip.OTHER;
    }

    private boolean canGrab(Form form, String bone)
    {
        return form != null && bone != null && !bone.isEmpty() && BBSSettings.gizmoDirectDrag.get()
            && !Window.isCtrlPressed() && !Window.isShiftPressed() && !Window.isAltPressed();
    }

    /** Tells that a press just picked a bone: it is dragged if the cursor moves before the button is released. */
    public void grab(UIContext context, Form form, String bone)
    {
        this.clearPending();

        if (context.mouseButton == 0 && this.canGrab(form, bone))
        {
            this.pendingDownX = context.mouseX;
            this.pendingDownY = context.mouseY;
            this.grabbedForm = form;
            this.grabbedBone = bone;
            this.grabbedFrames = 0;
        }
    }

    public boolean mouseReleased(UIContext context)
    {
        if (context.mouseButton == 0)
        {
            this.grabbedForm = null;
        }

        if (!this.pendingSphere || context.mouseButton != 0)
        {
            return false;
        }

        Form form = this.pendingPickForm;
        String bone = this.pendingPickBone;

        this.clearPending();

        if (form != null)
        {
            this.viewport.pickGizmoForm(context, form, bone);

            return true;
        }

        return true;
    }

    public void update(UIContext context)
    {
        this.pumpDrag(context);
        this.promotePendingPick(context);
        this.dragGrabbed(context);
        this.updateSphereHover(context);
    }

    /**
     * Refresh hover from the last drawn sphere + current stencil. Call before drawing the
     * frosted ball so form-preview highlight matches the cursor in the same frame.
     */
    public void updateSphereHover(UIContext context)
    {
        boolean hover = false;

        if (Gizmo.INSTANCE.isSphereInteractive())
        {
            if (Gizmo.INSTANCE.isSphereDragging())
            {
                hover = true;
            }
            else if (!this.stencilWouldWinSpherePick())
            {
                Matrix4f projection = this.viewport.getGizmoProjection();
                Area area = this.viewport.getGizmoArea();

                if (projection != null && area != null && area.isInside(context)
                    && Gizmo.INSTANCE.computeScreenCenter(projection, area.x, area.y, area.w, area.h, this.sphereScreenCenter))
                {
                    float dx = context.mouseX - this.sphereScreenCenter.x;
                    float dy = context.mouseY - this.sphereScreenCenter.y;

                    hover = Gizmo.INSTANCE.containsSpherePoint(projection, area, context.mouseX, context.mouseY)
                        || dx * dx + dy * dy <= SPHERE_PICK_MIN_RADIUS_PX * SPHERE_PICK_MIN_RADIUS_PX;
                }
            }
        }

        this.sphereHovered = hover;
        Gizmo.INSTANCE.setSphereHovered(hover);
    }

    private void pumpDrag(UIContext context)
    {
        TransformGesture gesture = Gizmo.INSTANCE.getTrackedGesture();

        if (gesture != null)
        {
            gesture.pumpIfHidden(context);
        }

        this.placeMessage(context);
    }

    /** Puts the message of what is being moved in this viewport. */
    public void placeMessage(UIContext context)
    {
        TransformGesture gesture = Gizmo.INSTANCE.getTrackedGesture();
        Area area = this.viewport.getFreeArea();

        if (gesture != null && area != null)
        {
            gesture.showIn(context, area);
        }
    }

    public void renderGizmo(UIContext context)
    {
        Gizmo.INSTANCE.renderInterface(context, this.viewport.getGizmoProjection(), this.viewport.getGizmoArea());
    }

    public void renderSphereHighlight(UIContext context)
    {
        Gizmo.INSTANCE.renderSphereHighlight(context, this.viewport.getGizmoProjection(), this.viewport.getGizmoArea());
    }

    public void renderReadout(UIContext context)
    {
        String readout = Gizmo.INSTANCE.getDragReadout();
        Area area = this.viewport.getGizmoArea();
        Matrix4f projection = this.viewport.getGizmoProjection();

        if (readout == null || area == null || projection == null)
        {
            return;
        }

        Vector2f center = new Vector2f();

        if (!Gizmo.INSTANCE.computeScreenCenter(projection, area.x, area.y, area.w, area.h, center))
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        int x = (int) (center.x - font.getWidth(readout) / 2F);
        int y = (int) (center.y - 28);

        context.batcher.textCard(readout, x, y, Colors.WHITE, Colors.A75);
    }

    public void stop()
    {
        if (this.gizmoActive)
        {
            Gizmo.INSTANCE.stop();
            this.gizmoActive = false;
        }

        this.clearPending();
    }

    private boolean startGizmo(UIContext context, int index)
    {
        if (this.viewport.startGizmo(context, index))
        {
            this.gizmoActive = true;

            return true;
        }

        return false;
    }

    private void promotePendingPick(UIContext context)
    {
        if (!this.pendingSphere)
        {
            return;
        }

        if (this.isDragged(context))
        {
            Form form = this.pendingPickForm;
            String bone = this.pendingPickBone;
            boolean grab = this.canGrab(form, bone) && this.viewport.getGrip(form, bone) == GizmoViewport.Grip.CURRENT;

            this.clearPending();
            this.startGizmo(context, grab ? getHandle(form, bone) : Gizmo.STENCIL_TRACKBALL);
        }
    }

    private boolean isDragged(UIContext context)
    {
        int dx = context.mouseX - this.pendingDownX;
        int dy = context.mouseY - this.pendingDownY;

        return dx * dx + dy * dy > DRAG_THRESHOLD_PX * DRAG_THRESHOLD_PX;
    }

    private void dragGrabbed(UIContext context)
    {
        if (this.grabbedForm == null)
        {
            return;
        }

        /* The release can be taken by something that is over the viewport */
        if (!Window.isMouseButtonPressed(0))
        {
            this.grabbedForm = null;

            return;
        }

        this.grabbedFrames += 1;

        if (this.grabbedFrames >= PLACEMENT_FRAMES && this.isDragged(context))
        {
            Form form = this.grabbedForm;

            this.grabbedForm = null;

            if (this.viewport.getGrip(form, this.grabbedBone) == GizmoViewport.Grip.CURRENT)
            {
                this.startGizmo(context, getHandle(form, this.grabbedBone));
            }
        }
    }

    /** The handle that dragging a bone by itself stands for: what is there to be moved moves, and the rest does what the gizmo shows. */
    private static int getHandle(Form form, String bone)
    {
        GizmoDrawMode mode = Gizmo.INSTANCE.getMode();

        if (mode == GizmoDrawMode.TRANSLATE || IKHandles.isHandle(form, bone))
        {
            return Gizmo.STENCIL_SCREEN;
        }

        return mode == GizmoDrawMode.SCALE ? Gizmo.STENCIL_SCALE_ALL : Gizmo.STENCIL_TRACKBALL;
    }

    /**
     * True when a real gizmo handle (axes/rings/planes) is under the cursor.
     * Form/limb picks use ids from {@link mchorse.bbs_mod.ui.framework.elements.utils.StencilMap#OBJECT_OFFSET}
     * upward. Handle ids ({@link Gizmo#STENCIL_X}–{@link Gizmo#STENCIL_MAX}) are pre-registered
     * in {@code StencilMap.setup()} as {@code Pair(null, name)} — so a non-null pair with a null
     * form still means "handle", not a limb.
     */
    private boolean stencilWouldWinSpherePick()
    {
        return this.isGizmoHandlePick(this.viewport.getGizmoStencil());
    }

    private boolean isGizmoHandlePick(StencilFormFramebuffer stencil)
    {
        if (stencil == null || !stencil.hasPicked())
        {
            return false;
        }

        int index = stencil.getIndex();

        if (index < Gizmo.STENCIL_X || index > Gizmo.STENCIL_MAX)
        {
            return false;
        }

        Pair<Form, String> pair = stencil.getPicked();

        return pair == null || pair.a == null;
    }

    private void clearPending()
    {
        this.pendingSphere = false;
        this.pendingPickForm = null;
        this.pendingPickBone = null;
        this.grabbedForm = null;
    }
}
