package mchorse.bbs_mod.ui.film.toolbar;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.List;

/**
 * Mounts a docked toolbar on a timeline: the owner puts the timeline inside {@link #getContent()}, which takes the room
 * the toolbar leaves. The dock and the setting are read every frame, so changing them needs no notification.
 */
public class TimelineToolbarHost
{
    private final UIElement owner;
    private String panelId;
    private final UIElement content = new UIElement();
    private final UITimelineToolbar toolbar = new UITimelineToolbar();
    private boolean timelineVisible = true;
    private boolean shown;
    private TimelineToolbarDock dock;

    public TimelineToolbarHost(UIElement owner, String panelId, List<ToolbarSection> sections)
    {
        this.owner = owner;
        this.panelId = panelId;
        this.toolbar.setSections(sections);
        /* The next frame lays the owner out again, as with any other change of the saved dock */
        this.toolbar.setDockListener((dock) -> BBSSettings.timelineToolbarDocks.setDock(this.panelId, dock));

        owner.add(this.content, this.toolbar);
        this.layout();
    }

    public UIElement getContent()
    {
        return this.content;
    }

    public void setSections(List<ToolbarSection> sections)
    {
        this.toolbar.setSections(sections);
    }

    /** For a host whose content changes: the sections of what it shows now and the dock they are saved under. */
    public void setPanel(String panelId, List<ToolbarSection> sections)
    {
        this.panelId = panelId;
        this.toolbar.setSections(sections);
        this.update();
    }

    public void setTimelineVisible(boolean visible)
    {
        this.timelineVisible = visible;
        this.update();
    }

    /** Lays the owner out again if the dock or the visibility of the toolbar changed. */
    public void update()
    {
        if (this.shown != this.isShown() || this.dock != BBSSettings.timelineToolbarDocks.getDock(this.panelId))
        {
            this.layout();
            this.owner.resize();
        }
    }

    /** Draws the owner; while the pointer is on a toolbar menu, nothing under it reacts to the pointer. */
    public void render(UIContext context, Runnable render)
    {
        this.update();

        int x = context.mouseX;
        int y = context.mouseY;

        if (this.toolbar.isMenuAt(x, y))
        {
            context.mouseX = Integer.MIN_VALUE / 2;
            context.mouseY = Integer.MIN_VALUE / 2;
        }

        try
        {
            render.run();
        }
        finally
        {
            context.mouseX = x;
            context.mouseY = y;
        }
    }

    private boolean isShown()
    {
        return this.timelineVisible && BBSSettings.editorTimelineToolbar.get();
    }

    private void layout()
    {
        this.shown = this.isShown();
        this.dock = BBSSettings.timelineToolbarDocks.getDock(this.panelId);

        int size = TimelineToolbarLayout.THICKNESS;
        int left = this.shown && this.dock == TimelineToolbarDock.LEFT ? size : 0;
        int right = this.shown && this.dock == TimelineToolbarDock.RIGHT ? size : 0;
        int top = this.shown && this.dock == TimelineToolbarDock.TOP ? size : 0;
        int bottom = this.shown && this.dock == TimelineToolbarDock.BOTTOM ? size : 0;

        this.content.resetFlex().relative(this.owner).x(left).y(top).w(1F, -left - right).h(1F, -top - bottom);

        this.toolbar.setDock(this.dock);
        this.toolbar.setVisible(this.shown);

        if (!this.shown)
        {
            this.toolbar.closeMenu();
        }

        this.toolbar.resetFlex().relative(this.owner);

        switch (this.dock)
        {
            case TOP -> this.toolbar.x(0).y(0).w(1F).h(size);
            case BOTTOM -> this.toolbar.x(0).y(1F, -size).w(1F).h(size);
            case LEFT -> this.toolbar.x(0).y(0).w(size).h(1F);
            case RIGHT -> this.toolbar.x(1F, -size).y(0).w(size).h(1F);
        }
    }
}
