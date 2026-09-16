package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UISelectionScreen;
import mchorse.bbs_mod.utils.DataPath;

/**
 * Orchestrator hooks used by repository/asset sources and the sidebar.
 */
public interface OpenAssetSourceHost
{
    UIDashboard dashboard();

    void closeOverlay();

    /** Folder currently shown in the listing (copy-safe). */
    DataPath currentFolder();

    UISelectionScreen<?> home();

    OpenAssetSource currentSource();

    void setSource(OpenAssetSource source);
}
