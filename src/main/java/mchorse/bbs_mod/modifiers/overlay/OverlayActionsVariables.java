package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The variables an Action Overlay exposes. For now only the switch of the whole modifier; the per-slot, per-field family a rule
 * writes ({@code action.<slot>.<field>}) comes with the Variables phase. Localization keys live under
 * {@code bbs.ui.forms.editors.modifiers.var.overlay_actions.*}.
 */
public final class OverlayActionsVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.overlay_actions.";

    /** The description of the switch. */
    public static final String DESCRIPTION = PREFIX + "param.description";

    public static final ExposedVariable ENABLED = ExposedVariable.instance(
        "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", DESCRIPTION
    );

    public static final List<ExposedVariable> ALL = List.of(ENABLED);

    private OverlayActionsVariables()
    {
    }
}
