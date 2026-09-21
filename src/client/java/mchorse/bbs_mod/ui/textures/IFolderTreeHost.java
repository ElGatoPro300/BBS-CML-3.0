package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;

/**
 * Host interface for folder tree callbacks.
 */
public interface IFolderTreeHost
{
    public void navigate(Link link);

    public Link getCurrent();

    public default void fillFolderContextMenu(ContextMenuManager menu, Link link)
    {}

    public default void openTab(Link link)
    {}
}
