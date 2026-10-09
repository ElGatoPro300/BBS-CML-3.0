package mchorse.bbs_mod.ui.utils;

/**
 * Which gizmo handle families are drawn (2.2 {@code Gizmo.Mode} adapted for the FS core).
 * Orthogonal to modal {@link mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp} gestures.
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
