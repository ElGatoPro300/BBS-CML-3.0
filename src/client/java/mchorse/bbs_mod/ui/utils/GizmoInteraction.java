package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.forms.forms.Form;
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
    /** Drag past this (px) arms trackball; a plain click keeps limb picking. */
    private static final int BONE_VS_SPHERE_DRAG_THRESHOLD_PX = 6;

    private final GizmoViewport viewport;
    private final Vector2f sphereScreenCenter = new Vector2f();

    private boolean sphereHovered;
    private boolean gizmoActive;
    private boolean pendingSphere;
    private int pendingDownX;
    private int pendingDownY;
    private Form pendingPickForm;
    private String pendingPickBone;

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

        if (!this.sphereHovered || !Gizmo.INSTANCE.isSphereInteractive())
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

    public boolean mouseReleased(UIContext context)
    {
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

        int dx = context.mouseX - this.pendingDownX;
        int dy = context.mouseY - this.pendingDownY;

        if (dx * dx + dy * dy > BONE_VS_SPHERE_DRAG_THRESHOLD_PX * BONE_VS_SPHERE_DRAG_THRESHOLD_PX)
        {
            this.clearPending();
            this.startGizmo(context, Gizmo.STENCIL_TRACKBALL);
        }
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
    }
}
