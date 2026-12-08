package mchorse.bbs_mod.ui.film.toolbar;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.keys.KeyCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** A row of a toolbar menu, declared together with what it does: an action, a submenu or a separator. */
public class ToolbarItem
{
    private final IKey label;
    private Supplier<List<ToolbarItem>> children = List::of;
    private Runnable action;
    private Icon icon;
    private KeyCombo shortcut;
    private String gesture;
    private BooleanSupplier enabled;
    private Supplier<IKey> disabledReason;
    private boolean destructive;

    public static ToolbarItem separator()
    {
        return new ToolbarItem(null, null);
    }

    public static ToolbarItem action(IKey label, Runnable action)
    {
        return new ToolbarItem(label, action);
    }

    public static ToolbarItem submenu(IKey label, ToolbarItem... items)
    {
        ToolbarItem item = new ToolbarItem(label, null);

        List<ToolbarItem> children = List.of(items);

        item.children = () -> children;

        return item;
    }

    /** A submenu whose rows change while the toolbar lives, asked for when they are needed. */
    public static ToolbarItem submenu(IKey label, Supplier<List<ToolbarItem>> items)
    {
        ToolbarItem item = new ToolbarItem(label, null);

        item.children = items;

        return item;
    }

    private ToolbarItem(IKey label, Runnable action)
    {
        this.label = label;
        this.action = action;
    }

    public ToolbarItem icon(Icon icon)
    {
        this.icon = icon;

        return this;
    }

    /** The key combination shown on the row; the key itself is registered by the owner of the action. */
    public ToolbarItem shortcut(KeyCombo shortcut)
    {
        this.shortcut = shortcut;

        return this;
    }

    /** What clicking a submenu row does, besides it opening on hover. */
    public ToolbarItem defaultAction(Runnable action)
    {
        this.action = action;

        return this;
    }

    /** The row also happens on a left click on the timeline with a key held, which is not a key binding. */
    public ToolbarItem clickShortcut(int modifier)
    {
        this.gesture = KeyCodes.getName(modifier) + " + " + KeyCodes.LEFT_MOUSE;

        return this;
    }

    public ToolbarItem enabledIf(BooleanSupplier enabled)
    {
        this.enabled = enabled;

        return this;
    }

    /** Why the row is disabled, for causes the user would not guess. */
    public ToolbarItem disabledReason(Supplier<IKey> disabledReason)
    {
        this.disabledReason = disabledReason;

        return this;
    }

    public ToolbarItem destructive()
    {
        this.destructive = true;

        return this;
    }

    public boolean isSeparator()
    {
        return this.label == null;
    }

    public boolean isEnabled()
    {
        return this.enabled == null || this.enabled.getAsBoolean();
    }

    public boolean hasChildren()
    {
        return !this.getChildren().isEmpty();
    }

    public boolean hasAction()
    {
        return this.action != null;
    }

    public boolean isDestructive()
    {
        return this.destructive;
    }

    public IKey getLabel()
    {
        return this.label;
    }

    public Icon getIcon()
    {
        return this.icon;
    }

    public KeyCombo getShortcut()
    {
        return this.shortcut;
    }

    /** What is written on the right of the row, or null. */
    public String getShortcutText()
    {
        return this.gesture != null || this.shortcut == null ? this.gesture : this.shortcut.getKeyCombo();
    }

    public List<ToolbarItem> getChildren()
    {
        return this.children.get();
    }

    public IKey getDisabledReason()
    {
        return this.disabledReason == null ? null : this.disabledReason.get();
    }

    public void run()
    {
        if (this.action != null)
        {
            this.action.run();
        }
    }
}
