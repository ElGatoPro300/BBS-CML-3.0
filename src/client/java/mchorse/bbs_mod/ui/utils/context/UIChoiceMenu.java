package mchorse.bbs_mod.ui.utils.context;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Picking one option out of a fixed set, as a context menu: every option on a row of its own
 * with its icon and its name, the active one highlighted, and the whole list auto-keyed so a
 * pick is a two-stroke gesture — open, then press the option's number.
 *
 * @param <T> the option type — an enum, usually.
 */
public class UIChoiceMenu <T>
{
    private final Iterable<T> options;

    private T current;
    private Function<T, Icon> icon = (option) -> Icons.NONE;
    private Function<T, IKey> label;

    private Function<T, Integer> color;

    private Predicate<T> available;
    private Function<T, IKey> unavailableLabel;

    public static <T> UIChoiceMenu<T> of(Iterable<T> options)
    {
        return new UIChoiceMenu<>(options);
    }

    public static <T> UIChoiceMenu<T> of(T[] options)
    {
        return new UIChoiceMenu<>(Arrays.asList(options));
    }

    private UIChoiceMenu(Iterable<T> options)
    {
        this.options = options;
    }

    public UIChoiceMenu<T> current(T current)
    {
        this.current = current;

        return this;
    }

    public UIChoiceMenu<T> icon(Function<T, Icon> icon)
    {
        this.icon = icon;

        return this;
    }

    public UIChoiceMenu<T> label(Function<T, IKey> label)
    {
        this.label = label;

        return this;
    }

    public UIChoiceMenu<T> color(Function<T, Integer> color)
    {
        this.color = color;

        return this;
    }

    public UIChoiceMenu<T> unavailable(Predicate<T> available, Function<T, IKey> label)
    {
        this.available = available;
        this.unavailableLabel = label;

        return this;
    }

    public void open(UIContext context, Consumer<T> pick)
    {
        if (context != null)
        {
            context.replaceContextMenu((menu) -> this.build(menu, pick));
        }
    }

    public void build(ContextMenuManager menu, Consumer<T> pick)
    {
        this.build(menu, null, pick);
    }

    public void build(ContextMenuManager menu, IKey keysCategory, Consumer<T> pick)
    {
        if (keysCategory == null)
        {
            menu.autoKeys();
        }
        else
        {
            menu.autoKeys(keysCategory);
        }

        for (T option : this.options)
        {
            if (this.available != null && !this.available.test(option))
            {
                menu.action(this.icon.apply(option), this.unavailableLabel.apply(option), Colors.GRAY & Colors.RGB, () -> {});

                continue;
            }

            Icon icon = this.icon.apply(option);
            IKey label = this.label.apply(option);
            Runnable run = () -> pick.accept(option);

            if (option.equals(this.current))
            {
                menu.action(icon, label, true, run);
            }
            else
            {
                menu.action(icon, label, this.color == null ? 0 : this.color.apply(option), run);
            }
        }
    }
}
