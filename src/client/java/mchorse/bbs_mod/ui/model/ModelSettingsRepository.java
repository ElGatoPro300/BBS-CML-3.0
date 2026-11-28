package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.function.Consumer;

/** Edits existing, writable model folders. Geometry and model identities are never mutated here. */
public class ModelSettingsRepository implements IRepository<ModelSettings>
{
    private File config(String id)
    {
        Link folder = id.contains(":") ? Link.create(id) : Link.assets("models/" + id);
        File directory = BBSMod.getProvider().getFile(folder);
        if (directory == null)
        {
            throw new IllegalArgumentException("Model folder is not writable: " + id);
        }
        return new File(directory, "config.json");
    }

    @Override
    public ModelSettings create(String id, MapType data)
    {
        throw new UnsupportedOperationException("Models must be imported before editing settings");
    }

    @Override
    public void load(String id, Consumer<ModelSettings> callback)
    {
        ModelSettings settings = new ModelSettings(id);
        boolean fromMod = !this.config(id).exists();

        /* With no file of the folder the config read is the one of the mod: it is the base a file that inherits would have */
        settings.setOwnIsBase(fromMod);
        settings.setBase(fromMod ? BBSModClient.getModels().readConfig(id) : BBSModClient.getModels().readBaseConfig(id));
        settings.fromData(BBSModClient.getModels().readOwnConfig(id));
        callback.accept(settings);
    }

    @Override
    public void save(String id, MapType data)
    {
        try
        {
            /* Reuse the library's locks, atomic replacement and document history. */
            DataToString.write(this.config(id), data, true);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void requestKeys(Consumer<Collection<String>> callback)
    {
        callback.accept(BBSModClient.getModels().getAvailableKeys().stream().filter(id ->
        {
            try
            {
                this.config(id);
                return true;
            }
            catch (IllegalArgumentException e)
            {
                return false;
            }
        }).sorted(String.CASE_INSENSITIVE_ORDER).toList());
    }

    @Override
    public File getFolder()
    {
        return new File(BBSMod.getAssetsFolder(), "models");
    }

    @Override
    public void rename(String id, String name)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(String id)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public void addFolder(String path, Consumer<Boolean> callback)
    {
        callback.accept(false);
    }

    @Override
    public void renameFolder(String path, String name, Consumer<Boolean> callback)
    {
        callback.accept(false);
    }

    @Override
    public void deleteFolder(String path, Consumer<Boolean> callback)
    {
        callback.accept(false);
    }
}
