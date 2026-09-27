package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.utils.Axis;

/**
 * Factory creating drag strategies based on operation, axes, and variant.
 */
public final class DragStrategyFactory
{
    public enum Variant
    {
        AXIS,
        SCREEN,
        UNIFORM_SCALE,
        VIEW,
        TRACKBALL,
        ARCBALL;
    }

    private DragStrategyFactory()
    {}

    public static DragStrategy create(DragContext ctx, TransformOp op, Axis axis, Axis axis2, Variant variant)
    {
        boolean rayAllowed = ctx.drag() != null;

        switch (variant)
        {
            case UNIFORM_SCALE:
                return rayAllowed ? new UniformScaleDrag(ctx) : new AdditiveDrag(ctx, TransformOp.SCALE, axis, axis2, true);

            case SCREEN:
                return rayAllowed ? new ScreenTranslateDrag(ctx) : new AdditiveDrag(ctx, TransformOp.TRANSLATE, axis, axis2, false);

            case VIEW:
                return rayAllowed ? new ViewRotateDrag(ctx) : new AdditiveDrag(ctx, TransformOp.ROTATE, axis, axis2, false);

            case TRACKBALL:
                return rayAllowed ? new TrackballDrag(ctx) : new AdditiveDrag(ctx, TransformOp.ROTATE, axis, axis2, false);

            case ARCBALL:
                return rayAllowed ? new ArcballDrag(ctx) : new AdditiveDrag(ctx, TransformOp.ROTATE, axis, axis2, false);

            default:
                break;
        }

        boolean ray = rayAllowed && (op != TransformOp.ROTATE || axis2 == null);

        if (!ray)
        {
            return new AdditiveDrag(ctx, op, axis, axis2, false);
        }

        switch (op)
        {
            case TRANSLATE:
                return new TranslateDrag(ctx, axis, axis2);
            case SCALE:
                return new ScaleDrag(ctx, axis, axis2);
            default:
                return new RingRotateDrag(ctx, axis);
        }
    }
}
