package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.ReadOnlyOverlay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.dashboard.EditorSpectatorHelper;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UIEvent;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class UIDashboardPanels extends UIElement
{
    public static final int TASK_BAR_HEIGHT = 20;

    /* Which edge the bar runs along, in the order the setting offers them */
    public static final int BOTTOM = 0;
    public static final int LEFT = 1;
    public static final int RIGHT = 2;
    public static final int TOP = 3;

    /** Gap between the pinned buttons and the rest of them. */
    private static final int PINNED_GAP = 5;

    public List<UIDashboardPanel> panels = new ArrayList<>();
    /** Task bar button per panel, wherever it was pinned. Hidden panels have none. */
    private final Map<UIDashboardPanel, UIIcon> buttons = new HashMap<>();
    private final Map<UIDashboardPanel, UIIcon> devButtons = new HashMap<>();
    public UIDashboardPanel panel;

    public UIElement taskBar;
    public UIElement pinned;
    public UIScrollView panelButtons;

    /** Edge the bar is currently laid out along, as of the last time it was read. */
    private int position = BOTTOM;
    /**
     * Room kept clear along the top for the menu bar above this.
     *
     * <p>A bar running down one side goes the whole height of the screen, menu bar
     * included, and the menu bar steps aside for it; a bar along the top or the bottom
     * leaves it alone. Either way the panel itself starts under it, so how much room it
     * wants is told to this rather than worked out here.</p>
     */
    private int topInset;
    /** Told the edge the bar moved to, so whatever shares the screen can move with it. */
    public Consumer<Integer> positionCallback;

    public static void renderHighlight(Batcher2D batcher, Area area)
    {
        int c1 = BBSSettings.primaryColor.get();
        int c2 = BBSSettings.secondaryColor.get();

        batcher.gradientHBox(area.x, area.ey() - 2, area.ex(), area.ey(), Colors.A100 | c1, Colors.A100 | c2);
        batcher.gradientVBox(area.x, area.y, area.ex(), area.ey() - 2, c1, Colors.A75 | c1);
    }

    public static void renderHighlightHorizontal(Batcher2D batcher, Area area)
    {
        int c1 = BBSSettings.primaryColor.get();
        int c2 = BBSSettings.secondaryColor.get();

        batcher.gradientVBox(area.ex() - 2, area.y, area.ex(), area.ey(), Colors.A100 | c1, Colors.A100 | c2);
        batcher.gradientHBox(area.x, area.y, area.ex() - 2, area.ey(), c1, Colors.A75 | c1);
    }

    /**
     * The same mark, on whichever edge of the button faces out of the bar.
     *
     * <p>The gradient runs away from that edge, so the mark reads as an underline
     * belonging to the bar rather than as a box sitting on the button, whichever side
     * of the screen the bar has been put on.</p>
     */
    private static void renderHighlight(Batcher2D batcher, Area area, int position)
    {
        int c1 = BBSSettings.primaryColor.get();
        int c2 = BBSSettings.secondaryColor.get();

        if (position == TOP)
        {
            batcher.gradientHBox(area.x, area.y, area.ex(), area.y + 2, Colors.A100 | c1, Colors.A100 | c2);
            batcher.gradientVBox(area.x, area.y + 2, area.ex(), area.ey(), Colors.A75 | c1, c1);
        }
        else if (position == LEFT)
        {
            batcher.gradientVBox(area.x, area.y, area.x + 2, area.ey(), Colors.A100 | c1, Colors.A100 | c2);
            batcher.gradientHBox(area.x + 2, area.y, area.ex(), area.ey(), Colors.A75 | c1, c1);
        }
        else if (position == RIGHT)
        {
            renderHighlightHorizontal(batcher, area);
        }
        else
        {
            renderHighlight(batcher, area);
        }
    }

    public UIDashboardPanels()
    {
        this.taskBar = new UIElement();
        this.pinned = new UIElement();
        this.panelButtons = new UIScrollView(ScrollDirection.HORIZONTAL);
        this.panelButtons.scroll.cancelScrolling().noScrollbar();
        this.panelButtons.scroll.scrollSpeed = 5;
        this.taskBar.add(new UIRenderable(this::renderBackground), this.pinned, this.panelButtons);
        this.add(this.taskBar);

        this.applyPosition(BBSSettings.taskBarPosition.get());
    }

    /** Which edge the bar is on, as the layout below understands it. */
    public int getPosition()
    {
        return this.position;
    }

    private boolean isVertical()
    {
        return this.position == LEFT || this.position == RIGHT;
    }

    /**
     * Lay the bar out along one edge of the dashboard, and give the panel what is left.
     *
     * <p>Both strips of buttons keep the resizer they already had: a column resizer that
     * is not told to run vertically starts a new column whenever it runs out of height,
     * so the same one lays buttons out in a line across a bar that is one button tall,
     * and down a bar that is one button wide. Only which way it is allowed to grow, and
     * which way the strip scrolls, actually change.</p>
     */
    public void setPosition(int position)
    {
        if (position != this.position)
        {
            this.applyPosition(position);
        }
    }

    /** How much room the menu bar above wants. Relaying out, since it moves the panel. */
    public void setTopInset(int inset)
    {
        this.topInset = inset;

        this.applyPosition(this.position);
    }

    private void applyPosition(int position)
    {
        this.position = position;

        boolean vertical = this.isVertical();

        this.taskBar.resetFlex().relative(this);
        this.pinned.resetFlex().relative(this.taskBar);
        this.panelButtons.resetFlex().relative(this.pinned);

        if (vertical)
        {
            /* The whole height of the screen, past the menu bar, which steps aside */
            this.taskBar.x(position == RIGHT ? 1F : 0F, position == RIGHT ? -TASK_BAR_HEIGHT : 0)
                .y(0).w(TASK_BAR_HEIGHT).h(1F);
            this.pinned.w(TASK_BAR_HEIGHT).column(0).vertical();
            this.panelButtons.y(1F, PINNED_GAP).w(TASK_BAR_HEIGHT).hTo(this.taskBar.area, 1F);
            this.panelButtons.column(0).vertical().scroll();
            this.panelButtons.scroll.direction = ScrollDirection.VERTICAL;
        }
        else
        {
            /* Along the top means above the menu bar, which moves down under it */
            this.taskBar.xy(0, 0).w(1F).h(TASK_BAR_HEIGHT);

            if (position == BOTTOM)
            {
                this.taskBar.y(1F, -TASK_BAR_HEIGHT);
            }

            this.pinned.h(TASK_BAR_HEIGHT).row(0).resize();
            this.panelButtons.x(1F, PINNED_GAP).h(TASK_BAR_HEIGHT).wTo(this.taskBar.area, 1F);
            this.panelButtons.column(0).vertical(false).scroll();
            this.panelButtons.scroll.direction = ScrollDirection.HORIZONTAL;
        }

        for (UIIcon button : this.buttons.values())
        {
            this.pointTooltip(button);
        }

        if (this.panel != null)
        {
            this.setPanelPlacement(this.panel);
        }

        if (this.positionCallback != null)
        {
            this.positionCallback.accept(this.position);
        }

        this.resize();
    }

    /** A tooltip belongs on the side of the bar the dashboard is on, not off screen. */
    private void pointTooltip(UIIcon button)
    {
        if (button.tooltip instanceof LabelTooltip label)
        {
            label.direction = this.tooltipDirection();
        }
    }

    private Direction tooltipDirection()
    {
        if (this.position == LEFT) return Direction.RIGHT;
        if (this.position == RIGHT) return Direction.LEFT;

        return this.position == TOP ? Direction.BOTTOM : Direction.TOP;
    }

    public <T> T getPanel(Class<T> clazz)
    {
        for (UIDashboardPanel panel : this.panels)
        {
            if (panel.getClass() == clazz)
            {
                return (T) panel;
            }
        }

        return null;
    }

    /**
     * Button to light up for the panel on screen. Hidden editors have none of their own:
     * they are reached through the workspace, so its button stands in for them.
     */
    private UIIcon getHighlightedButton()
    {
        UIIcon button = this.buttons.get(this.panel);

        if (button != null || this.panel == null)
        {
            return button;
        }

        for (UIDashboardPanel panel : this.panels)
        {
            if (panel instanceof UIDataDashboardPanel<?> data && data.isWorkspace())
            {
                return this.buttons.get(panel);
            }
        }

        return null;
    }

    /** Panels reachable from the task bar. Hidden editors open through the workspace. */
    public List<UIDashboardPanel> getVisiblePanels()
    {
        List<UIDashboardPanel> visible = new ArrayList<>();

        for (UIDashboardPanel panel : this.panels)
        {
            if (this.buttons.containsKey(panel))
            {
                visible.add(panel);
            }
        }

        return visible;
    }

    public boolean isFlightSupported()
    {
        return this.panel instanceof IFlightSupported;
    }

    public void open()
    {
        for (UIDashboardPanel panel : this.panels)
        {
            panel.open();
        }
    }

    public void close()
    {
        for (UIDashboardPanel panel : this.panels)
        {
            panel.close();
        }
    }

    public void setPanel(UIDashboardPanel panel)
    {
        UIDashboardPanel lastPanel = this.panel;

        if (this.panel != null)
        {
            this.panel.disappear();
            this.panel.removeFromParent();
        }

        this.panel = panel;

        this.getEvents().emit(new PanelEvent(this, lastPanel, panel));

        if (this.panel != null)
        {
            this.setPanelPlacement(panel);

            this.prepend(this.panel);
            this.panel.appear();
            this.panel.resize();
        }

        this.syncReadOnlyOverlay();
        EditorSpectatorHelper.syncForPanel(this.panel);
    }

    private void syncReadOnlyOverlay()
    {
        if (this.panel == null)
        {
            return;
        }

        boolean locked = !BbsOpClientState.canEditPanel(this.panel);

        if (this.panel instanceof UIFilmPanel || this.panel instanceof UIModelBlockPanel)
        {
            ReadOnlyOverlay.ensureBadgeAttached(this.panel, locked);
        }
        else
        {
            ReadOnlyOverlay.ensureAttached(this.panel, locked);
        }
    }

    private void setPanelPlacement(UIDashboardPanel panel)
    {
        int top = this.topInset;

        panel.resetFlex().relative(this);

        if (this.isVertical())
        {
            panel.x(this.position == LEFT ? TASK_BAR_HEIGHT : 0).y(top)
                .w(1F, -TASK_BAR_HEIGHT).h(1F, -top);
        }
        else
        {
            /* Both bars are above it when the panel bar is up there too */
            int above = top + (this.position == TOP ? TASK_BAR_HEIGHT : 0);

            panel.x(0).y(above).w(1F).h(1F, -(top + TASK_BAR_HEIGHT));
        }
    }

    /**
     * Register a panel without a task bar button. The panel stays fully functional and
     * reachable through code (the unified home routes to these), it just has no icon.
     * Hidden panels must be registered after all visible ones: the highlight loop pairs
     * the panels list with the button list by index.
     */
    public void registerHiddenPanel(UIDashboardPanel panel)
    {
        this.panels.add(panel);
    }

    /** Register a panel whose button is pinned to the left, beside the settings icon. */
    public UIIcon registerPinnedPanel(UIDashboardPanel panel, IKey tooltip, Icon icon)
    {
        UIIcon button = this.createButton(panel, tooltip, icon);

        this.pinned.add(button);

        return button;
    }

    private UIIcon createButton(UIDashboardPanel panel, IKey tooltip, Icon icon)
    {
        UIIcon button = new UIIcon(icon, (b) -> this.setPanel(panel));

        button.wh(TASK_BAR_HEIGHT, TASK_BAR_HEIGHT);
        button.tooltip(tooltip, this.tooltipDirection());

        this.panels.add(panel);
        this.buttons.put(panel, button);

        return button;
    }

    public UIIcon registerPanel(UIDashboardPanel panel, IKey tooltip, Icon icon)
    {
        UIIcon button = this.createButton(panel, tooltip, icon);

        this.panelButtons.add(button);

        return button;
    }

    public UIIcon registerDevPanel(UIDashboardPanel panel, IKey tooltip, Icon icon)
    {
        UIIcon button = this.createButton(panel, tooltip, icon);

        this.devButtons.put(panel, button);

        if (BBSSettings.devMode != null && BBSSettings.devMode.get())
        {
            this.panelButtons.add(button);
        }

        return button;
    }

    private void updateDevButtons()
    {
        if (this.devButtons.isEmpty() || BBSSettings.devMode == null)
        {
            return;
        }

        boolean dev = BBSSettings.devMode.get();

        for (Map.Entry<UIDashboardPanel, UIIcon> entry : this.devButtons.entrySet())
        {
            UIIcon button = entry.getValue();
            boolean attached = this.panelButtons.getChildren().contains(button);

            if (dev && !attached)
            {
                this.panelButtons.add(button);
                this.resize();
            }
            else if (!dev && attached)
            {
                this.panelButtons.remove(button);

                if (this.panel == entry.getKey())
                {
                    this.setPanel(this.panels.isEmpty() ? null : this.panels.get(0));
                }

                this.resize();
            }
        }
    }

    /** The bar follows the setting, which can be changed while it is on screen. */
    @Override
    public void render(UIContext context)
    {
        this.updateDevButtons();
        this.setPosition(BBSSettings.taskBarPosition.get());
        this.syncReadOnlyOverlay();

        super.render(context);
    }

    protected void renderBackground(UIContext context)
    {
        Area area = this.taskBar.area;
        Area a = this.pinned.area;

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            context.batcher.box(area.x, area.y, area.ex(), area.ey(), BBSSettings.surfaceDark());
        }

        /* The tick between the pinned buttons and the rest of them, across whichever
         * way the bar runs */
        if (this.isVertical())
        {
            context.batcher.box(a.x + 3, a.ey() + 2, a.ex() - 3, a.ey() + 3, 0x44ffffff);
        }
        else
        {
            context.batcher.box(a.ex() + 2, a.y + 3, a.ex() + 3, a.ey() - 3, 0x44ffffff);
        }

        /* Drawn here rather than inside the scrolling button strip, so a pinned panel's
         * highlight is not clipped away by the scroll view */
        UIIcon button = this.getHighlightedButton();

        if (button != null)
        {
            renderHighlight(context.batcher, button.area, this.position);
        }
    }

    public static class PanelEvent extends UIEvent<UIDashboardPanels>
    {
        public final UIDashboardPanel lastPanel;
        public final UIDashboardPanel panel;

        public PanelEvent(UIDashboardPanels element, UIDashboardPanel lastPanel, UIDashboardPanel panel)
        {
            super(element);

            this.lastPanel = lastPanel;
            this.panel = panel;
        }
    }
}
