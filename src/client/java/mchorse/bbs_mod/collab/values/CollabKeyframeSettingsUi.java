package mchorse.bbs_mod.collab.values;

import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.ui.UIValueMap;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIInterpolationDropdown;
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
            UIInterpolationDropdown dropdown = new UIInterpolationDropdown(interpolations, null);

            dropdown.callback = (b) -> value.set(b.getValue());
            dropdown.setValue(value.get());
            dropdown.w(CONTROL_WIDTH);

            return Arrays.asList(UIValueFactory.column(dropdown, value));
        });
    }

    private CollabKeyframeSettingsUi()
    {}
}
