package mchorse.bbs_mod.ui.film.toolbar;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.utils.icons.Icon;

import java.util.ArrayList;
import java.util.List;

/** A button of a timeline toolbar and the rows of the menu it opens. */
public class ToolbarSection
{
    public final IKey label;
    public final Icon icon;
    public final List<ToolbarItem> items = new ArrayList<>();

    public ToolbarSection(IKey label, Icon icon)
    {
        this.label = label;
        this.icon = icon;
    }

    public ToolbarSection add(ToolbarItem... items)
    {
        this.items.addAll(List.of(items));

        return this;
    }
}
