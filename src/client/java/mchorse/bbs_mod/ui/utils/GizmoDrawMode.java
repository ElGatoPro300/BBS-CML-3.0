package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;

/**
 * Which gizmo handle families are drawn (2.2 {@code Gizmo.Mode} adapted for the FS core).
 * Orthogonal to modal {@link TransformOp} gestures.
 */
public enum GizmoDrawMode
{
    TRANSLATE,
    SCALE,
    ROTATE,
    COMBINED,
    TOP;

    public static GizmoDrawMode fromOrdinal(int ordinal)
    {
        GizmoDrawMode[] modes = values();

        if (ordinal < 0 || ordinal >= modes.length)
        {
            return COMBINED;
        }

        return modes[ordinal];
    }

    /** Draw mode switched by G / R / S hotkeys (not Combined / Top). */
    public static GizmoDrawMode fromTransformOp(TransformOp op)
    {
        if (op == TransformOp.SCALE)
        {
            return SCALE;
        }

        if (op == TransformOp.ROTATE)
        {
            return ROTATE;
        }

        return TRANSLATE;
    }

    /**
     * Whether this draw mode may show the given element family.
     * Still gated by each element's {@code gizmoShow*} setting via {@link Gizmo.Element#isVisible()}.
     */
    public boolean allows(Gizmo.Element element)
    {
        if (element == null)
        {
            return false;
        }

        switch (this)
        {
            case TRANSLATE:
                return element == Gizmo.Element.TRANSLATE;

            case SCALE:
                return element == Gizmo.Element.SCALE;

            case ROTATE:
                return element == Gizmo.Element.ROTATE
                    || element == Gizmo.Element.VIEW_ROTATE
                    || element == Gizmo.Element.SPHERE;

            case TOP:
                return element == Gizmo.Element.SPHERE;

            case COMBINED:
            default:
                return true;
        }
    }
}
