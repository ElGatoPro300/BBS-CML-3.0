package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.UIContext;

import org.joml.Matrix4f;

/**
 * A viewport that hosts the gizmo.
 */
public interface GizmoViewport
{
    StencilFormFramebuffer getGizmoStencil();

    /**
     * Projection paired with the matrix captured in Gizmo render, in the engine's
     * depth convention (see {@link mchorse.bbs_mod.graphics.DepthConvention}).
     */
    Matrix4f getGizmoProjection();

    Area getGizmoArea();

    /**
     * Build the editable transform + drag and start Gizmo on the given stencil index.
     */
    boolean startGizmo(UIContext context, int stencilIndex);

    /**
     * Resolve a deferred sphere-disc click as a plain bone selection.
     */
    void pickGizmoForm(UIContext context, Form form, String bone);
}
