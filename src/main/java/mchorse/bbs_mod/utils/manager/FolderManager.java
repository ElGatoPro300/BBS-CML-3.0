package mchorse.bbs_mod.utils.manager;

import mchorse.bbs_mod.settings.values.core.ValueGroup;

import java.io.File;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Folder based manager
 */
public abstract class FolderManager <T extends ValueGroup> implements IManager<T>
{
    protected Supplier<File> folder;

    public FolderManager(Supplier<File> folder)
    {
        this.folder = folder;
    }

    public File getFolder()
    {
        File file = this.folder.get();

        if (!file.exists())
        {
            file.mkdirs();
        }

        return file;
    }

    @Override
    public boolean exists(String name)
    {
        return this.getFile(name).exists();
    }

    @Override
    public boolean rename(String from, String to)
    {
        File file = this.getFile(from);

        if (file != null && file.exists())
        {
            if (file.renameTo(this.getFile(to)))
            {
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean delete(String name)
    {
        File file = this.getFile(name);

        return file != null && file.delete();
    }

    /**
     * Add a folder.
     */
    public boolean addFolder(String path)
    {
        File folder = this.getFolder(this.normalizePath(path));

        if (folder.exists())
        {
            return false;
        }

        return folder.mkdirs();
    }

    /**
     * Rename given folder to another name. From and to arguments expect trailing slashes!
     */
    public boolean renameFolder(String from, String to)
    {
        from = this.normalizePath(from);
        to = this.normalizePath(to);

        File folder = this.getFolder(from);

        if (folder.isDirectory())
        {
            if (folder.renameTo(this.getFolder(to)))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Delete a folder, along with whatever is left in it that this manager does not own.
     *
     * <p>Refused outright if anything below it is data: that is the browser's own rule,
     * and it asks before getting here. What is left over is another matter. A folder can
     * look empty in the browser and still hold files nothing here lists - something the
     * game wrote beside the data, or a leftover of a format that has moved on - and
     * leaving it at a bare delete meant such a folder could never be removed at all, no
     * matter how empty it looked.</p>
     */
    public boolean deleteFolder(String path)
    {
        File folder = this.getFolder(this.normalizePath(path));

        if (!folder.isDirectory() || this.hasData(folder))
        {
            return false;
        }

        return deleteTree(folder);
    }

    /** Whether any of this manager's own data is filed anywhere below here. */
    private boolean hasData(File folder)
    {
        File[] files = folder.listFiles();

        /* Cannot see inside it, so it is not ours to empty */
        if (files == null)
        {
            return true;
        }

        for (File file : files)
        {
            if (file.isDirectory() ? this.hasData(file) : this.isData(file))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean deleteTree(File file)
    {
        File[] files = file.listFiles();

        if (files != null)
        {
            for (File child : files)
            {
                if (!deleteTree(child))
                {
                    return false;
                }
            }
        }

        return file.delete();
    }

    private String normalizePath(String path)
    {
        return path.endsWith("/") ? path : path + "/";
    }

    @Override
    public Collection<String> getKeys()
    {
        Set<String> set = new HashSet<>();

        if (this.folder == null)
        {
            return set;
        }

        this.recursiveFind(set, this.getFolder(), "");

        return set;
    }

    /**
     * Data ids, plus a trailing slash entry for any folder that contributed none.
     *
     * <p>A folder is normally implied by the ids inside it, so it only needs naming
     * when nothing in it was listed. That is not just an empty folder: one holding
     * files this manager does not own, or subfolders in the same state, has contents
     * and still nothing to list. Going by emptiness alone dropped those from the set
     * entirely, so a folder vanished out of the browser the moment the last thing this
     * manager recognised was deleted from it, taking the way back in with it.</p>
     */
    private void recursiveFind(Set<String> set, File folder, String prefix)
    {
        File[] listed = folder.listFiles();

        if (listed == null)
        {
            return;
        }

        for (File file : listed)
        {
            String name = file.getName();

            if (file.isFile() && this.isData(file))
            {
                set.add(prefix + name.substring(0, name.lastIndexOf(".")));
            }
            else if (file.isDirectory() && !name.startsWith("_"))
            {
                String path = prefix + name + "/";
                int before = set.size();

                this.recursiveFind(set, file, path);

                if (set.size() == before)
                {
                    set.add(path);
                }
            }
        }
    }

    protected boolean isData(File file)
    {
        return file.getName().endsWith(this.getExtension());
    }

    public File getFile(String name)
    {
        if (this.folder == null)
        {
            return null;
        }

        return new File(this.getFolder(), name + this.getExtension());
    }

    public File getFolder(String path)
    {
        if (this.folder == null)
        {
            return null;
        }

        return new File(this.getFolder(), path);
    }

    protected String getExtension()
    {
        return ".json";
    }
}
