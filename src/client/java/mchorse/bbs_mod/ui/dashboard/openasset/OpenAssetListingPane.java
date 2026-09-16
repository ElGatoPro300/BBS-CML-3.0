package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.DataPath;

/**
 * The pane both views of the listing live in, and the one element that sees a click
 * over either of them: a drag has to be armed wherever it started and released
 * wherever it ends up, which is neither view's business.
 */
public class OpenAssetListingPane extends UIElement
{
    private final OpenAssetDragController drag;
    private final UIDataPathList names;

    public OpenAssetListingPane(OpenAssetDragController drag, UIDataPathList names)
    {
        this.drag = drag;
        this.names = names;
    }

    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        /* Sampled before the click is handled: clicking a folder that was already
         * picked walks into it, which would leave a different entry under the mouse */
        DataPath path = context.mouseButton == 0 ? this.drag.hovered(context) : null;
        IUIElement element = super.childrenMouseClicked(context);

        if (element != null && path != null)
        {
            this.drag.arm(context, path);
        }

        return element;
    }

    /**
     * Reached only when neither view took the click, which means it landed on the
     * pane itself rather than on an entry: let go of whatever was picked, the way
     * clicking the empty part of a file manager does.
     */
    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.area.isInside(context))
        {
            this.names.deselect();

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.drag.drop(context);

        return super.subMouseReleased(context);
    }

    /**
     * Pick whatever the menu is being opened over, the bare pane included: the menu
     * is built from the selection, so it has to be told what was actually aimed at
     * before it is put together.
     */
    @Override
    protected boolean mouseClickedContextMenu(UIContext context)
    {
        if (context.mouseButton == 1 && this.area.isInside(context))
        {
            DataPath path = this.drag.hovered(context);

            if (path == null)
            {
                this.names.deselect();
            }
            else if (!this.names.getCurrent().contains(path))
            {
                this.names.setCurrent(path);
            }
        }

        return super.mouseClickedContextMenu(context);
    }
}
