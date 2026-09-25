package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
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
    private final FilmDockLayout dockLayout;
    private final BiConsumer<String, String> onActivateTab;
    private final Function<String, Icon> iconForPanel;
    private final Function<String, IKey> labelForPanel;
    private String anchorPanelId;
    private final List<String> panelIds = new ArrayList<>();
    private String activePanelId;

    private int pressedIndex = -1;
    private int pressX;
    private int pressY;
    private boolean draggingTab;

    public DockStackTabs(FilmDockLayout dockLayout, BiConsumer<String, String> onActivateTab, Function<String, Icon> iconForPanel, Function<String, IKey> labelForPanel)
    {
        this.dockLayout = dockLayout;
        this.onActivateTab = onActivateTab;
        this.iconForPanel = iconForPanel;
        this.labelForPanel = labelForPanel;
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
        this.setVisible(true);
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
            this.pressedIndex = index;
            this.pressX = context.mouseX;
            this.pressY = context.mouseY;
            this.draggingTab = false;
            this.onActivateTab.accept(this.anchorPanelId, this.panelIds.get(index));

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (context.mouseButton == 0 && this.pressedIndex >= 0)
        {
            if (this.draggingTab && this.dockLayout != null)
            {
                this.dockLayout.endPanelDrag();
            }

            this.pressedIndex = -1;
            this.draggingTab = false;

            return true;
        }

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.isVisible() || this.panelIds.isEmpty())
        {
            return;
        }

        if (this.pressedIndex >= 0 && this.dockLayout != null && !this.dockLayout.isLayoutLocked())
        {
            int dx = context.mouseX - this.pressX;
            int dy = context.mouseY - this.pressY;

            if (!this.draggingTab && (dx * dx + dy * dy >= 16))
            {
                this.draggingTab = true;

                if (this.pressedIndex >= 0 && this.pressedIndex < this.panelIds.size())
                {
                    String panelId = this.panelIds.get(this.pressedIndex);

                    this.dockLayout.startPanelDrag(panelId, context.mouseX, context.mouseY);
                }
            }

            if (this.draggingTab)
            {
                this.dockLayout.updatePanelDrag(context.mouseX, context.mouseY);
            }
        }

        int tabSize = this.getTabSize();
        int hovered = this.area.isInside(context.mouseX, context.mouseY) ? this.getTabIndex(context.mouseX) : -1;
        int y = this.area.y;
        int ey = this.area.ey();

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.surfaceDark());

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

            if (active || hover)
            {
                context.batcher.box(x, y, ex, ey, BBSSettings.surfaceLight());
            }

            if (active && this.panelIds.size() > 1)
            {
                context.batcher.box(x, ey - 2, ex, ey, BBSSettings.primaryColor(Colors.A100));
            }

            IKey label = this.labelForPanel.apply(panelId);
            FontRenderer font = context.batcher.getFont();

            if (ex - x >= 24)
            {
                context.batcher.icon(icon, iconColor, x + 11, (y + ey) / 2, 0.5F, 0.5F);
            }

            if (label != null && ex - x >= 52)
            {
                String text = font.limitToWidth(label.get(), ex - x - 30);
                context.batcher.text(text, x + 23, y + (this.area.h - font.getHeight()) / 2, iconColor);
            }
        }

        super.render(context);
    }

    private int getTabSize()
    {
        return Math.max(1, Math.min(160, (this.area.w - 20) / Math.max(1, this.panelIds.size())));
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
