package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;

/** Window commands supplied by the active editor to the shared menu bar. */
public interface DashboardWindowActions
{
    default void fillToolsMenu(ContextMenuManager menu)
    {}

    default void fillHistoryToolsMenu(ContextMenuManager menu)
    {}

    default void fillCollabToolsMenu(ContextMenuManager menu)
    {}

    default void fillPanelsMenu(ContextMenuManager menu)
    {}

    void fillLayoutMenu(ContextMenuManager menu);
}
