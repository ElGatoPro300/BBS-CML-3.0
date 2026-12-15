package mchorse.bbs_mod.ui.film.toolbar;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Bar of section buttons docked to an edge of a timeline. Horizontal bars show the labels that fit; a bar too small for
 * its buttons scrolls. While a menu is open, hovering another section switches to it.
 */
public class UITimelineToolbar extends UIElement
{
    private final List<ToolbarSection> sections = new ArrayList<>();
    private final List<Area> sectionAreas = new ArrayList<>();
    private final Area viewport = new Area();
    private final TimelineToolbarDockDrag drag = new TimelineToolbarDockDrag(this);
    private final Scroll scroll = new Scroll(this.viewport, 0, ScrollDirection.HORIZONTAL).noScrollbar();
    private boolean[] labelled = new boolean[0];
    private TimelineToolbarDock dock = TimelineToolbarDock.BOTTOM;
    private UIToolbarMenu menu;
    private int openIndex = -1;

    /* A press on a bar that scrolls is a click only if it is released without having moved */
    private boolean pressed;
    private boolean dragged;
    private int pressedIndex = -1;
    private int pressedPosition;
    private double pressedScroll;

    public UITimelineToolbar()
    {
        super();

        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
        this.tooltip(new SectionTooltip());
    }

    public void setSections(List<ToolbarSection> sections)
    {
        this.closeMenu();
        this.sections.clear();
        this.sections.addAll(sections);
        this.sectionAreas.clear();

        for (int i = 0; i < sections.size(); i++)
        {
            this.sectionAreas.add(new Area());
        }

        this.labelled = new boolean[sections.size()];
        this.scroll.setScroll(0D);
        this.pressed = false;
    }

    /** What to do when the bar is dragged to another edge. */
    public void setDockListener(Consumer<TimelineToolbarDock> listener)
    {
        this.drag.setListener(listener);
    }

    public void setDock(TimelineToolbarDock dock)
    {
        if (this.dock != dock)
        {
            this.closeMenu();
            this.scroll.setScroll(0D);
            this.pressed = false;
            this.drag.cancel();
            this.dock = dock;
        }
    }

    public boolean isMenuAt(int x, int y)
    {
        return this.menu != null && this.menu.containsPoint(x, y);
    }

    public void closeMenu()
    {
        if (this.menu == null)
        {
            return;
        }

        UIToolbarMenu closed = this.menu;
        UIContext context = closed.getContext();

        this.menu = null;
        this.openIndex = -1;

        /* Removing it now could happen while the overlay is walking its children */
        closed.setVisible(false);

        if (context != null)
        {
            context.defer(closed::removeFromParent);
        }
    }

    int getSectionIndex(int x, int y)
    {
        if (!this.viewport.isInside(x, y))
        {
            return -1;
        }

        for (int i = 0; i < this.sectionAreas.size(); i++)
        {
            if (this.sectionAreas.get(i).isInside(x, y))
            {
                return i;
            }
        }

        return -1;
    }

    private void toggleSection(UIContext context, int index)
    {
        if (this.menu != null && this.openIndex == index)
        {
            this.closeMenu();
        }
        else
        {
            this.openSection(context, index);
        }
    }

    private void openSection(UIContext context, int index)
    {
        this.closeMenu();
        context.closeContextMenu();

        ToolbarSection section = this.sections.get(index);

        if (section.items.isEmpty())
        {
            return;
        }

        Area area = this.sectionAreas.get(index);
        TimelineToolbarLayout.Rect anchor = new TimelineToolbarLayout.Rect(context.globalX(area.x), context.globalY(area.y), area.w, area.h);

        this.menu = new UIToolbarMenu(this, null, section.items);
        this.openIndex = index;
        context.menu.overlay.add(this.menu);
        this.menu.open(context, anchor, this.dock);
    }

    /* Layout */

