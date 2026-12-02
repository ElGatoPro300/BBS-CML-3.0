package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.DataPath;

import java.util.List;

/**
 * Orchestrator surface used by {@link SelectionCrudController}.
 */
public interface SelectionCrudHost<T extends ValueGroup>
{
    UIContext getContext();

    UIDataPathList namesList();

    UIDataDashboardPanel<T> panel();

    ContentType typeOf(DataPath path);

    String localOf(String path);

    /** Whether the repository of a type already holds a project with this name: the names of a type are its own. */
    boolean exists(ContentType type, String id);

    void refresh();

    void onDuplicateData(T data);

    List<DataPath> snapshotSelected();

    List<DataPath> snapshotSelectedFiles();
}
