package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.projects.ProjectTrail;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIAddAssetOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.utils.DataPath;

import java.util.List;

/**
 * Create / paste / dupe / rename / delete / forget for the home selection screen.
 *
 * <p>Public repository hooks ({@link #dupeData}, {@link #renameData}, {@link #renameFolder})
 * stay reachable through the orchestrator facade so Open Asset can reuse them.</p>
 */
public class SelectionCrudController<T extends ValueGroup>
{
    private final SelectionCrudHost<T> host;
    /** Type of the last clipboard offer, so a paste cannot land in the wrong repository. */
    private ContentType pasteType;
    /** Type the next create targets, set by the New row that was clicked. */
    private ContentType createType;

    public SelectionCrudController(SelectionCrudHost<T> host)
    {
        this.host = host;
    }

    /** Drop entries from the trail. The projects themselves stay where they are. */
    public void forgetSelected()
    {
        for (DataPath path : this.host.snapshotSelected())
        {
            String id = path.toString();
            ContentType type = this.host.typeOf(path);

            if (type != null)
            {
                ProjectTrail.remove(type.getId(), id);
            }
        }

        this.host.namesList().deselect();
        this.host.refresh();
    }

    public void addData()
    {
        if (Window.isShiftPressed())
        {
            this.addNewData(this.getNextAutoId(this.getCreateType(), DataPath.EMPTY), null);
        }
        else
        {
            this.addNewData(null);
        }
    }

    /** Prompt for a name and create a project of the given type, where this home is. */
    public void addTyped(ContentType type)
    {
        this.addTyped(type, this.host.namesList().getPath());
    }

    /** Prompt for a name and create a project of the given type, with the window in {@code context}. */
    public void addTyped(ContentType type, UIContext context)
    {
        this.addTyped(type, this.host.namesList().getPath(), context);
    }

    /**
     * The same, into a folder named by the caller.
     *
     * <p>The open window runs its own listing and can be somewhere else entirely, so
     * where a new project goes has to travel with the request rather than being read
     * off whichever folder this home was left sitting in.</p>
     */
    public void addTyped(ContentType type, DataPath folder)
    {
        this.addTyped(type, folder, this.host.getContext());
    }

    /**
     * The same, drawing the prompt in a context the caller gives. The home screen of a panel is not in the interface while another panel
     * is open (the menu bar creates from any editor), and then it has no context of its own to put the window in.
     */
    public void addTyped(ContentType type, DataPath folder, UIContext context)
    {
        DataPath into = folder.copy();

        /* Shift is the shortcut BBS has always had: no window, next free number */
        if (Window.isShiftPressed())
        {
            this.createNamed(type, this.getNextAutoId(type, into));

            return;
        }

        UIOverlay.addOverlay(context,
            new UIAddAssetOverlayPanel(type, into, this::createNamed),
            UIAddAssetOverlayPanel.W, UIAddAssetOverlayPanel.H);
    }

    /** Make one, of a type the caller names rather than the one the home defaults to. */
    private void createNamed(ContentType type, String id)
    {
        this.createType = type;
        this.addNewData(id, null);
        this.createType = null;
    }

    public void paste(ContentType type, MapType data)
    {
        this.pasteType = type;
        this.addNewData(data);
    }

    /** The lowest number not taken in a folder: 1, then 2, then 3, as BBS always did. */
    private String getNextAutoId(ContentType type, DataPath folder)
    {
        int i = 1;

        while (true)
        {
            String candidate = folder.getChild(String.valueOf(i)).toString();

            if (!this.host.exists(type, candidate))
            {
                return candidate;
            }

            i += 1;

            if (i >= 10000)
            {
                return folder.getChild("afk").toString();
            }
        }
    }

