package mchorse.bbs_mod.ui.dashboard.openasset;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.io.File;
import java.util.Collection;
import java.util.function.Consumer;

/**
 * Where a source's listing comes from, and what opening one of its entries does.
 *
 * <p>Two of the four are repositories of projects and two are trees of asset files,
 * but both hand back flat paths with slashes in them, which the path list folds into
 * folders. The window itself never has to know which it is showing.</p>
 */
public interface OpenAssetSource
{
    default IRepository<? extends ValueGroup> thumbnailRepository()
    {
        return null;
    }

    void requestNames(Consumer<Collection<String>> consumer);

    void open(String path);

    Icon getFileIcon();

    File getFolder();

    /** Null when there is nothing to make here. */
    Runnable getCreator();

    void addFolder(String path, Runnable done);

    /** Move an entry into another folder. */
    void move(DataPath path, String to, Runnable done);

    /** Whether entries here may be renamed, copied or deleted from this window. */
    boolean canManage();

    /** Whether this entry may be renamed or removed: a source can allow most of its entries and refuse some. */
    default boolean canChange(DataPath path)
    {
        return true;
    }

    /** Whether the entries of this source can be copied. */
    default boolean canDuplicate()
    {
        return true;
    }

    void rename(DataPath path, String to, Runnable done);

    /** Only ever called for a file: a folder has no single thing to copy. */
    void duplicate(DataPath path, String to, Runnable done);

    void remove(DataPath path);
}
