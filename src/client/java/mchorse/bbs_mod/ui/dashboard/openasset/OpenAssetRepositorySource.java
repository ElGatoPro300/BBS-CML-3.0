package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.cubic.model.ModelFolders;
import mchorse.bbs_mod.projects.ProjectTrail;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UISelectionScreen;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.io.File;
import java.util.Collection;
import java.util.function.Consumer;

/** Films and particles: a repository of projects, folders and all. */
public class OpenAssetRepositorySource implements OpenAssetSource
{
    private final OpenAssetSourceHost host;
    private final ContentType type;
    private final Icon icon;

    public OpenAssetRepositorySource(OpenAssetSourceHost host, ContentType type, Icon icon)
    {
        this.host = host;
        this.type = type;
        this.icon = icon;
    }

    @Override
    public void requestNames(Consumer<Collection<String>> consumer)
    {
        UIDataUtils.requestNames(this.type, consumer);
    }

    @Override
    public void open(String path)
    {
        this.host.dashboard().openProject(this.type, path);
        this.host.closeOverlay();
    }

    @Override
    public Icon getFileIcon()
    {
        return this.icon;
    }

    @Override
    public IRepository<? extends ValueGroup> thumbnailRepository()
    {
        return this.type == ContentType.FILMS ? this.type.getRepository() : null;
    }

    @Override
    public File getFolder()
    {
        return this.type.getRepository().getFolder();
    }

    @Override
    public Runnable getCreator()
    {
        return () ->
        {
            UIFilmPanel film = this.host.dashboard().getPanel(UIFilmPanel.class);

            if (film != null && film.selectionPanel != null)
            {
                /* Made in the folder this window is browsing, not the one the home
                 * screen happens to be sat in behind it */
                film.selectionPanel.addTyped(this.type, this.host.currentFolder(), this.host.dashboard().context);
                this.host.closeOverlay();
            }
        };
    }

    @Override
    public void addFolder(String path, Runnable done)
    {
        this.type.getRepository().addFolder(path, (added) ->
        {
            if (added)
            {
                done.run();
            }
        });
    }

    @Override
    public boolean canChange(DataPath path)
    {
        return this.type.canModify() && (this.type != ContentType.MODELS || ModelFolders.canChange(path.toString(), path.folder));
    }

    @Override
    public boolean canDuplicate()
    {
        return this.type.canDuplicate();
    }

    @Override
    public void move(DataPath path, String to, Runnable done)
    {
        /* A model that moves takes the editor that has it open along, which only the home knows how to do */
        if (this.type == ContentType.MODELS && this.host.home() != null)
        {
            if (this.canChange(path))
            {
                this.rename(path, to, done);
            }

            return;
        }

        IRepository<?> repository = this.type.getRepository();

        if (path.folder)
        {
            repository.renameFolder(path.toString(), to, (moved) ->
            {
                if (moved)
                {
                    done.run();
                }
            });
        }
        else
        {
            repository.rename(path.toString(), to);
            done.run();
        }
    }

    @Override
    public boolean canManage()
    {
        return true;
    }

    @Override
    public void rename(DataPath path, String to, Runnable done)
    {
        UISelectionScreen<?> home = this.host.home();

        if (home == null)
        {
            return;
        }

        if (path.folder)
        {
            home.renameFolder(this.type, path.toString(), to, done);
        }
        else
        {
            home.renameData(this.type, path.toString(), to, done);
        }
    }

    @Override
    public void duplicate(DataPath path, String to, Runnable done)
    {
        UISelectionScreen<?> home = this.host.home();

        if (home != null)
        {
            home.dupeData(this.type, path.toString(), to, done);
        }
    }

    @Override
    public void remove(DataPath path)
    {
        IRepository<?> repository = this.type.getRepository();
        UIDataDashboardPanel panel = this.type.get(this.host.dashboard());
        String id = path.toString();

        if (path.folder)
        {
            /* Only ever an empty one, the same as the manager this came from, and
             * the panel is told only once it has actually gone: saying so of a
             * folder that is still there closes the tabs of everything in it */
            repository.deleteFolder(id, (removed) ->
            {
                if (!removed)
                {
                    return;
                }

                ProjectTrail.removeFolder(this.type.getId(), id);

                if (panel != null)
                {
                    panel.onDataFolderRemoved(id);
                }
            });
        }
        else
        {
            repository.delete(id);
            /* Nothing to go back to, so it has no business on the home screen */
            ProjectTrail.remove(this.type.getId(), id);

            if (panel != null)
            {
                panel.onDataRemoved(id);
            }
        }
    }
}