    private void layoutSections(FontRenderer font)
    {
        boolean horizontal = this.dock.isHorizontal();
        int padding = TimelineToolbarStyle.BAR_PADDING;
        int size = TimelineToolbarStyle.SECTION_SIZE;

        if (horizontal)
        {
            this.viewport.set(this.area.x + padding, this.area.y, Math.max(0, this.area.w - padding * 2 - TimelineToolbarDockDrag.RESERVED), this.area.h);
        }
        else
        {
            this.viewport.set(this.area.x + (this.area.w - size) / 2, this.area.y + padding, size, Math.max(0, this.area.h - padding * 2 - TimelineToolbarDockDrag.RESERVED));
        }

        int total = 0;

        for (int i = 0; i < this.sections.size(); i++)
        {
            this.labelled[i] = horizontal;
            total += horizontal ? this.getSectionWidth(font, i) : size;
        }

        /* Labels give way from the last section on until the bar fits */
        for (int i = this.sections.size() - 1; horizontal && i >= 0 && total > this.viewport.w; i--)
        {
            total -= this.getSectionWidth(font, i) - size;
            this.labelled[i] = false;
        }

        this.scroll.direction = horizontal ? ScrollDirection.HORIZONTAL : ScrollDirection.VERTICAL;
        this.scroll.scrollSize = total;
        this.scroll.clamp();

        int offset = (int) Math.round(this.scroll.getScroll());
        int x = this.viewport.x - (horizontal ? offset : 0);
        int y = this.viewport.y - (horizontal ? 0 : offset);

        for (int i = 0; i < this.sections.size(); i++)
        {
            int w = this.labelled[i] ? this.getSectionWidth(font, i) : size;
            int h = horizontal ? this.viewport.h : size;

            this.sectionAreas.get(i).set(x, y, w, h);

            if (horizontal)
            {
                x += w;
            }
            else
            {
                y += h;
            }
        }
    }

    private int getSectionWidth(FontRenderer font, int index)
    {
        int text = font.getWidth(this.sections.get(index).label.get());

        return TimelineToolbarStyle.SECTION_SIZE + TimelineToolbarStyle.LABEL_PADDING * 2 + text;
    }

    private boolean canScroll()
    {
        return this.scroll.scrollSize > (this.dock.isHorizontal() ? this.viewport.w : this.viewport.h);
    }

