package mchorse.bbs_mod.utils.manager.storage;

import mchorse.bbs_mod.data.storage.DataFileStorage;
import mchorse.bbs_mod.data.storage.DataGzipStorage;
import mchorse.bbs_mod.data.types.MapType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class CompressedDataStorage implements IDataStorage
{
    @Override
    public MapType load(File file) throws IOException
    {
        return (MapType) createStorage(file).read();
    }

    @Override
    public void save(File file, MapType data) throws IOException
    {
        /* Write beside the target and swap it in, so a concurrent reader (the integrated server
         * loading a film right after the editor closes) never sees a half-written file */
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");

        try
        {
            this.createStorage(temp).write(data);

            try
            {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (IOException e)
            {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        catch (IOException e)
        {
            Files.deleteIfExists(temp.toPath());

            throw e;
        }
    }

    private DataGzipStorage createStorage(File file)
    {
        return new DataGzipStorage(new DataFileStorage(file));
    }
}
