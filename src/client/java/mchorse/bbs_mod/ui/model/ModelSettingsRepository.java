package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.model.ModelFolders;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.models.editor.NativeModelTemplate;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** The model folders of the assets folder: their settings are edited here, and models are made, renamed and removed here too. Geometry is edited elsewhere. */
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

    /** Makes the folder of a new model and its file: a root bone holding a cube, with the settings it starts from. */
    @Override
    public ModelSettings create(String id, MapType data)
    {
        File directory = ModelFolders.resolve(id);

        if (directory == null || directory.exists() || !directory.mkdirs())
        {
            throw new IllegalArgumentException("Model folder cannot be made: " + id);
        }

        try
        {
            DataToString.write(new File(directory, NativeModelTemplate.FILE_NAME), NativeModelTemplate.blank(), true);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }

        ModelSettings[] created = new ModelSettings[1];

        this.load(id, settings -> created[0] = settings);

        return created[0];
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
        List<String> keys = new ArrayList<>(BBSModClient.getModels().getAvailableKeys().stream().filter(id ->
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
        }).toList());

        keys.addAll(ModelFolders.emptyFolders(keys));
        keys.sort(String.CASE_INSENSITIVE_ORDER);
        callback.accept(keys);
    }

    @Override
    public File getFolder()
    {
        return new File(BBSMod.getAssetsFolder(), "models");
    }

    @Override
    public void rename(String id, String name)
    {
        ModelFolders.rename(id, name, false);
    }

    @Override
    public void delete(String id)
    {
        ModelFolders.deleteModel(id);
    }

    @Override
    public void addFolder(String path, Consumer<Boolean> callback)
    {
        callback.accept(ModelFolders.addFolder(path));
    }

    @Override
    public void renameFolder(String path, String name, Consumer<Boolean> callback)
    {
        callback.accept(ModelFolders.renameFolder(path, name));
    }

    @Override
    public void deleteFolder(String path, Consumer<Boolean> callback)
    {
        callback.accept(ModelFolders.deleteFolder(path));
    }
}
