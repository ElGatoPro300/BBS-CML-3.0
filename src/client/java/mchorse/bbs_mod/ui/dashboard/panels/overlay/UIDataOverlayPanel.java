package mchorse.bbs_mod.ui.dashboard.panels.overlay;

import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;

import java.io.File;
import java.util.function.Consumer;

public class UIDataOverlayPanel <T extends ValueGroup> extends UICRUDOverlayPanel
{
    protected UIDataDashboardPanel<T> panel;

    public UIDataOverlayPanel(IKey title, UIDataDashboardPanel<T> panel, Consumer<String> callback)
    {
        super(title, callback);

        this.panel = panel;

        this.namesList.setFilmBadgeIdProvider((p) -> this.isFilmsPanel() ? p.toString() : null);

        this.namesList.context((menu) ->
        {
            if (this.isFilmsPanel() && AssetLockClient.canManage())
            {
                DataPath selected = this.namesList.getCurrentFirst();

                if (selected != null && !selected.folder)
                {
                    menu.action(Icons.LOCKED, AssetLockUi.lockActionLabel(AssetLockType.FILM),
                        () -> AssetLockUi.openMenu(this.getContext(), AssetLockType.FILM, selected.toString()));
                }
            }

            menu.action(Icons.FOLDER, UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE, this::addNewFolder);

            if (this.panel.getData() != null)
            {
                menu.action(Icons.COPY, UIKeys.PANELS_CONTEXT_COPY, this::copy);
            }

            try
            {
                MapType data = Window.getClipboardMap("_ContentType_" + this.panel.getType().getId());

                if (data != null)
                {
                    menu.action(Icons.PASTE, UIKeys.PANELS_CONTEXT_PASTE, () -> this.paste(data));
                }
            }
            catch (Exception e)
            {}

            File folder = this.panel.getType().getRepository().getFolder();

            if (folder != null)
            {
                menu.action(Icons.FOLDER, UIKeys.PANELS_CONTEXT_OPEN, () ->
                {
                    UIUtils.openFolder(new File(folder, this.namesList.getPath().toString()));
                });
            }
        });
    }

    private void copy()
    {
        Window.setClipboard(this.panel.getData().toData().asMap(), "_ContentType_" + this.panel.getType().getId());
    }

    private void paste(MapType data)
    {
        this.addNewData(data);
    }

    /* CRUD */

    @Override
    protected void addNewData(String name, MapType mapType)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (!this.namesList.hasInHierarchy(name))
        {
            this.panel.save();

            T data = null;
            this.namesList.addFile(name);

            if (mapType == null)
            {
                data = (T) this.panel.getType().getRepository().create(name);

                this.fillDefaultData(data);
            }
            else
            {
                data = (T) this.panel.getType().getRepository().create(name, mapType);
            }

            this.panel.fill(data);
        }
    }

    @Override
    protected void addNewFolder(String path)
    {
        if (path.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        this.panel.getType().getRepository().addFolder(path, (bool) ->
        {
            if (bool)
            {
                this.panel.requestNames();
            }
        });
    }

    protected void fillDefaultData(T data)
    {
        this.panel.fillDefaultData(data);
    }

    @Override
    protected void dupeData(String name)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (this.panel.getData() != null && !this.namesList.hasInHierarchy(name))
        {
            this.panel.save();
            this.panel.getType().getRepository().save(name, this.panel.getData().toData().asMap());
            this.namesList.addFile(name);

            T data = (T) this.panel.getType().getRepository().create(name, this.panel.getData().toData().asMap());

            this.panel.fill(data);
        }
    }

    private boolean isFilmsPanel()
    {
        return this.panel != null && this.panel.getType() == ContentType.FILMS;
    }

    @Override
    protected void renameData(String name)
    {
        if (this.panel.getData() != null && this.isFilmsPanel()
            && !AssetLockUi.isFilmEditableInList(this.panel.getData().getId(), false))
        {
            AssetLockUi.notifyFilmLocked(this.getContext());

            return;
        }

        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (this.panel.getData() != null && !this.namesList.hasInHierarchy(name))
        {
            String from = this.panel.getData().getId();

            this.panel.getType().getRepository().rename(from, name);

            this.namesList.removeFile(this.panel.getData().getId());
            this.namesList.addFile(name);

            this.panel.getData().setId(name);
            this.panel.onDataRenamed(from, name);
        }
    }

    @Override
    protected void renameFolder(String name)
    {
        String path = this.namesList.getCurrentFirst().toString();

        if (this.isFilmsPanel() && !AssetLockUi.isFilmEditableInList(path, true))
        {
            AssetLockUi.notifyFilmLocked(this.getContext());

            return;
        }

        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        this.panel.getType().getRepository().renameFolder(path, name, (bool) ->
        {
            if (bool)
            {
                if (this.panel.getData() != null)
                {
                    String id = this.panel.getData().getId();

                    this.panel.getData().setId(name + "/" + id.substring(path.length()));
                }

                this.panel.onDataFolderRenamed(path, name);

                this.panel.requestNames();
            }
        });
    }

    @Override
    protected void removeData()
    {
        if (this.panel.getData() != null)
        {
            String id = this.panel.getData().getId();

            if (this.isFilmsPanel() && !AssetLockUi.isFilmEditableInList(id, false))
            {
                AssetLockUi.notifyFilmLocked(this.getContext());

                return;
            }

            this.panel.getType().getRepository().delete(id);

            this.namesList.removeFile(this.panel.getData().getId());
            this.panel.fill(null);
            this.panel.onDataRemoved(id);
        }
    }

    @Override
    protected void removeFolder()
    {
        String path = this.namesList.getCurrentFirst().toString();

        if (this.isFilmsPanel() && !AssetLockUi.isFilmEditableInList(path, true))
        {
            AssetLockUi.notifyFilmLocked(this.getContext());

            return;
        }

        this.panel.getType().getRepository().deleteFolder(path, (bool) ->
        {
            if (bool)
            {
                this.panel.onDataFolderRemoved(path);
                this.panel.requestNames();
            }
        });
    }
}
