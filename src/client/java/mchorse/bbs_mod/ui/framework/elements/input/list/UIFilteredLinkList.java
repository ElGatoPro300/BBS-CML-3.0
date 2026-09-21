package mchorse.bbs_mod.ui.framework.elements.input.list;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.FilteredLink;

import java.util.List;
import java.util.function.Consumer;

public class UIFilteredLinkList extends UIList<FilteredLink>
{
    public UIFilteredLinkList(Consumer<List<FilteredLink>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = 20;
    }

    @Override
    protected String elementToString(UIContext context, int i, FilteredLink element)
    {
        if (element == null || element.path == null)
        {
            return (i + 1) + ". ---";
        }

        String filename = StringUtils.fileName(element.path.path);

        if (filename.isEmpty())
        {
            filename = element.path.toString();
        }

        return (i + 1) + ". " + filename;
    }

    @Override
    public void renderPostListElement(UIContext context, FilteredLink element, int i, int x, int y, boolean hover, boolean selected)
    {
        super.renderPostListElement(context, element, i, x, y, hover, selected);

        if (hover && element != null && element.path != null)
        {
            LabelTooltip tooltip = new LabelTooltip(IKey.raw(element.path.toString()), Direction.RIGHT);

            context.tooltip.area.set(x, y, this.area.w, this.scroll.scrollItemSize);
            tooltip.renderTooltip(context);
        }
    }

    @Override
    protected boolean sortElements()
    {
        this.list.sort((a, b) -> NaturalOrderComparator.compare(true, a.toString(), b.toString()));

        return true;
    }
}
