package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.utils.DataPath;

import java.util.List;

/**
 * Create / folder / rename / dupe / remove prompts for the open-asset overlay.
 */
public class OpenAssetActions
{
    private final Host host;

    public OpenAssetActions(Host host)
    {
        this.host = host;
    }

    public void create()
    {
        Runnable creator = this.host.source().getCreator();

        if (creator != null)
        {
            creator.run();
        }
    }

    /** Prompt for a name and make a folder under the one being browsed. */
    public void addFolder()
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE,
            UIKeys.PANELS_MODALS_ADD_FOLDER,
            this::addFolder
        );

        panel.text.filename();

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    private void addFolder(String name)
    {
        if (name.trim().isEmpty())
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        DataPath folder = this.host.names().getPath().copy();
        DataPath created = folder.getChild(name);

        created.folder = true;

        this.host.source().addFolder(created.toString(), () -> this.host.refresh(folder, created));
    }

    public void renameSelected()
    {
        DataPath path = this.getManageable();

        if (path == null || !this.host.source().canChange(path))
        {
            return;
        }

        if (this.host.source().thumbnailRepository() != null
            && !AssetLockUi.isFilmEditableInList(path.toString(), path.folder))
        {
            AssetLockUi.notifyFilmLocked(this.host.getContext());

            return;
        }

        DataPath copy = path.copy();
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            copy.folder ? UIKeys.PANELS_MODALS_RENAME_FOLDER_TITLE : UIKeys.GENERAL_RENAME,
            copy.folder ? UIKeys.PANELS_MODALS_RENAME_FOLDER : UIKeys.PANELS_MODALS_RENAME,
            (str) -> this.moveTo(copy, str, false)
        );

        panel.text.setText(copy.getLast());
        panel.text.filename();

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    public void dupeSelected()
    {
        DataPath path = this.getManageable();

        if (path == null || path.folder || !this.host.source().canDuplicate())
        {
            return;
        }

        DataPath copy = path.copy();
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_DUPE,
            UIKeys.PANELS_MODALS_DUPE,
            (str) -> this.moveTo(copy, str, true)
        );

        /* Offered as a name that is free, so confirming straight away does something */
        panel.text.setText(copy.getLast() + "_copy");
        panel.text.filename();

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    private void moveTo(DataPath path, String name, boolean copy)
    {
        if (name.trim().isEmpty())
        {
            this.host.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        DataPath destination = path.getParent().getChild(name);
        String to = destination.toString();

        if (to.equals(path.toString()) || this.host.names().hasInHierarchy(to))
        {
            return;
        }

        if (copy)
        {
            this.host.source().duplicate(path, to, () -> this.host.refresh(this.host.names().getPath().copy(), destination));
        }
        else
        {
            this.host.source().rename(path, to, () -> this.host.refresh(this.host.names().getPath().copy(), destination));
        }
    }

    public void removeSelected()
    {
        List<DataPath> selected = this.host.getSelected();

        if (selected.isEmpty() || !selected.stream().allMatch(this.host.source()::canChange))
        {
            return;
        }

        if (this.host.source().thumbnailRepository() != null)
        {
            for (DataPath path : selected)
            {
                if (!AssetLockUi.isFilmEditableInList(path.toString(), path.folder))
                {
                    AssetLockUi.notifyFilmLocked(this.host.getContext());

                    return;
                }
            }
        }

        /* Only an empty folder will go, and the repository simply refuses the rest
         * without a word, so the whole removal quietly did nothing. Said here instead,
         * before anything is removed: half of a batch going through and half being
         * turned away is worse than being told to empty the folder first */
        for (DataPath path : selected)
        {
            if (path.folder && this.host.names().hasChildren(path))
            {
                this.host.getContext().notifyError(UIKeys.PANELS_MODALS_REMOVE_FOLDER_FULL);

                return;
            }
        }

        /* One folder on its own is worth saying so, since only an empty one will go.
         * A pile of things is asked about as a pile */
        boolean folder = selected.size() == 1 && selected.get(0).folder;
        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            folder ? UIKeys.PANELS_MODALS_REMOVE_FOLDER_TITLE : UIKeys.GENERAL_REMOVE,
            folder ? UIKeys.PANELS_MODALS_REMOVE_FOLDER : UIKeys.PANELS_MODALS_REMOVE,
            (confirm) ->
            {
                if (!confirm)
                {
                    return;
                }

                for (DataPath path : selected)
                {
                    this.host.source().remove(path);
                }

                this.host.refreshHere();
            }
        );

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    private DataPath getManageable()
    {
        List<DataPath> selected = this.host.getSelected();

        return selected.size() == 1 ? selected.get(0) : null;
    }

    public interface Host
    {
        UIContext getContext();

        OpenAssetSource source();

        OpenAssetBandedPathList names();

        List<DataPath> getSelected();

        void refresh(DataPath folder, DataPath select);

        void refreshHere();
    }
}
