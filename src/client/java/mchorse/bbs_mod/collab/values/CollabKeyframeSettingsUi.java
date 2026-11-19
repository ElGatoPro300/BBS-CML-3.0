package mchorse.bbs_mod.collab.values;

import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.ui.UIValueMap;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.Arrays;
import java.util.List;

/**
 * Registers the UI control factory for {@link ValueKeyframeInterpolation} in BBS settings.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabKeyframeSettingsUi
{
    private static final int CONTROL_WIDTH = 90;

    public static void register()
    {
        UIValueMap.register(ValueKeyframeInterpolation.class, (value, ui) ->
        {
            List<IInterp> interpolations = ValueKeyframeInterpolation.interpolations();
            UIDropdown dropdown = new UIDropdown(null);

            for (IInterp interp : interpolations)
            {
                dropdown.addLabel(UIKeys.C_INTERPOLATION.get(interp.getKey()));
            }

            dropdown.callback = (b) -> value.set(b.getValue());
            dropdown.setValue(value.get());
            dropdown.w(CONTROL_WIDTH);

            return Arrays.asList(UIValueFactory.column(dropdown, value));
        });
    }

    private CollabKeyframeSettingsUi()
    {}
}
