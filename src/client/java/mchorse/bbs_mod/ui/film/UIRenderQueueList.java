package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;

import java.util.List;
import java.util.function.Consumer;

/** The films of the render queue, numbered in the order they will be rendered. */
public class UIRenderQueueList extends UIList<String>
{
    public UIRenderQueueList(Consumer<List<String>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = 16;
    }

    @Override
    protected boolean sortElements()
    {
        /* The queue is ordered on purpose */
        return false;
    }

    @Override
    protected String elementToString(UIContext context, int i, String element)
    {
        return (i + 1) + ". " + element;
    }
}
