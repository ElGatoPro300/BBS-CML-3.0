package mchorse.bbs_mod.ui.utils.context;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/**
 * Reusable cascading submenu action for dropdown-based context menus.
 * Renders a right-chevron indicator and opens a child flyout menu on hover or click.
 */
public class UISubmenuAction extends ContextAction
{
    private static final int CHEVRON_W = 4;
    private static final int CHEVRON_H = 6;

    private final UIDropdown.UIDropdownList parent;
    private final Area row = new Area();
    private final Consumer<ContextMenuManager> builder;
    private UIDropdown.UIDropdownList submenu;

    public UISubmenuAction(UIDropdown.UIDropdownList parent, Icon icon, IKey label, Consumer<ContextMenuManager> builder)
    {
        super(icon, label, null);

        this.parent = parent;
        this.builder = builder;
        this.runnable = this::open;
    }

    private void open()
    {
        UIContext context = this.parent.getContext();

        if (context == null || !this.parent.isEnabled() || !this.parent.canBeSeen()
            || this.submenu != null && this.submenu.hasParent() && this.submenu.isEnabled())
        {
            return;
        }

        UIDropdown.UIDropdownList list = new UIDropdown.UIDropdownList(this.row, true);
        ContextMenuManager manager = new ContextMenuManager().custom(list);

        this.builder.accept(manager);
        manager.create();

        this.submenu = list;
        this.parent.openSubmenu(context, list);
    }

    @Override
    public boolean closesMenu()
    {
        return false;
    }

    @Override
    public int getWidth(FontRenderer font)
    {
        return super.getWidth(font) + CHEVRON_W + 8;
    }

    @Override
    public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
    {
        super.render(context, font, x, y, w, h, hover, selected);

        this.row.set(x, y, w, h);

        int cx = x + w - CHEVRON_W - 6;
        int cy = y + (h - CHEVRON_H) / 2;

        for (int i = 0; i < CHEVRON_W; i++)
        {
            context.batcher.box(cx + i, cy + i, cx + i + 1, cy + CHEVRON_H - i, Colors.WHITE);
        }

        if (hover && this.parent.isEnabled())
        {
            context.defer(this::open);
        }
        else if (this.submenu != null && this.submenu.hasParent() && !this.submenu.isInsideChain(context))
        {
            /* The mouse left the row and is not in the submenu either: it closes, as a cascade does */
            this.submenu.removeFromParent();
            this.submenu = null;
        }
    }
}
