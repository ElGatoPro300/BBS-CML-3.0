package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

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