    /* Input */

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context) || context.mouseButton != 0)
        {
            return false;
        }

        this.layoutSections(context.batcher.getFont());
        this.drag.layout(this.dock);

        if (this.drag.isOnHandle(context.mouseX, context.mouseY))
        {
            this.closeMenu();
            this.drag.start();

            return true;
        }

        int index = this.getSectionIndex(context.mouseX, context.mouseY);

        if (this.canScroll() && this.viewport.isInside(context))
        {
            this.pressed = true;
            this.dragged = false;
            this.pressedIndex = index;
            this.pressedPosition = this.dock.isHorizontal() ? context.mouseX : context.mouseY;
            this.pressedScroll = this.scroll.getScroll();
        }
        else if (index >= 0)
        {
            this.toggleSection(context, index);
        }

        return true;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.pressed && context.mouseButton == 0)
        {
            this.release(context);

            return true;
        }

        return false;
    }

    /* A release over the bar must reach the timeline behind it, or a drag that began there (the playhead) never ends */
    @Override
    protected boolean blocksMouseRelease(UIContext context)
    {
        return false;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.drag.isDragging() && context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.drag.cancel();

            return true;
        }

        return false;
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        return this.area.isInside(context) && this.scroll.mouseScroll(context);
    }

    private void release(UIContext context)
    {
        this.pressed = false;

        if (!this.dragged && this.pressedIndex >= 0)
        {
            this.toggleSection(context, this.pressedIndex);
        }
    }

    private void updateDragScroll(UIContext context)
    {
        if (!this.pressed)
        {
            return;
        }

        /* The release may land outside of the bar */
        if (!Window.isMouseButtonPressed(InputCodes.MOUSE_BUTTON_LEFT))
        {
            this.release(context);

            return;
        }

        int delta = (this.dock.isHorizontal() ? context.mouseX : context.mouseY) - this.pressedPosition;

        this.dragged |= Math.abs(delta) > TimelineToolbarStyle.SCROLL_DRAG_THRESHOLD;

        if (this.dragged)
        {
            this.scroll.setScroll(this.pressedScroll - delta);
            context.requestCursor(InputCodes.HAND_CURSOR);
        }
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        if (this.menu != null && !this.menu.hasParent())
        {
            this.menu = null;
            this.openIndex = -1;
        }

        this.updateDragScroll(context);
        this.scroll.drag(context);
        this.layoutSections(context.batcher.getFont());
        this.renderBar(context);

        int hovered = this.isMenuAt(context.mouseX, context.mouseY) ? -1 : this.getSectionIndex(context.mouseX, context.mouseY);

        context.batcher.clip(this.viewport, context);

        for (int i = 0; i < this.sections.size(); i++)
        {
            this.renderSection(context, i, i == hovered);
        }

        context.batcher.unclip(context);

        this.drag.layout(this.dock);
        this.drag.renderHandle(context, this.dock);
        this.drag.update(context, this.dock);

        if (this.menu != null && !this.pressed && hovered >= 0 && hovered != this.openIndex)
        {
            this.openSection(context, hovered);
        }

        super.render(context);
    }

    private void renderBar(UIContext context)
    {
        Area a = this.area;
        int border = BBSSettings.surfaceOutline();

        a.render(context.batcher, BBSSettings.surfaceDark());

        switch (this.dock)
        {
            case TOP -> context.batcher.box(a.x, a.ey() - 1, a.ex(), a.ey(), border);
            case BOTTOM -> context.batcher.box(a.x, a.y, a.ex(), a.y + 1, border);
            case LEFT -> context.batcher.box(a.ex() - 1, a.y, a.ex(), a.ey(), border);
            case RIGHT -> context.batcher.box(a.x, a.y, a.x + 1, a.ey(), border);
        }
    }

    private void renderSection(UIContext context, int index, boolean hovered)
    {
        ToolbarSection section = this.sections.get(index);
        Area a = this.sectionAreas.get(index);
        FontRenderer font = context.batcher.getFont();
        boolean label = this.labelled[index];

        if (index == this.openIndex)
        {
            a.render(context.batcher, BBSSettings.primaryColor(Colors.A75));
        }
        else if (hovered)
        {
            a.render(context.batcher, BBSSettings.primaryColor(Colors.A50));
        }

        context.batcher.icon(section.icon, Colors.WHITE, label ? a.x + TimelineToolbarStyle.SECTION_SIZE / 2 : a.mx(), a.my(), 0.5F, 0.5F);

        if (label)
        {
            int x = a.x + TimelineToolbarStyle.SECTION_SIZE + TimelineToolbarStyle.LABEL_PADDING;

            context.batcher.text(section.label.get(), x, a.y + (a.h - font.getHeight()) / 2 + 1, Colors.WHITE, false);
        }
    }

    /** Names the section under the pointer when its label is collapsed. */
    private class SectionTooltip implements ITooltip
    {
        @Override
        public IKey getLabel()
        {
            return IKey.EMPTY;
        }

        @Override
        public void renderTooltip(UIContext context)
        {
            UITimelineToolbar bar = UITimelineToolbar.this;
            int index = bar.getSectionIndex(context.mouseX, context.mouseY);

            boolean handle = bar.drag.isOnHandle(context.mouseX, context.mouseY) && !bar.drag.isDragging();

            if (!handle && (index < 0 || bar.labelled[index] || bar.menu != null))
            {
                return;
            }

            Direction direction = switch (bar.dock)
            {
                case TOP -> Direction.BOTTOM;
                case BOTTOM -> Direction.TOP;
                case LEFT -> Direction.RIGHT;
                case RIGHT -> Direction.LEFT;
            };

            IKey label;

            if (handle)
            {
                label = bar.drag.isLocked() ? UIKeys.TIMELINE_TOOLBAR_DRAG_LOCKED : UIKeys.TIMELINE_TOOLBAR_DRAG;
                context.tooltip.area.set(context.mouseX, context.mouseY, 1, 1);
            }
            else
            {
                label = bar.sections.get(index).label;
                context.tooltip.area.copy(bar.sectionAreas.get(index));
            }

            new LabelTooltip(label, direction).renderTooltip(context);
        }
    }
}
