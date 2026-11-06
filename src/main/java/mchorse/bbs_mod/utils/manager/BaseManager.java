package mchorse.bbs_mod.utils.manager;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.manager.storage.IDataStorage;
import mchorse.bbs_mod.utils.manager.storage.JSONLikeStorage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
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
        DeferredWriter.get().submit(this.getFile(id), data, (file, map) -> this.write(id, file, map));

        return true;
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

    /** The write itself: backup of what is on disk, then the storage's own (atomic) save. */
    private boolean write(String id, File file, MapType data)
    {
        try
        {
            if (this.backUps)
            {
                String path = file.getParentFile().getAbsolutePath();
                Date date = new Date();
                String backupFileName = new SimpleDateFormat("yyyy_MM_dd_HH").format(date);

                if (BBSSettings.editorMinutesBackup.get())
                {
                    String minutes = new SimpleDateFormat("mm").format(date);
                    int m = (int) Math.floor(Integer.parseInt(minutes) / 10F);

                    backupFileName += "_" + m + "0";
                }

                String filename = StringUtils.fileName(id);
                File backupFile = new File(path, "_" + filename + "/" + filename + "." + backupFileName + this.getExtension());

                backupFile.getParentFile().mkdirs();

                if (file.exists())
                {
                    Files.copy(file.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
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
