package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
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
    private static final int TAB_MIN_WIDTH = 64;
    private static final int TAB_PADDING = 8;
    private static final int DRAG_HANDLE_INSET = 20;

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
    private int scrollOffset;

    /** Visible span of the hovered tab while its name is cut short; the tip sits under it. */
    private int tipX;
    private int tipWidth;
    private boolean revealActive = true;

    public DockStackTabs(FilmDockLayout dockLayout, BiConsumer<String, String> onActivateTab, Function<String, Icon> iconForPanel, Function<String, IKey> labelForPanel)
    {
        this.dockLayout = dockLayout;
        this.onActivateTab = onActivateTab;
        this.iconForPanel = iconForPanel;
        this.labelForPanel = labelForPanel;
        this.context(menu ->
        {
            UIContext context = this.getContext();
            String id = context == null ? this.activePanelId : this.getPanelIdAt(context.mouseX);
            this.dockLayout.getHost().fillDockPanelMenu(menu, id);
            if (this.dockLayout.getHost().canFloatDockPanel(id))
            {
                menu.action(Icons.EDITOR, UIKeys.DOCK_DETACH, () -> this.dockLayout.getHost().floatDockPanel(id));
            }
            if (this.dockLayout.getHost() instanceof UIFilmPanel && !this.dockLayout.isLayoutLocked())
            {
                menu.action(Icons.EXTERNAL, UIKeys.WINDOWS_DETACH, () -> BBSModClient.getWindows().detach(this.dockLayout, id));
            }
        });
    }

    public String getAnchorPanelId()
    {
        return this.anchorPanelId;
    }

    /** A tab midpoint chooses before/after; empty strip space appends at the end. */
    public TabInsertion getInsertionAt(int mouseX)
    {
        int x = this.area.x - this.scrollOffset;
        int[] widths = this.calculateTabWidths(Batcher2D.getDefaultTextRenderer());
        for (int i = 0; i < widths.length; i++)
        {
            if (mouseX < x + widths[i])
            {
                boolean before = mouseX < x + widths[i] / 2;
                return new TabInsertion(this.panelIds.get(i), before, before ? x : x + widths[i]);
            }
            x += widths[i];
        }
        return new TabInsertion(this.panelIds.get(this.panelIds.size() - 1), false, x);
    }

    public record TabInsertion(String panelId, boolean before, int markerX)
    {}

    public void configure(DockStackInfo info)
    {
        this.anchorPanelId = info.getAnchorPanelId();
        this.panelIds.clear();
        this.panelIds.addAll(info.panelIds);
        this.activePanelId = info.activePanelId;
        this.revealActive = true;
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
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context))
        {
            this.scrollOffset = Math.max(0, this.scrollOffset - (int) (context.mouseWheel * 48));
            this.revealActive = false;
            return true;
        }
        return super.subMouseScrolled(context);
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

        this.updateScroll();
        int hovered = this.area.isInside(context.mouseX, context.mouseY) ? this.getTabIndex(context.mouseX) : -1;
        this.tooltip = null;
        int y = this.area.y;
        int ey = this.area.ey();
        FontRenderer font = context.batcher.getFont();
        int[] widths = this.calculateTabWidths(font);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), this.dockLayout.getHost().getDockTabBackground());
        context.batcher.clip(this.area.x, this.area.y, Math.max(0, this.area.w - DRAG_HANDLE_INSET), this.area.h, context);

        int x = this.area.x - this.scrollOffset;

        for (int i = 0; i < this.panelIds.size(); i++)
        {
            int w = widths[i];

            if (x >= this.area.ex())
            {
                break;
            }

            int ex = Math.min(this.area.ex(), x + w);
            String panelId = this.panelIds.get(i);
            boolean active = panelId.equals(this.activePanelId);
            boolean hover = i == hovered;
            Icon icon = this.iconForPanel.apply(panelId);
            int iconColor = active ? Colors.WHITE : (hover ? Colors.LIGHTEST_GRAY : Colors.mulRGB(Colors.WHITE, 0.75F));

            if (active || hover)
            {
                context.batcher.box(x, y, ex, ey, this.dockLayout.getHost().getDockTabActiveBackground());
            }

            if (active)
            {
                context.batcher.box(x, ey - 2, ex, ey, this.dockLayout.getHost().getDockTabAccent());
            }

            IKey label = this.labelForPanel.apply(panelId);

            context.batcher.box(ex - 1, y + 5, ex, ey - 5, Colors.setA(Colors.WHITE, 0.1F));
            if (ex - x >= 20)
            {
                context.batcher.icon(icon, iconColor, x + 10, (y + ey) / 2, 0.5F, 0.5F);
            }

            boolean shown = label != null && ex - x >= 36;

            if (shown)
            {
                String text = font.limitToWidth(label.get(), ex - x - 26);

                context.batcher.text(text, x + 21, y + (this.area.h - font.getHeight()) / 2, iconColor);
                shown = text.equals(label.get());
            }

            /* The name is only worth repeating when the tab does not already show all of it */
            if (hover && label != null && !shown)
            {
                this.tooltip(label);
                this.tipX = Math.max(x, this.area.x);
                this.tipWidth = Math.max(1, ex - this.tipX);
            }

            x += w;
        }

        if (this.dockLayout.getDragController().getInsertionTabs() == this)
        {
            int markerX = this.getInsertionAt(context.mouseX).markerX();
            markerX = Math.max(this.area.x + 1, Math.min(this.area.ex() - DRAG_HANDLE_INSET - 1, markerX));
            context.batcher.box(markerX - 1, y, markerX + 1, ey, this.dockLayout.getHost().getDockTabAccent());
        }
        context.batcher.unclip(context);
        super.render(context);

        /* Tooltips anchor to the element; narrow the anchor to the hovered tab so it sits right under it */
        if (this.tooltip != null && context.tooltip.element == this)
        {
            context.tooltip.area.x = context.globalX(this.tipX);
            context.tooltip.area.w = this.tipWidth;
        }
    }

    private void updateScroll()
    {
        int[] widths = this.calculateTabWidths(Batcher2D.getDefaultTextRenderer());
        int available = Math.max(1, this.area.w - DRAG_HANDLE_INSET);
        int total = 0;
        for (int i = 0; i < widths.length; i++)
        {
            if (this.revealActive && this.panelIds.get(i).equals(this.activePanelId))
            {
                this.scrollOffset = Math.max(total + widths[i] - available, Math.min(total, this.scrollOffset));
            }
            total += widths[i];
        }
        this.scrollOffset = Math.max(0, Math.min(this.scrollOffset, total - available));
        this.revealActive = false;
    }

    private int[] calculateTabWidths(FontRenderer font)
    {
        int count = this.panelIds.size();
        int[] widths = new int[count];

        if (count == 0)
        {
            return widths;
        }

        int available = Math.max(1, this.area.w - DRAG_HANDLE_INSET);
        int[] preferred = new int[count];
        int totalPreferred = 0;
        int minTotal = count * TAB_MIN_WIDTH;

        for (int i = 0; i < count; i++)
        {
            String panelId = this.panelIds.get(i);
            IKey label = this.labelForPanel.apply(panelId);
            int textWidth = label != null ? font.getWidth(label.get()) : 0;
            int w = (label != null && textWidth > 0) ? (TAB_MIN_WIDTH + textWidth + TAB_PADDING) : TAB_MIN_WIDTH;

            preferred[i] = w;
            totalPreferred += w;
        }

        if (totalPreferred <= available)
        {
            System.arraycopy(preferred, 0, widths, 0, count);
        }
        else if (available <= minTotal)
        {
            for (int i = 0; i < count; i++)
            {
                widths[i] = TAB_MIN_WIDTH;
            }
        }
        else
        {
            int extraSpace = available - minTotal;
            int totalText = totalPreferred - minTotal;

            for (int i = 0; i < count; i++)
            {
                int textPart = preferred[i] - TAB_MIN_WIDTH;
                widths[i] = TAB_MIN_WIDTH + (int) Math.round((double) textPart * extraSpace / totalText);
            }
        }

        return widths;
    }

    private int getTabIndex(int mouseX)
    {
        if (this.panelIds.isEmpty() || mouseX < this.area.x || mouseX >= this.area.ex() - DRAG_HANDLE_INSET)
        {
            return -1;
        }

        FontRenderer font = Batcher2D.getDefaultTextRenderer();
        int[] widths = this.calculateTabWidths(font);
        int currentX = this.area.x - this.scrollOffset;

        for (int i = 0; i < this.panelIds.size(); i++)
        {
            int w = widths[i];

            if (mouseX >= currentX && mouseX < currentX + w)
            {
                return i;
            }

            currentX += w;
        }

        return -1;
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
            return this.activePanelId != null ? this.activePanelId : this.anchorPanelId;
        }

        return this.panelIds.get(index);
    }
}
