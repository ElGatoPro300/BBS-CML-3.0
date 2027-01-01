package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.UIContext;

import org.joml.Matrix4f;

/**
 * A viewport that hosts the gizmo.
 */
public interface GizmoViewport
{
    /** What a bone under the cursor is to the gizmo. */
    enum Grip
    {
        /** The gizmo is not on a bone, or this viewport has none. */
        NONE,
        /** The gizmo is on it. */
        CURRENT,
        /** The gizmo is on another bone. */
        OTHER
    }

    default Grip getGrip(Form form, String bone)
    {
        return Grip.NONE;
    }

    StencilFormFramebuffer getGizmoStencil();

    /**
     * Projection paired with the matrix captured in Gizmo render, in the engine's
     * depth convention (see {@link mchorse.bbs_mod.graphics.DepthConvention}).
     */
    Matrix4f getGizmoProjection();

    Area getGizmoArea();

    /** The part of the view that nothing covers, where the message of what is being moved goes. */
    default Area getFreeArea()
    {
        return this.getGizmoArea();
    }

    /**
     * Build the editable transform + drag and start Gizmo on the given stencil index.
     */
    boolean startGizmo(UIContext context, int stencilIndex);

    /**
     * Resolve a deferred sphere-disc click as a plain bone selection.
     */
    void pickGizmoForm(UIContext context, Form form, String bone);
}
