package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The variables a Texture Overlay exposes: the intensity (the opacity of its images), whether it uses what is below and the
 * switch. The images are keys, which no rule can write.
 */
public final class OverlayTextureVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.overlay_texture.";

    /** The one description the intensity and the switch share. */
    public static final String DESCRIPTION = PREFIX + "param.description";

    public static final ExposedVariable ENVELOPE = ExposedVariable.instance(
        "envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", DESCRIPTION
    );
    public static final ExposedVariable ENABLED = ExposedVariable.instance(
        "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", DESCRIPTION
    );

    public static final ExposedVariable HIDE_BELOW = ExposedVariable.instance(
        "hide_below", ValueType.BOOL, 0D, "bbs.ui.forms.editors.modifiers.hide_below", PREFIX + "hide_below.description"
    );

    public static final List<ExposedVariable> ALL = List.of(ENVELOPE, HIDE_BELOW, ENABLED);

    private OverlayTextureVariables()
    {
    }
}
