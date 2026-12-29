package mchorse.bbs_mod.ui.film.markers;

import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.markers.FilmMarker;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.DoubleUnaryOperator;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/**
 * The markers of the film on the ruler of one timeline: draws them and takes the mouse. A click goes to the marker,
 * a second one edits it and a drag moves it, which is written once when the button is released.
 */
public final class FilmMarkerStrip
{
    private static final int DRAG_THRESHOLD = 3;
    private static final int SNAP_DISTANCE = 6;
    private static final long DOUBLE_CLICK = 400L;

    private final Supplier<UIFilmPanel> panel;
    /** Where the ticks are, without the names of the tracks. */
    private final Area area;
    private final IntUnaryOperator toX;
    private final DoubleUnaryOperator toTick;
    private final Area flag = new Area();

    private FilmMarker dragged;
    private boolean moving;
    private int startX;
    private int dragTick;
    private FilmMarker lastClicked;
    private long lastClickTime;

    /**
     * @param toX from a tick of the film to the pixel
     * @param toTick from the pixel to the tick of the film
     */
    public FilmMarkerStrip(Supplier<UIFilmPanel> panel, Area area, IntUnaryOperator toX, DoubleUnaryOperator toTick)
    {
        this.panel = panel;
        this.area = area;
        this.toX = toX;
        this.toTick = toTick;
    }

    public void render(UIContext context)
    {
        Film film = this.getFilm();

        if (film == null || film.markers.getList().isEmpty())
        {
            this.dragged = null;

            return;
        }

        this.updateDrag(context, film);

        FilmMarker hovered = this.dragged != null ? this.dragged : this.find(context, film);

        context.batcher.clip(this.area, context);

        /* From the last one to the first one, so the start of each flag is always seen */
        for (int i = film.markers.getList().size() - 1; i >= 0; i--)
        {
            FilmMarker marker = film.markers.getList().get(i);

            if (marker != hovered && this.fillFlag(context, film, i))
            {
                FilmMarkerRenderer.render(context, marker, this.area, this.flag, false);
            }
        }

        if (hovered != null && this.fillFlag(context, film, film.markers.getList().indexOf(hovered)))
        {
            FilmMarkerRenderer.render(context, hovered, this.area, this.flag, true);
        }

        context.batcher.unclip(context);

        if (hovered != null)
        {
            this.renderCard(context, hovered);
        }
    }

    /** @return whether the click was on a marker */
    public boolean mouseClicked(UIContext context)
    {
        Film film = this.getFilm();
        FilmMarker marker = film == null || Window.isAltPressed() ? null : this.find(context, film);

        if (marker == null)
        {
            return false;
        }

        UIFilmPanel panel = this.panel.get();

        if (context.mouseButton == 1)
        {
            FilmMarkerActions.openMenu(context, panel, marker);

            return true;
        }

        if (context.mouseButton != 0)
        {
            return false;
        }

        long now = System.currentTimeMillis();

        if (marker == this.lastClicked && now - this.lastClickTime < DOUBLE_CLICK)
        {
            this.lastClicked = null;
            FilmMarkerActions.edit(panel, marker);

            return true;
        }

        this.lastClicked = marker;
        this.lastClickTime = now;
        panel.setCursor(marker.tick.get());

        if (FilmMarkerActions.canEdit(panel))
        {
            this.dragged = marker;
            this.moving = false;
            this.startX = context.mouseX;
            this.dragTick = marker.tick.get();
        }

        return true;
    }

    public void mouseReleased()
    {
        FilmMarker marker = this.dragged;
        Film film = this.getFilm();

        this.dragged = null;

        if (marker != null && this.moving && film != null && marker.tick.get() != this.dragTick)
        {
            film.markers.editMarker(marker, (moved) -> moved.tick.setDirect(this.dragTick));
        }
    }

    /** Adds the entry of the markers when the menu was opened on the ruler. */
    public void fillMenu(UIContext context, ContextMenuManager menu)
    {
        UIFilmPanel panel = this.panel.get();

        if (panel != null && this.area.isInside(context) && context.mouseY < this.area.y + TimelineChrome.HEADER_HEIGHT)
        {
            FilmMarkerActions.fillRulerMenu(menu, panel, this.getTick(context));
        }
    }

    private Film getFilm()
    {
        UIFilmPanel panel = this.panel.get();

        return panel == null ? null : panel.getData();
    }

    private int getTick(UIContext context)
    {
        return Math.max(0, (int) Math.round(this.toTick.applyAsDouble(context.mouseX)));
    }

    private void updateDrag(UIContext context, Film film)
    {
        if (this.dragged == null)
        {
            return;
        }

        /* An undo or another author can take it away in the middle of the drag */
        if (!film.markers.getList().contains(this.dragged))
        {
            this.dragged = null;

            return;
        }

        this.moving = this.moving || Math.abs(context.mouseX - this.startX) >= DRAG_THRESHOLD;

        if (this.moving)
        {
            int cursor = this.panel.get().getCursor();

            this.dragTick = this.getTick(context);

            if (!Window.isAltPressed() && Math.abs(this.toX.applyAsInt(cursor) - context.mouseX) <= SNAP_DISTANCE)
            {
                this.dragTick = cursor;
            }
        }
    }

    private int getTick(FilmMarker marker)
    {
        return marker == this.dragged ? this.dragTick : marker.tick.get();
    }

    private FilmMarker find(UIContext context, Film film)
    {
        if (!this.area.isInside(context) || context.mouseY >= this.area.y + TimelineChrome.HEADER_HEIGHT)
        {
            return null;
        }

        List<FilmMarker> markers = film.markers.getList();

        for (int i = 0; i < markers.size(); i++)
        {
            if (this.fillFlag(context, film, i) && this.flag.isInside(context))
            {
                return markers.get(i);
            }
        }

        return null;
    }

    /** @return whether the marker is in view */
    private boolean fillFlag(UIContext context, Film film, int index)
    {
        List<FilmMarker> markers = film.markers.getList();
        FilmMarker marker = markers.get(index);
        FontRenderer font = context.batcher.getFont();
        int x = this.toX.applyAsInt(this.getTick(marker));
        int room = Integer.MAX_VALUE;

        if (marker != this.dragged && index + 1 < markers.size() && markers.get(index + 1) != this.dragged)
        {
            room = this.toX.applyAsInt(markers.get(index + 1).tick.get()) - x;
        }

        FilmMarkerRenderer.fillArea(this.flag, this.area, x, FilmMarkerRenderer.getWidth(font, marker, room));

        return this.flag.ex() >= this.area.x && this.flag.x < this.area.ex();
    }

    /** The whole name and the time, as the flag may be too narrow for them. */
    private void renderCard(UIContext context, FilmMarker marker)
    {
        String name = marker.name.get();
        String time = TimeUtils.formatTime(this.getTick(marker));
        String label = name.isEmpty() ? time : name + " · " + time;
        int width = context.batcher.getFont().getWidth(label);
        int x = Math.max(this.area.x + 4, Math.min(this.toX.applyAsInt(this.getTick(marker)) + 5, this.area.ex() - width - 4));

        context.batcher.textCard(label, x, this.area.y + TimelineChrome.HEADER_HEIGHT + 4, Colors.WHITE, Colors.A75, 2);
    }
}
