package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.events.UIRemovedEvent;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * A dropdown list. Same options as {@link UICirculate}, but instead of cycling to the
 * next one per click it drops the whole list under the field so the option can be
 * picked directly.
 */
public class UIDropdown extends UICirculate
{
    private static final int CHEVRON_W = 5;
    private static final int CHEVRON_H = 3;
    private static final int PADDING = 5;
    private static final long REOPEN_GRACE_MS = 100L;

    private boolean opened;
    private long closedAt;

    public UIDropdown(Consumer<UICirculate> callback)
    {
        super(callback);
    }

    /* Cycling on right click makes no sense once the list can be opened */
    @Override
    protected boolean isAllowed(int mouseButton)
    {
        return mouseButton == 0;
    }

    @Override
    protected void click(int mouseButton)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        /* An open list removes itself when clicked outside, and this button counts as
         * outside. Without the guard that same click would immediately reopen it. */
        if (System.currentTimeMillis() - this.closedAt > REOPEN_GRACE_MS)
        {
            this.open(context);
        }
    }

    private void open(UIContext context)
    {
        UISimpleContextMenu menu = this.createMenu(context);

        if (menu == null)
        {
            return;
        }

        menu.getEvents().register(UIRemovedEvent.class, (e) ->
        {
            this.opened = false;
            this.closedAt = System.currentTimeMillis();
        });

        this.opened = true;

        context.replaceContextMenu(menu);
    }

    /**
     * Build the context menu displayed when clicking this dropdown.
     * Subclasses may override this to return custom categorized menus.
     */
    protected UISimpleContextMenu createMenu(UIContext context)
    {
        ContextMenuManager manager = new ContextMenuManager().custom(new UIDropdownList(this.area));
        List<IKey> labels = this.getLabels();

        for (int i = 0; i < labels.size(); i++)
        {
            if (this.disabled.contains(i))
            {
                continue;
            }

            int index = i;

            manager.action(new DropdownAction(labels.get(i), () -> this.pick(index), i == this.getValue()));
        }

        return manager.create();
    }

    protected void pick(int index)
    {
        this.setValue(index);

        if (this.callback != null)
        {
            this.callback.accept(this);
        }
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        int color1 = Colors.A100 | (this.custom ? this.customColor : BBSSettings.primaryColor.get());
        int color2 = Colors.A100 | (this.custom ? this.customColor : BBSSettings.secondaryColor.get());

        float hover = this.opened ? 1F : this.getHoverFactor();
        color1 = Colors.mulRGB(color1, 1F - 0.15F * hover);
        color2 = Colors.mulRGB(color2, 1F - 0.15F * hover);

        context.batcher.gradientHBox(this.area.x, this.area.y, this.area.ex(), this.area.ey(), color1, color2);

        FontRenderer font = context.batcher.getFont();
        int textColor = Colors.mulRGB(Colors.WHITE, 1F - 0.1F * this.getHoverFactor());
        int chevronX = this.area.ex() - PADDING - CHEVRON_W;
        String label = font.limitToWidth(this.label.get(), chevronX - this.area.x - PADDING * 2);

        context.batcher.textShadow(label, this.area.x + PADDING, this.area.my(font.getHeight()), textColor);

        /* Draw the chevron pointing at where the list will open */
        int cy = this.area.my() - CHEVRON_H / 2;

        for (int i = 0; i < CHEVRON_H; i++)
        {
            context.batcher.box(chevronX + i, cy + i, chevronX + CHEVRON_W - i, cy + i + 1, textColor);
        }

        this.renderLockedArea(context);
    }

    /**
     * A row in the list. Context menu rows reserve a 22px gutter for an icon, which
     * dropdown options never have, so this one runs the label to the padding instead.
     */
    private static class DropdownAction extends ContextAction
    {
        private final boolean current;

        public DropdownAction(IKey label, Runnable runnable, boolean current)
        {
            super(Icons.NONE, label, runnable);

            this.current = current;
        }

        @Override
        public int getWidth(FontRenderer font)
        {
            return PADDING * 2 + font.getWidth(this.label.get());
        }

        @Override
        public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            this.renderBackground(context, x, y, w, h, hover, selected);

            context.batcher.text(this.label.get(), x + PADDING, y + (h - font.getHeight()) / 2 + 1, Colors.WHITE, false);
        }

        @Override
        protected void renderBackground(UIContext context, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            super.renderBackground(context, x, y, w, h, hover, selected);

            if (this.current)
            {
                int color1 = BBSSettings.primaryColor.get();
                int color2 = BBSSettings.secondaryColor.get();

                context.batcher.box(x, y, x + 2, y + h, Colors.A100 | color1);
                context.batcher.gradientHBox(x + 2, y, x + w, y + h, Colors.A25 | color1, Colors.A12 | color2);
            }
        }
    }

    /**
     * The stock context menu opens at the cursor. A dropdown has to line up with the
     * field it belongs to instead, and be at least as wide as it.
     */
    public static class UIDropdownList extends UISimpleContextMenu
    {
        private static final int SHADOW = 10;

        private final Area anchor;
        private final boolean side;
        /** The one menu hanging off this one, if a row has opened its own. */
        private UIDropdownList submenu;
        /** Least width this list may take, so a set of them can be made to match. */
        private int minWidth;

        public UIDropdownList(Area anchor)
        {
            this(anchor, false);
        }

        /**
         * @param side open beside the anchor rather than under it, which is what a
         *             submenu wants: it hangs off the row that opened it.
         */
        public UIDropdownList(Area anchor, boolean side)
        {
            super();

            this.anchor = anchor;
            this.side = side;
        }

        public UIDropdownList minWidth(int minWidth)
        {
            this.minWidth = minWidth;

            return this;
        }

        /**
         * Open a menu belonging to one of this list's rows, keeping this one up.
         *
         * <p>Deliberately not {@link UIContext#replaceContextMenu}, which takes the
         * current menu down: the point of a cascade is that the parent stays. The
         * context keeps tracking this list, and this list owns the child from here.</p>
         */
        public void openSubmenu(UIContext context, UIDropdownList list)
        {
            this.closeSubmenu();

            this.submenu = list;

            list.setMouse(context);
            list.resize();
            context.menu.overlay.add(list);
        }

        public void closeSubmenu()
        {
            if (this.submenu != null)
            {
                this.submenu.removeFromParent();
                this.submenu = null;
            }
        }

        /** A click anywhere down the chain belongs to this list, so it stays open. */
        private boolean isInsideChain(UIContext context)
        {
            if (this.area.isInside(context))
            {
                return true;
            }

            return this.submenu != null && this.submenu.hasParent() && this.submenu.isInsideChain(context);
        }

        @Override
        protected boolean shouldDismiss(UIContext context)
        {
            return !this.isInsideChain(context);
        }

        @Override
        public void removeFromParent()
        {
            /* The context only tracks the head of the chain, so a submenu would be left
             * on screen with nothing to close it */
            this.closeSubmenu();

            super.removeFromParent();
        }

        @Override
        protected void renderBackground(UIContext context)
        {
            /* Pulling an edge in by the shadow's own size makes it fade out flush with
             * that side rather than spilling over what it came from: the top for a list
             * under a field, and for a submenu the side facing its parent. The body fill
             * then covers the band left inside. */
            int x1 = this.area.x + (this.side ? SHADOW : 0);
            int y1 = this.area.y + (this.side ? 0 : SHADOW);

            context.batcher.dropShadow(x1, y1, this.area.ex(), this.area.ey(), SHADOW, Colors.A50, 0);

            if (BBSSettings.isSurfaceBlur())
            {
                UIHomeBackground.renderAuroraSurface(context, this.area);
            }
            else
            {
                this.area.render(context.batcher, BBSSettings.surfaceDark());
            }
        }

        @Override
        public void setMouse(UIContext context)
        {
            /* A field's list is at least as wide as the field. A submenu hangs off a row
             * that is already as wide as its whole menu, so it sizes to its own rows. */
            int w = Math.max(this.side ? 0 : this.anchor.w, this.minWidth);

            for (ContextAction action : this.actions.getList())
            {
                w = Math.max(action.getWidth(context.batcher.getFont()), w);
            }

            /* A submenu hangs off the right of its row; a field's list drops below it */
            int x = this.side ? this.anchor.ex() : this.anchor.x;
            int y = this.side ? this.anchor.y : this.anchor.ey();

            /* The field's area is relative to whatever viewport it sits in, but this list
             * lives in the screen space overlay, so the anchor has to be converted or the
             * list lands a scroll offset away from the field. */
            this.set(context.globalX(x), context.globalY(y), w, 0)
                .h(this.actions.scroll.scrollSize)
                .maxH(context.menu.height - 10)
                .bounds(context.menu.overlay, 5);
        }

        /**
         * The list is placed once, when it opens. Rather than chase the field as the panel
         * scrolls underneath, just close: an anchored popup that drifts is worse than none.
         */
        @Override
        public boolean subMouseScrolled(UIContext context)
        {
            if (!this.area.isInside(context))
            {
                this.removeFromParent();
            }

            return super.subMouseScrolled(context);
        }
    }
}
