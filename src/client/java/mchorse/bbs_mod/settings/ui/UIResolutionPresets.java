package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.BiConsumer;

/** Shared resolution choices for export settings and Film properties. */
public final class UIResolutionPresets
{
    private UIResolutionPresets()
    {}

    public static UIIcon button(UIElement owner, BiConsumer<Integer, Integer> select)
    {
        UIIcon button = new UIIcon(Icons.FILM, icon -> owner.getContext().replaceContextMenu(menu ->
        {
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_720p, () -> select.accept(1280, 720));
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_1080P, () -> select.accept(1920, 1080));
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_SHORTS_1080P, () -> select.accept(1080, 1920));
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_1440P, () -> select.accept(2560, 1440));
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_4K, () -> select.accept(3840, 2160));
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_CINEMASCOPE_1080P, () -> select.accept(1920, 804));
            menu.action(Icons.FILM, UIKeys.VIDEO_SETTINGS_PRESETS_CINEMASCOPE_4K, () -> select.accept(3840, 1608));
        }));
        button.tooltip(UIKeys.VIDEO_SETTINGS_RESOLUTION);

        return button;
    }
}
