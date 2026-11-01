package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/** Dock mounting surface that preserves the content's own layout. */
public final class UIHomePropertiesPanel extends UIElement
{
    public UIHomePropertiesPanel(UIElement content)
    {
        content.full(this);
        this.add(content);
    }

    @Override
    public void render(UIContext context)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }
        super.render(context);
    }
}
