package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The two tabs that hang from the lower edge of a window that starts a take, at the right: the capture of entities, marked while it is on
 * and faint while it is off, and the capture of the player. The window has to leave {@link #SIZE} free below it.
 */
public final class UICaptureTabs extends UIElement
{
    public static final int SIZE = 24;

    private static final int GAP = 2;
    private static final int RIGHT = 8;

    private final UIIcon entities;
    private final UIIcon player;

    /**
     * @param capturing whether the capture of entities is on
     * @param pick      gets the page of the tab that is clicked
     */
    public UICaptureTabs(UIOverlayPanel panel, BooleanSupplier capturing, Consumer<Page> pick)
    {
        this.entities = this.tab(Icons.MORPH, UIKeys.FILM_MOB_CAPTURE_SECTION_ENTITY_CAPTURE, () -> pick.accept(Page.ENTITIES));
        this.player = this.tab(Icons.PLAYER, UIKeys.FILM_MOB_CAPTURE_SECTION_PLAYER, () -> pick.accept(Page.PLAYER));

        this.entities.highlight(capturing, Direction.BOTTOM).faint(() -> !capturing.getAsBoolean());
        this.entities.relative(this).x(0).y(0);
        this.player.relative(this).x(SIZE + GAP).y(0);

        this.relative(panel).x(1F, -RIGHT).y(1F).w(SIZE * 2 + GAP).h(SIZE).anchor(1F, 0F);
        /* A click in the gap between them must not close the window */
        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
        this.add(this.entities, this.player);
    }

    private UIIcon tab(Icon icon, IKey label, Runnable callback)
    {
        UIIcon tab = new UIIcon(icon, (b) -> callback.run());

        tab.activePrimary().tooltip(label, Direction.LEFT);
        tab.wh(SIZE, SIZE);

        return tab;
    }

    /** @param page the page that is open, or {@code null} for none */
    public void select(Page page)
    {
        this.entities.active(page == Page.ENTITIES);
        this.player.active(page == Page.PLAYER);
    }

    @Override
    public void render(UIContext context)
    {
        this.entities.area.render(context.batcher, BBSSettings.surfaceDark());
        this.player.area.render(context.batcher, BBSSettings.surfaceDark());

        super.render(context);
    }

    public enum Page
    {
        ENTITIES, PLAYER
    }
}
