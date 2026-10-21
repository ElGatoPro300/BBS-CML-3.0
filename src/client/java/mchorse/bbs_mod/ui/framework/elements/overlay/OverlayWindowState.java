package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.ui.ValueOverlayLayouts;
import mchorse.bbs_mod.ui.utils.resizers.Flex;

/** Adapts saved geometry to each overlay's existing anchors and layout. */
public final class OverlayWindowState
{
    public static void restore(UIOverlayPanel panel)
    {
        if (BBSSettings.overlayLayouts == null)
        {
            return;
        }

        ValueOverlayLayouts.Entry entry = BBSSettings.overlayLayouts.find(panel.getLayoutId());

        if (entry == null)
        {
            return;
        }

        Flex flex = panel.getFlex();

        if (panel.isResizable() && entry.width.get() > 0 && entry.height.get() > 0)
        {
            panel.wh(entry.width.get(), entry.height.get());
        }

        flex.x.offset = entry.x.get();
        flex.y.offset = entry.y.get();
    }

    public static void remember(UIOverlayPanel panel)
    {
        if (BBSSettings.overlayLayouts == null || !panel.hasParent())
        {
            return;
        }

        Flex flex = panel.getFlex();

        if (panel.isResizable())
        {
            panel.wh(panel.area.w, panel.area.h);
        }

        int x = flex.x.offset + panel.area.x - flex.getX();
        int y = flex.y.offset + panel.area.y - flex.getY();

        flex.x.offset = x;
        flex.y.offset = y;

        BBSSettings.overlayLayouts.remember(panel.getLayoutId(), x, y,
            panel.isResizable() ? panel.area.w : 0, panel.isResizable() ? panel.area.h : 0);
    }

    private OverlayWindowState()
    {}
}
