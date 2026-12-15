package mchorse.bbs_mod.utils.interps;

import java.util.List;

/**
 * Pure domain metadata describing which {@code EasingArgs} slots ({@code v1..v4})
 * each {@link IInterp} actually consumes, so UI menus show only meaningful parameters.
 */
public final class InterpolationParameters
{
    public record Param(int slot, String key)
    {}

    private static final List<Param> STEP_PARAMS = List.of(
        new Param(1, "steps"),
        new Param(2, "step_easing"),
        new Param(3, "step_mode")
    );

    private static final List<Param> BACK_PARAMS = List.of(
        new Param(1, "overshoot")
    );

    private static final List<Param> ELASTIC_PARAMS = List.of(
        new Param(1, "elasticity")
    );

    private static final List<Param> BOUNCE_PARAMS = List.of(
        new Param(1, "bounces"),
        new Param(2, "decay")
    );

    private static final List<Param> CUBIC_PARAMS = List.of(
        new Param(1, "pre_tangent"),
        new Param(2, "post_tangent")
    );

    private static final List<Param> TCB_PARAMS = List.of(
        new Param(1, "tension"),
        new Param(2, "continuity"),
        new Param(3, "bias")
    );

    private static final List<Param> NURBS_PARAMS = List.of(
        new Param(1, "current_weight"),
        new Param(2, "next_weight"),
        new Param(3, "previous_weight"),
        new Param(4, "following_weight")
    );

    private InterpolationParameters()
    {}

    public static List<Param> of(IInterp interp)
    {
        if (interp == null)
        {
            return List.of();
        }

        if (interp.has(Interpolations.STEP))
        {
            return STEP_PARAMS;
        }

        if (interp.has(Interpolations.BACK_IN) || interp.has(Interpolations.BACK_OUT) || interp.has(Interpolations.BACK_INOUT))
        {
            return BACK_PARAMS;
        }

        if (interp.has(Interpolations.ELASTIC_IN) || interp.has(Interpolations.ELASTIC_OUT) || interp.has(Interpolations.ELASTIC_INOUT))
        {
            return ELASTIC_PARAMS;
        }

        if (interp.has(Interpolations.BOUNCE_IN) || interp.has(Interpolations.BOUNCE_OUT) || interp.has(Interpolations.BOUNCE_INOUT))
        {
            return BOUNCE_PARAMS;
        }

        if (interp.has(Interpolations.CUBIC))
        {
            return CUBIC_PARAMS;
        }

        if (interp.has(Interpolations.TCB))
        {
            return TCB_PARAMS;
        }

        if (interp.has(Interpolations.NURBS))
        {
            return NURBS_PARAMS;
        }

        return List.of();
    }

    public static double get(Interpolation interpolation, int slot)
    {
        return switch (slot)
        {
            case 1 -> interpolation.getV1();
            case 2 -> interpolation.getV2();
            case 3 -> interpolation.getV3();
            case 4 -> interpolation.getV4();
            default -> 0D;
        };
    }

    public static void set(Interpolation interpolation, int slot, double value)
    {
        switch (slot)
        {
            case 1 -> interpolation.setV1(value);
            case 2 -> interpolation.setV2(value);
            case 3 -> interpolation.setV3(value);
            case 4 -> interpolation.setV4(value);
            default -> {}
        }
    }

    public static boolean hasNonZeroArgs(Interpolation interpolation)
    {
        return interpolation != null
            && (interpolation.getV1() != 0D || interpolation.getV2() != 0D || interpolation.getV3() != 0D || interpolation.getV4() != 0D);
    }

    public static void resetArgs(Interpolation interpolation)
    {
        if (interpolation == null)
        {
            return;
        }

        interpolation.setV1(0D);
        interpolation.setV2(0D);
        interpolation.setV3(0D);
        interpolation.setV4(0D);
    }
}
