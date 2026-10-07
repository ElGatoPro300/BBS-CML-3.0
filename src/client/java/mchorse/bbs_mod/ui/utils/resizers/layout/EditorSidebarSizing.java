package mchorse.bbs_mod.ui.utils.resizers.layout;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.resizers.Flex;

/** Keeps the inspector usable while reserving space for the model preview. */
public final class EditorSidebarSizing
{
    private EditorSidebarSizing()
    {}

    public static void apply(UIElement editor, UIElement sidebar, int originalMinimum)
    {
        Flex flex = sidebar.getFlex();
        boolean responsive = BBSSettings.responsiveInterfaceLayout.get();

        flex.w.min = responsive ? Math.max(1, Math.min(260, editor.area.w / 2)) : originalMinimum;
        flex.w.max = responsive ? Math.max(flex.w.min, editor.area.w - 80) : 0;
    }
}
