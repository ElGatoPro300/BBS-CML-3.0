package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.utils.Axis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Step targets for transformation hotkey cycling.
 */
public enum HotkeyTarget
{
    VIEW("view", null, true),
    SPHERE("sphere", null, true),
    SCREEN("screen", null, true),
    ALL("all", null, false),
    X("x", Axis.X, false),
    Y("y", Axis.Y, false),
    Z("z", Axis.Z, false);

    public final String token;
    public final Axis axis;
    public final boolean needsRay;

    HotkeyTarget(String token, Axis axis, boolean needsRay)
    {
        this.token = token;
        this.axis = axis;
        this.needsRay = needsRay;
    }

    public static HotkeyTarget byToken(String token)
    {
        for (HotkeyTarget target : values())
        {
            if (target.token.equals(token))
            {
                return target;
            }
        }

        return null;
    }

    public static List<HotkeyTarget> steps(TransformOp op, boolean ray)
    {
        List<HotkeyTarget> defaults;

        /* Axes first, special last (G0 hotkey hybrid — was special-first in early 3.0). */
        if (op == TransformOp.TRANSLATE)
        {
            defaults = Arrays.asList(X, Y, Z, SCREEN);
        }
        else if (op == TransformOp.SCALE)
        {
            defaults = Arrays.asList(X, Y, Z, ALL);
        }
        else
        {
            defaults = Arrays.asList(X, Y, Z, VIEW, SPHERE);
        }

        List<HotkeyTarget> steps = new ArrayList<>();

        for (HotkeyTarget target : defaults)
        {
            if (target.needsRay && !ray)
            {
                continue;
            }

            steps.add(target);
        }

        return steps;
    }

    public static HotkeyTarget next(TransformOp op, boolean ray, HotkeyTarget current)
    {
        List<HotkeyTarget> steps = steps(op, ray);

        if (steps.isEmpty())
        {
            return X;
        }

        return steps.get((steps.indexOf(current) + 1) % steps.size());
    }
}
