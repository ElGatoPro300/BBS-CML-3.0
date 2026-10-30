package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables an Overlay Transform exposes: its parameters, which the rules of a Variables modifier may override, with the
 * defaults of a new one. It is not a generator, so it has no context variables. Localization keys live under
 * {@code bbs.ui.forms.editors.modifiers.var.overlay_transform.*}; the name of a channel is the label the panel and the tracks
 * show, and every value shares one description.
 */
public final class OverlayTransformVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.overlay_transform.";

    /** The one description every value of the modifier shares; the editor shows it as the tooltip of each field. */
    public static final String DESCRIPTION = PREFIX + "param.description";

    public static final ExposedVariable ENVELOPE = ExposedVariable.instance(
        "envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", DESCRIPTION
    );
    public static final ExposedVariable ENABLED = ExposedVariable.instance(
        "enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", DESCRIPTION
    );

    public static final List<ExposedVariable> ALL = all();

    private OverlayTransformVariables()
    {
    }

    /** Localization key of the name of a channel; the tracks of the timeline and the editor use it too. */
    public static String channelNameKey(String id)
    {
        return PREFIX + id;
    }

    private static List<ExposedVariable> all()
    {
        List<ExposedVariable> all = new ArrayList<>();

        for (String id : OverlayTransformChannels.ALL)
        {
            all.add(ExposedVariable.instance(id, ValueType.FLOAT, OverlayTransformChannels.defaultOf(id), channelNameKey(id), DESCRIPTION));
        }

        all.add(ENVELOPE);
        all.add(ENABLED);

        return List.copyOf(all);
    }
}
