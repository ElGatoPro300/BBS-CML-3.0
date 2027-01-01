package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;

/** The names and the tips of the constraints. */
final class ConstraintLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.constraints.";

    private ConstraintLabels()
    {}

    /** What all the constraints have. */
    static IKey common(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    /** What is said about the target of a constraint, which is told apart when it has to be a path. */
    static IKey target(ConstraintModifier constraint, String id)
    {
        if (constraint == null || constraint.needsPath())
        {
            return common(switch (id)
            {
                case "no_own" -> "no_own_path";
                case "only_film" -> id;
                default -> "problem." + id;
            });
        }

        return common("target." + id);
    }

    static IKey look(String id)
    {
        return common("look_at." + id);
    }

    static IKey lookTip(String id)
    {
        return look("tip." + id);
    }

    static IKey limit(String id)
    {
        return common("limit_rotation." + id);
    }

    static IKey limitTip(String id)
    {
        return limit("tip." + id);
    }

    static IKey copy(String id)
    {
        return common("copy." + id);
    }

    static IKey copyTip(String id)
    {
        return copy("tip." + id);
    }

    static IKey path(String id)
    {
        return common("follow_path." + id);
    }

    static IKey spline(String id)
    {
        return common("spline_ik." + id);
    }

    static IKey splineTip(String id)
    {
        return spline("tip." + id);
    }

    static IKey pathTip(String id)
    {
        return path("tip." + id);
    }
}
