package mchorse.bbs_mod.utils.manager;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.manager.storage.IDataStorage;
import mchorse.bbs_mod.utils.manager.storage.JSONLikeStorage;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Base JSON manager which loads and saves different data
 * structures based upon Data API
 */
public abstract class BaseManager <T extends ValueGroup> extends FolderManager<T>
{
    protected IDataStorage storage = new JSONLikeStorage();
    protected boolean backUps;

    public BaseManager(Supplier<File> folder)
    {
        super(folder);
    }

    @Override
    public final T create(String id, MapType data)
    {
        T object = this.createData(id, data);

        object.setId(id);

        return object;
    }

    protected abstract T createData(String id, MapType mapType);

    @Override
    public T load(String id)
    {
        /* A save still waiting for the writer must be on disk before it is read back */
        DeferredWriter.get().await(this.getFile(id));

        try
        {
            MapType mapType = this.storage.load(this.getFile(id));
            T data = this.create(id, mapType);

            return data;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return null;
    }

    @Override
    public boolean save(String id, MapType data)
    {
        DeferredWriter.get().await(this.getFile(id));

        return this.write(id, this.getFile(id), data);
    }

    @Override
    public boolean saveDeferred(String id, MapType data)
    {
        this.saveDeferred(id, data, (written) -> {});

        return true;
    }

    @Override
    public void saveDeferred(String id, MapType data, Consumer<Boolean> callback)
    {
        DeferredWriter.get().submit(this.getFile(id), data, (file, map) ->
        {
            if (!this.write(id, file, map))
            {
                throw new IOException("The document was not written: " + id);
            }
        }).thenAccept(callback);
    }

    @Override
    public boolean exists(String name)
    {
        DeferredWriter.get().await(this.getFile(name));

        return super.exists(name);
    }

    @Override
    public boolean rename(String from, String to)
    {
        DeferredWriter.get().await(this.getFile(from));
        DeferredWriter.get().await(this.getFile(to));

        return super.rename(from, to);
    }

    @Override
    public boolean delete(String name)
    {
        DeferredWriter.get().await(this.getFile(name));

        return super.delete(name);
    }

    @Override
    public boolean renameFolder(String from, String to)
    {
        DeferredWriter.get().awaitAll();

        return super.renameFolder(from, to);
    }

    @Override
    public boolean deleteFolder(String path)
    {
        DeferredWriter.get().awaitAll();

        return super.deleteFolder(path);
    }

    @Override
    public Collection<String> getKeys()
    {
        DeferredWriter.get().awaitAll();

        return super.getKeys();
    }

    public List<BackupPolicy.BackupEntry> listBackups(String id)
    {
        File file = this.getFile(id);
        File folder = BackupPolicy.getBackupFolder(file, id);

        return BackupPolicy.listBackups(folder, StringUtils.fileName(id), this.getExtension());
    }

    public MapType loadBackup(String id, String backupFileName)
    {
        File file = this.getFile(id);
        File folder = BackupPolicy.getBackupFolder(file, id);
        File backup = BackupPolicy.resolveSafeBackupFile(folder, StringUtils.fileName(id), this.getExtension(), backupFileName);

        if (backup == null)
        {
            return null;
        }

        try
        {
            return this.storage.load(backup);
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return null;
        }
    }

    public void createSafetyBackup(String id)
    {
        File file = this.getFile(id);

        if (file == null || !file.isFile())
        {
            return;
        }

        try
        {
            int maxBackups = BBSSettings.editorMaxBackups != null ? BBSSettings.editorMaxBackups.get() : BackupPolicy.DEFAULT_MAX_BACKUPS;

            BackupPolicy.createBackupIfDue(file, id, this.getExtension(), 0L, maxBackups, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The write itself: backup of what is on disk, then the storage's own (atomic) save. */
    private boolean write(String id, File file, MapType data)
    {
        try
        {
            if (this.backUps && file.exists())
            {
                long minIntervalMs = BackupPolicy.minIntervalMs(BBSSettings.editorMinutesBackup.get());
                int maxBackups = BBSSettings.editorMaxBackups != null ? BBSSettings.editorMaxBackups.get() : BackupPolicy.DEFAULT_MAX_BACKUPS;

                BackupPolicy.createBackupIfDue(file, id, this.getExtension(), minIntervalMs, maxBackups, false);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            this.storage.save(file, data);

            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return false;
    }
}
