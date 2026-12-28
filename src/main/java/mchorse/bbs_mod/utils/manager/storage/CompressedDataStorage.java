package mchorse.bbs_mod.utils.manager.storage;

import mchorse.bbs_mod.collab.storage.FilmFileLock;
import mchorse.bbs_mod.data.storage.DataFileStorage;
import mchorse.bbs_mod.data.storage.DataGzipStorage;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.storage.AtomicFiles;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class CompressedDataStorage implements IDataStorage
{
    private static final int WRITE_ATTEMPTS = 3;

    @Override
    public MapType load(File file) throws IOException
    {
        synchronized (FilmFileLock.LOCK)
        {
            return (MapType) this.createStorage(file).read();
        }
    }

    @Override
    public void save(File file, MapType data) throws IOException
    {
        synchronized (FilmFileLock.LOCK)
        {
            /* Write beside the target and swap it in, so a concurrent reader (the integrated server
             * loading a film right after the editor closes) never sees a half-written file */
            File temp = new File(file.getParentFile(), file.getName() + ".tmp");
            IOException last = null;

            for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++)
            {
                try
                {
                    this.createStorage(temp).write(data);
                    AtomicFiles.sync(temp.toPath());

                    try
                    {
                        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    }
                    catch (IOException e)
                    {
                        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }

                    return;
                }
                catch (IOException e)
                {
                    Files.deleteIfExists(temp.toPath());
                    last = e;
                }

                try
                {
                    Thread.sleep(100L * (attempt + 1));
                }
                catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();

                    break;
                }
            }

            if (last != null)
            {
                throw last;
            }
        }
    }

    private DataGzipStorage createStorage(File file)
    {
        return new DataGzipStorage(new DataFileStorage(file));
    }
}
