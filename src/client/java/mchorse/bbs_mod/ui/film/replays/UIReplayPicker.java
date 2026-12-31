package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmPickingController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Chooses one replay of the film, like the object picker of Blender: a row with the preview of its form and its name,
 * an eyedropper that arms the 3D view so a click on a replay chooses it, and a list of the replays of the film that
 * opens right under the row when it is clicked (it scrolls when it is long). A replay is referred to by its uid
 * (see {@link Replay#ensureUid()}). The widget changes its own height when the list opens; the owner is told so it can
 * lay out again.
 */
public class UIReplayPicker extends UIElement
{
    private static final int ROW = 14;
    private static final int VISIBLE_ROWS = 6;
    private static final int THUMBNAIL = ROW + 2;
    private static final int PADDING = 3;
    private static final int ICON = ROW;
    /** Space between the body of the widget and the clear icon that sits outside it, to its right. */
    private static final int GAP = 4;

    private final Consumer<String> chosen;
    private final Runnable resized;
    private final UIIcon pick;
    private final UIIcon clear;
    private final Area listArea = new Area();
    private final Scroll scroll;

    private Film film;
    private Replay excluded;
    private Predicate<Replay> filter = (replay) -> true;
    private String uid = "";
    private boolean open;

    /**
     * @param chosen called with the uid of the replay chosen, or an empty string when the choice is cleared
     * @param resized called when the height of the widget changed, so its owner lays out again
     */
    public UIReplayPicker(Consumer<String> chosen, Runnable resized)
    {
        this.chosen = chosen;
        this.resized = resized;
        this.scroll = new Scroll(this.listArea, ROW);
        this.scroll.cancelScrollEdge = true;

        this.pick = new UIIcon(Icons.DROPPER, (b) -> this.togglePick());
        this.pick.tooltip(UIKeys.FILM_REPLAYS_PICKER_PICK);
        this.pick.relative(this).x(1F, -(ICON + GAP) - ICON).y(0).wh(ICON, ICON);

        this.clear = new UIIcon(Icons.CLOSE, (b) -> this.choose(""));
        this.clear.tooltip(UIKeys.GENERAL_REMOVE);
        this.clear.relative(this).x(1F, -ICON).y(0).wh(ICON, ICON);

        this.add(this.pick, this.clear);
        this.h(ROW);
    }

    /** Only the replays that pass can be chosen, in the list and in the view. */
    public UIReplayPicker filter(Predicate<Replay> filter)
    {
        this.filter = filter;

        return this;
    }

    private boolean canChoose(Replay replay)
    {
        return replay != this.excluded && this.filter.test(replay);
    }

    /**
     * Shows the replay with that uid (or none) of this film.
     *
     * @param excluded a replay that cannot be chosen (the one that owns what is being picked for), or {@code null}
     */
    public void set(Film film, String uid, Replay excluded)
    {
        this.film = film;
        this.excluded = excluded;
        this.uid = uid == null ? "" : uid;
        this.clear.setVisible(!this.uid.isEmpty());

        if (film == null)
        {
            this.setOpen(false);
        }
    }

    public boolean isOpen()
    {
        return this.open;
    }

    private void setOpen(boolean open)
    {
        if (this.open == open)
        {
            return;
        }

        this.open = open;
        this.h(ROW + (open ? this.listHeight() : 0));

        if (this.resized != null)
        {
            this.resized.run();
        }
    }

    /** Width of the body of the widget: all of it but the clear icon and the gap before it. */
    private int bodyWidth()
    {
        return this.area.w - ICON - GAP;
    }

    private boolean insideBody(UIContext context)
    {
        return context.mouseX >= this.area.x && context.mouseX < this.area.x + this.bodyWidth();
    }

    /** The replays that can be chosen: all of the film but the excluded one. */
    private List<Replay> choices()
    {
        List<Replay> choices = new ArrayList<>();

        if (this.film != null)
        {
            for (Replay replay : this.film.replays.getList())
            {
                if (this.canChoose(replay))
                {
                    choices.add(replay);
                }
            }
        }

        return choices;
    }

    private int count()
    {
        return this.choices().size();
    }

    private int listHeight()
    {
        return Math.min(Math.max(1, this.count()), VISIBLE_ROWS) * ROW;
    }

    private void choose(String uid)
    {
        this.cancelPick();
        this.setOpen(false);
        this.chosen.accept(uid);
    }

    private FilmPickingController picking(UIContext context)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(context);

        return panel == null ? null : panel.getController().picking;
    }

    /** Arms the 3D view: the next click on a replay chooses it, Escape cancels. */
    private void togglePick()
    {
        FilmPickingController picking = this.picking(this.getContext());

        if (picking == null)
        {
            return;
        }

        if (picking.isPickRequested())
        {
            picking.cancelPick();

            return;
        }

        this.setOpen(false);
        picking.requestPick((replay) ->
        {
            if (this.canChoose(replay))
            {
                this.chosen.accept(replay.ensureUid());
            }
        });
    }

    private void cancelPick()
    {
        FilmPickingController picking = this.picking(this.getContext());

        if (picking != null)
        {
            picking.cancelPick();
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton != 0 || this.film == null)
        {
            return super.subMouseClicked(context);
        }

        if (this.open && this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (this.open && this.listArea.isInside(context))
        {
            int index = (context.mouseY - this.listArea.y + (int) this.scroll.getScroll()) / ROW;
            List<Replay> replays = this.choices();

            if (index >= 0 && index < replays.size())
            {
                this.choose(replays.get(index).ensureUid());
            }

            return true;
        }

        if (context.mouseY >= this.area.y && context.mouseY < this.area.y + ROW && this.area.isInside(context) && this.insideBody(context))
        {
            this.setOpen(!this.open);

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        return this.open && this.listArea.isInside(context) && this.scroll.mouseScroll(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        FilmPickingController picking = this.picking(context);
        boolean picked = picking != null && picking.isPickRequested();
        Replay replay = ReplayChoice.find(this.film, this.uid);

        /* A replay cannot be its own object: one saved that way reads as missing */
        if (replay == this.excluded)
        {
            replay = null;
        }

        int textHeight = context.batcher.getFont().getHeight();
        int bodyEnd = this.area.x + this.bodyWidth();
        boolean rowHover = this.area.isInside(context) && this.insideBody(context) && context.mouseY < this.area.y + ROW;

        context.batcher.box(this.area.x, this.area.y, bodyEnd, this.area.ey(), Colors.A50);
        context.batcher.box(this.area.x, this.area.y, bodyEnd, this.area.y + ROW, rowHover ? Colors.A50 : Colors.A25);

        if (replay != null)
        {
            this.renderThumbnail(context, replay.form.get(), this.area.x, this.area.y);
        }
        else
        {
            /* No replay: the icon of a replay, dimmed, in the place of its preview */
            context.batcher.icon(Icons.PLAYER, this.uid.isEmpty() ? Colors.GRAY : Colors.ORANGE, this.area.x + THUMBNAIL / 2F, this.area.y + ROW / 2F, 0.5F, 0.5F);
        }

        String label = replay != null ? replay.getName() : this.uid.isEmpty() ? UIKeys.FILM_REPLAYS_PICKER_NONE.get() : UIKeys.FILM_REPLAYS_PICKER_MISSING.get();
        int color = replay != null ? Colors.WHITE : this.uid.isEmpty() ? Colors.GRAY : Colors.ORANGE;

        context.batcher.textShadow(label, this.area.x + THUMBNAIL + PADDING, this.area.y + (ROW - textHeight) / 2, color);

        if (picked)
        {
            int c = Colors.A50 | BBSSettings.primaryColor.get();

            context.batcher.box(this.pick.area.x, this.pick.area.y, this.pick.area.ex(), this.pick.area.ey(), c);
        }

        if (this.open)
        {
            this.listArea.set(this.area.x, this.area.y + ROW, this.bodyWidth(), this.listHeight());
            this.renderList(context);
        }

        super.render(context);
    }

    private void renderList(UIContext context)
    {
        List<Replay> replays = this.choices();
        int textHeight = context.batcher.getFont().getHeight();

        this.scroll.setSize(replays.size());
        this.scroll.clamp();
        this.scroll.drag(context);

        context.batcher.clip(this.listArea, context);

        for (int i = 0; i < replays.size(); i++)
        {
            int y = this.listArea.y + i * ROW - (int) this.scroll.getScroll();

            if (y + ROW < this.listArea.y || y > this.listArea.ey())
            {
                continue;
            }

            Replay replay = replays.get(i);
            boolean hover = this.listArea.isInside(context) && context.mouseY >= y && context.mouseY < y + ROW;

            if (replay.uid.get().equals(this.uid) && !this.uid.isEmpty())
            {
                int c1 = Colors.A50 | BBSSettings.primaryColor.get();
                int c2 = Colors.A50 | BBSSettings.secondaryColor.get();

                context.batcher.gradientHBox(this.listArea.x, y, this.listArea.ex(), y + ROW, c1, c2);
            }

            this.renderThumbnail(context, replay.form.get(), this.listArea.x, y);
            context.batcher.textShadow(replay.getName(), this.listArea.x + THUMBNAIL + PADDING, y + (ROW - textHeight) / 2, hover ? Colors.HIGHLIGHT : Colors.WHITE);
        }

        this.scroll.renderScrollbar(context.batcher);
        context.batcher.unclip(context);
    }

    /** The form of a replay in a small square at the left of a row. */
    private void renderThumbnail(UIContext context, Form form, int x, int y)
    {
        if (form == null)
        {
            return;
        }

        context.batcher.clip(x, y, THUMBNAIL, ROW, context);
        FormUtilsClient.renderUIPlain(form, context, x, y, x + THUMBNAIL, y + ROW);
        context.batcher.unclip(context);
    }
}