    private void addNewData(MapType data)
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_ADD,
            UIKeys.PANELS_MODALS_ADD,
            (str) -> this.addNewData(this.host.namesList().getPath(str).toString(), data)
        );

        panel.text.filename();

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    private void addNewData(String name, MapType mapType)
    {
        if (name.trim().isEmpty())
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        /* Creation is told its type by the row that started it, and a paste always
         * goes back to the repository it came from */
        ContentType type = mapType != null && this.pasteType != null ? this.pasteType : this.getCreateType();

        if (type == null)
        {
            return;
        }

        /* The names of a type are its own: a model with that name does not stop a film from having it */
        if (this.host.exists(type, name))
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EXISTS);

            return;
        }

        UIDataDashboardPanel target = this.panelOf(type);
        String local = this.host.localOf(name);

        /* Same ordering rule as openData: activate first, then load */
        this.focusPanel(target);
        target.save();

        ValueGroup data;

        if (mapType == null)
        {
            data = (ValueGroup) type.getRepository().create(local);
            target.fillDefaultData(data);
        }
        else
        {
            data = (ValueGroup) type.getRepository().create(local, mapType);
        }

        /* The new project opens in a tab of its own, Home stays put */
        int home = target.findHomeTab();

        if (home >= 0)
        {
            target.currentTab = home;
        }
        else
        {
            target.tabs.add(new DataTab(null));
            target.currentTab = target.tabs.size() - 1;
        }

        target.fill(data);
        target.save();
        this.host.refresh();
    }

    private ContentType getCreateType()
    {
        return this.createType == null ? this.host.panel().getType() : this.createType;
    }

    public void dupeSelected()
    {
        List<DataPath> files = this.host.snapshotSelectedFiles();

        if (files.isEmpty())
        {
            return;
        }

        if (files.size() == 1)
        {
            DataPath first = files.get(0);

            UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
                UIKeys.GENERAL_DUPE,
                UIKeys.PANELS_MODALS_DUPE,
                (str) -> this.dupeSelected(first, first.getParent().getChild(str).toString())
            );

            panel.text.setText(first.getLast());
            panel.text.filename();

            UIOverlay.addOverlay(this.host.getContext(), panel);

            return;
        }

        int[] remaining = {files.size()};

        for (DataPath src : files)
        {
            String from = src.toString();
            ContentType type = this.host.typeOf(src);
            String to = this.getNextDupeId(type, src);

            if (type == null)
            {
                remaining[0] -= 1;

                continue;
            }

            type.getRepository().load(this.host.localOf(from), (data) ->
            {
                ValueGroup loaded = (ValueGroup) data;

                if (loaded != null)
                {
                    /* The hook is typed to this screen's own content, so it only runs
                     * for it; duplicating a foreign type must not hit the bridge cast */
                    if (type == this.host.panel().getType())
                    {
                        this.host.onDuplicateData((T) loaded);
                    }

                    type.getRepository().save(this.host.localOf(to), loaded.toData().asMap());
                }

                remaining[0] -= 1;

                if (remaining[0] <= 0)
                {
                    this.host.refresh();
                }
            });
        }
    }

    private String getNextDupeId(ContentType type, DataPath source)
    {
        String base = source.getLast();
        DataPath parent = source.getParent();
        String prefix = parent.strings.isEmpty() ? "" : parent.toString() + "/";

        String candidate = prefix + base + "_copy";
        int i = 2;

        while (this.host.exists(type, candidate))
        {
            candidate = prefix + base + "_copy" + i;
            i += 1;
        }

        return candidate;
    }

    private void dupeSelected(DataPath from, String to)
    {
        if (to.trim().isEmpty())
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        ContentType type = this.host.typeOf(from);

        if (this.host.exists(type, to))
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EXISTS);

            return;
        }

        this.dupeData(type, from.toString(), to, this.host::refresh);
    }

    /** Copy a project. See {@link #renameFolder} for why this is reachable from outside. */
    public void dupeData(ContentType type, String from, String to, Runnable done)
    {
        if (type == null)
        {
            return;
        }

        type.getRepository().load(this.host.localOf(from), (data) ->
        {
            ValueGroup loaded = (ValueGroup) data;

            if (loaded != null)
            {
                /* The hook is typed to this screen's own content, so it only runs for
                 * it; duplicating a foreign type must not hit the bridge cast */
                if (type == this.host.panel().getType())
                {
                    this.host.onDuplicateData((T) loaded);
                }

                type.getRepository().save(this.host.localOf(to), loaded.toData().asMap());
            }

            if (done != null)
            {
                done.run();
            }
        });
    }

    public void renameSelected()
    {
        List<DataPath> selected = this.host.snapshotSelected();

        if (selected.size() != 1)
        {
            return;
        }

        DataPath first = selected.get(0);
        String full = first.toString();

        if (!first.getLast().equals("..") && this.host.typeOf(first) == ContentType.FILMS
            && !AssetLockUi.isFilmEditableInList(this.host.localOf(full), first.folder))
        {
            AssetLockUi.notifyFilmLocked(this.host.getContext());

            return;
        }

        if (first.folder)
        {
            UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
                UIKeys.PANELS_MODALS_RENAME_FOLDER_TITLE,
                UIKeys.PANELS_MODALS_RENAME_FOLDER,
                (str) -> this.renameFolder(first, str)
            );

            panel.text.setText(first.getLast());
            panel.text.filename();

            UIOverlay.addOverlay(this.host.getContext(), panel);
        }
        else
        {
            UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
                UIKeys.GENERAL_RENAME,
                UIKeys.PANELS_MODALS_RENAME,
                (str) -> this.renameData(first, first.getParent().getChild(str).toString())
            );

            panel.text.setText(first.getLast());
            panel.text.filename();

            UIOverlay.addOverlay(this.host.getContext(), panel);
        }
    }

    private void renameFolder(DataPath from, String name)
    {
        if (name.trim().isEmpty())
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        this.renameFolder(this.host.typeOf(from), from.toString(), name, this.host::refresh);
    }

    /**
     * Rename a folder in a repository.
     *
     * <p>Public, and told its type rather than looking one up, because the open window
     * browses the same repositories this home lists. Everything that has to happen
     * alongside the rename - the editor holding something inside the folder, the panel
     * that owns it - belongs in one place rather than being written out again there.</p>
     */
    public void renameFolder(ContentType type, String from, String to, Runnable done)
    {
        if (type == null)
        {
            return;
        }

        UIDataDashboardPanel target = this.panelOf(type);
        String localFrom = this.host.localOf(from);

        type.getRepository().renameFolder(localFrom, to, (renamed) ->
        {
            if (!renamed)
            {
                return;
            }

            ValueGroup data = (ValueGroup) target.getData();

            if (data != null && data.getId() != null && data.getId().startsWith(localFrom))
            {
                data.setId(to + "/" + data.getId().substring(localFrom.length()));
            }

            ProjectTrail.renameFolder(type.getId(), localFrom, to);
            target.onDataFolderRenamed(localFrom, to);

            if (done != null)
            {
                done.run();
            }
        });
    }

    private void renameData(DataPath from, String to)
    {
        if (to.trim().isEmpty())
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        ContentType type = this.host.typeOf(from);

        if (this.host.exists(type, to))
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EXISTS);

            return;
        }

        this.renameData(type, from.toString(), to, this.host::refresh);
    }

    /** Rename a project, with everything that hangs off it. See {@link #renameFolder}. */
    public void renameData(ContentType type, String from, String to, Runnable done)
    {
        if (type == null)
        {
            return;
        }

        UIDataDashboardPanel target = this.panelOf(type);
        String localFrom = this.host.localOf(from);
        String localTo = this.host.localOf(to);

        type.getRepository().rename(localFrom, localTo);
        ProjectTrail.rename(type.getId(), localFrom, localTo);

        ValueGroup data = (ValueGroup) target.getData();

        if (data != null && localFrom.equals(data.getId()))
        {
            data.setId(localTo);
        }

        target.onDataRenamed(localFrom, localTo);

        if (done != null)
        {
            done.run();
        }
    }

    public void removeSelected()
    {
        List<DataPath> selected = this.host.snapshotSelected();

        if (selected.isEmpty())
        {
            return;
        }

        for (DataPath path : selected)
        {
            String full = path.toString();

            if (!path.getLast().equals("..") && this.host.typeOf(path) == ContentType.FILMS
                && !AssetLockUi.isFilmEditableInList(this.host.localOf(full), path.folder))
            {
                AssetLockUi.notifyFilmLocked(this.host.getContext());

                return;
            }
        }

        boolean folderOnly = selected.size() == 1 && selected.get(0).folder && !selected.get(0).getLast().equals("..");
        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            folderOnly ? UIKeys.PANELS_MODALS_REMOVE_FOLDER_TITLE : UIKeys.GENERAL_REMOVE,
            folderOnly ? UIKeys.PANELS_MODALS_REMOVE_FOLDER : UIKeys.PANELS_MODALS_REMOVE,
            (confirm) ->
            {
                if (!confirm)
                {
                    return;
                }

                this.removeSelectedNow(selected);
            }
        );

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    private void removeSelectedNow(List<DataPath> selected)
    {
        for (DataPath dataPath : selected)
        {
            String full = dataPath.toString();
            ContentType type = this.host.typeOf(dataPath);
            String local = this.host.localOf(full);

            if (type == null)
            {
                continue;
            }

            UIDataDashboardPanel target = this.panelOf(type);

            if (dataPath.folder)
            {
                if (!dataPath.getLast().equals(".."))
                {
                    /* Told only once it has actually gone: only an empty folder will,
                     * and saying so of one still there closes tabs for its contents */
                    type.getRepository().deleteFolder(local, (removed) ->
                    {
                        if (removed)
                        {
                            ProjectTrail.removeFolder(type.getId(), local);
                            target.onDataFolderRemoved(local);
                        }
                    });
                }
            }
            else
            {
                type.getRepository().delete(local);
                target.onDataRemoved(local);
                ProjectTrail.remove(type.getId(), local);
            }
        }

        this.host.namesList().deselect();
        this.host.refresh();
    }

    private UIDataDashboardPanel panelOf(ContentType type)
    {
        return type.get(this.host.panel().dashboard);
    }

    private void focusPanel(UIDataDashboardPanel<?> target)
    {
        UIDashboard dashboard = this.host.panel().dashboard;

        if (dashboard.getPanels().panel != target)
        {
            dashboard.setPanel(target);
        }
    }
}
