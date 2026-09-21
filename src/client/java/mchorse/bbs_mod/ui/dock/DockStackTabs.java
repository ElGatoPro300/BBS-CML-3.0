package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Tab strip for a stacked dock leaf.
 */
public class DockStackTabs extends UIElement
{
    private final BiConsumer<String, String> onActivateTab;
    private final Function<String, Icon> iconForPanel;
    private String anchorPanelId;
    private final List<String> panelIds = new ArrayList<>();
    private String activePanelId;

    public DockStackTabs(BiConsumer<String, String> onActivateTab, Function<String, Icon> iconForPanel)
    {
        this.onActivateTab = onActivateTab;
        this.iconForPanel = iconForPanel;
    }

    public String getAnchorPanelId()
    {
        return this.anchorPanelId;
    }

    public void configure(DockStackInfo info)
    {
        this.anchorPanelId = info.getAnchorPanelId();
        this.panelIds.clear();
        this.panelIds.addAll(info.panelIds);
        this.activePanelId = info.activePanelId;
        this.setVisible(info.isStacked());
    }

    public boolean matches(DockStackInfo info)
    {
        return this.anchorPanelId.equals(info.getAnchorPanelId()) && this.panelIds.equals(info.panelIds);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (!this.isVisible() || context.mouseButton != 0 || !this.area.isInside(context) || this.panelIds.isEmpty())
        {
            return super.subMouseClicked(context);
        }

        int index = this.getTabIndex(context.mouseX);

        if (index >= 0 && index < this.panelIds.size())
        {
            this.onActivateTab.accept(this.anchorPanelId, this.panelIds.get(index));

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.isVisible() || this.panelIds.isEmpty())
        {
            return;
        }

        int tabSize = this.getTabSize();
        int hovered = this.area.isInside(context.mouseX, context.mouseY) ? this.getTabIndex(context.mouseX) : -1;
        int y = this.area.y;
        int ey = this.area.ey();

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A100);

        for (int i = 0; i < this.panelIds.size(); i++)
        {
            int x = this.area.x + i * tabSize;

            if (x >= this.area.ex())
            {
                break;
            }

            int ex = Math.min(this.area.ex(), x + tabSize);
            String panelId = this.panelIds.get(i);
            boolean active = panelId.equals(this.activePanelId);
            boolean hover = i == hovered;
            Icon icon = this.iconForPanel.apply(panelId);
            int iconColor = active ? Colors.WHITE : (hover ? Colors.LIGHTEST_GRAY : Colors.mulRGB(Colors.WHITE, 0.75F));

            if (active)
            {
                int c1 = BBSSettings.primaryColor.get();
                int c2 = BBSSettings.secondaryColor.get();

                context.batcher.gradientHBox(x, ey - 2, ex, ey, Colors.A100 | c1, Colors.A100 | c2);
                context.batcher.gradientVBox(x, y, ex, ey - 2, c1, Colors.A75 | c1);
            }

            context.batcher.icon(icon, iconColor, (x + ex) / 2, (y + ey) / 2, 0.5F, 0.5F);
        }

        super.render(context);
    }

    private int getTabSize()
    {
        return Math.max(1, this.area.h);
    }

    private int getTabIndex(int mouseX)
    {
        int index = (mouseX - this.area.x) / this.getTabSize();

        if (index < 0 || index >= this.panelIds.size())
        {
            return -1;
        }

        return index;
    }

    public String getPanelIdAt(int mouseX)
    {
        if (this.panelIds.isEmpty())
        {
            return this.anchorPanelId;
        }

        int index = this.getTabIndex(mouseX);

        if (index < 0)
        {
            return null;
        }

        return this.panelIds.get(index);
    }
}
