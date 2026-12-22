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
 * The two tabs that stick out of the lower right side of a window that starts a take: the capture of entities, marked while it is on,
 * and the capture of the player. The window has to leave {@link #WIDTH} free at its right.
 */
public final class UICaptureTabs extends UIElement
{
    public static final int WIDTH = 24;

    private static final int GAP = 2;
    private static final int BOTTOM = 8;

    private final UIIcon entities;
    private final UIIcon player;

    /**
     * @param capturing whether the capture of entities is on
     * @param pick      gets the page of the tab that is clicked
     */
    public UICaptureTabs(UIOverlayPanel panel, BooleanSupplier capturing, Consumer<Page> pick)
    {
        this.entities = this.tab(Icons.CHICKEN, UIKeys.FILM_MOB_CAPTURE_SECTION_ENTITY_CAPTURE, () -> pick.accept(Page.ENTITIES));
        this.player = this.tab(Icons.PLAYER, UIKeys.FILM_MOB_CAPTURE_SECTION_PLAYER, () -> pick.accept(Page.PLAYER));

        this.entities.highlight(capturing, Direction.RIGHT);
        this.entities.relative(this).x(0).y(0);
        this.player.relative(this).x(0).y(WIDTH + GAP);

        this.relative(panel).x(1F).y(1F, -BOTTOM).w(WIDTH).h(WIDTH * 2 + GAP).anchor(0F, 1F);
        /* A click in the gap between them must not close the window */
        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
        this.add(this.entities, this.player);
    }

    private UIIcon tab(Icon icon, IKey label, Runnable callback)
    {
        UIIcon tab = new UIIcon(icon, (b) -> callback.run());

        tab.activePrimary().tooltip(label, Direction.RIGHT);
        tab.wh(WIDTH, WIDTH);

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
