package mchorse.bbs_mod.utils.repos;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.events.FilmLoadEvent;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.modifiers.CompatibleLimits;
import mchorse.bbs_mod.network.ClientNetwork;

import net.minecraft.client.MinecraftClient;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

public class FilmRepository implements IRepository<Film>
{
    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public Film create(String id, MapType data)
    {
        Film film = new Film();

        film.setId(data == null ? id : data.getString(FilmLoadEvent.LOADED_ID, id));

        if (data != null)
        {
            film.fromData(data);
        }

        return film;
    }

    @Override
    public void load(String id, Consumer<Film> callback)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean remote = CollabFilmClientNetwork.isConnected() && (client == null || client.getServer() == null);

        if (remote)
        {
            MapType cachedData = CollabFilmCache.getCachedFilmData(id);

            if (cachedData != null)
            {
                CollabFilmCache.beginCachedLoad(id);

                try
                {
                    callback.accept(this.create(id, cachedData));
                }
                finally
                {
                    CollabFilmCache.endCachedLoad();
                }

                return;
            }
        }

        ClientNetwork.sendManagerDataLoad(id, (data) ->
        {
            if (data.isMap())
            {
                if (remote)
                {
                    CollabFilmCache.putCachedFilmData(id, CollabFilmCache.getFilmBranch(id), data);
                }

                callback.accept(this.create(id, data.asMap()));
            }
            else
            {
                callback.accept(null);
            }
        });
    }

    /** The data that goes to the file: with the setting for it, also with what 3.0 can read. A film is saved even when that fails. */
    private MapType createSaved(String id, MapType data)
    {
        if (!BBSSettings.saveAsCompatible.get() || !CompatibleLimits.isNeeded(data))
        {
            return data;
        }

        try
        {
            Film film = this.create(id, data.copy().asMap());

            CompatibleLimits.write(film);

            return film.toData().asMap();
        }
        catch (RuntimeException e)
        {
            LOGGER.error("The limits of the film {} could not be written for older versions", id, e);

            return data;
        }
    }

    @Override
    public void save(String id, MapType data)
    {
        CollabFilmCache.putCachedFilmData(id, CollabFilmCache.getFilmBranch(id), data);

        MapType mapType = new MapType();

        mapType.putString("id", id);
        mapType.put("data", this.createSaved(id, data));

        ClientNetwork.sendManagerData(-1, RepositoryOperation.SAVE, mapType);
    }

    @Override
    public void save(String id, MapType data, Consumer<Boolean> callback)
    {
        CollabFilmCache.putCachedFilmData(id, CollabFilmCache.getFilmBranch(id), data);

        MapType mapType = new MapType();

        mapType.putString("id", id);
        mapType.put("data", this.createSaved(id, data));

        ClientNetwork.sendManagerData(RepositoryOperation.SAVE, mapType, (response) ->
        {
            if (callback != null)
            {
                callback.accept(response != null && response.isNumeric() && response.asNumeric().boolValue());
            }
        });
    }

    public void listBackups(String id, Consumer<List<BackupItem>> callback)
    {
        MapType mapType = new MapType();

        mapType.putString("id", id);

        ClientNetwork.sendManagerData(RepositoryOperation.LIST_BACKUPS, mapType, (response) ->
        {
            List<BackupItem> items = new ArrayList<>();

            if (response != null && response.isList())
            {
                for (BaseType entry : response.asList())
                {
                    if (entry != null && entry.isMap())
                    {
                        MapType map = entry.asMap();

                        items.add(new BackupItem(
                            map.getString("file"),
                            map.getLong("timestamp"),
                            map.getLong("size"),
                            false
                        ));
                    }
                }
            }

            if (callback != null)
            {
                callback.accept(items);
            }
        });
    }

    public void loadBackup(String id, String fileName, Consumer<Film> callback)
    {
        MapType mapType = new MapType();

        mapType.putString("id", id);
        mapType.putString("file", fileName);

        ClientNetwork.sendManagerData(RepositoryOperation.LOAD_BACKUP, mapType, (response) ->
        {
            if (callback != null)
            {
                callback.accept(response != null && response.isMap() ? this.create(id, response.asMap()) : null);
            }
        });
    }

    public record BackupItem(String fileName, long timestampMs, long sizeBytes, boolean local)
    {}

    @Override
    public void rename(String id, String name)
    {
        CollabFilmCache.evict(id);

        MapType mapType = new MapType();

        mapType.putString("from", id);
        mapType.putString("to", name);

        ClientNetwork.sendManagerData(-1, RepositoryOperation.RENAME, mapType);
    }

    @Override
    public void delete(String id)
    {
        CollabFilmCache.evict(id);

        MapType mapType = new MapType();

        mapType.putString("id", id);

        ClientNetwork.sendManagerData(-1, RepositoryOperation.DELETE, mapType);
    }

    @Override
    public void requestKeys(Consumer<Collection<String>> callback)
    {
        MapType mapType = new MapType();

        ClientNetwork.sendManagerData(RepositoryOperation.KEYS, mapType, (data) ->
        {
            if (!data.isList())
            {
                return;
            }

            List<String> list = new ArrayList<>();

            for (BaseType element : data.asList())
            {
                list.add(element.asString());
            }

            callback.accept(list);
        });
    }

    @Override
    public File getFolder()
    {
        return null;
    }

    @Override
    public void addFolder(String path, Consumer<Boolean> callback)
    {
        MapType mapType = new MapType();

        mapType.putString("folder", path);

        ClientNetwork.sendManagerData(RepositoryOperation.ADD_FOLDER, mapType, (data) ->
        {
            if (data.isNumeric())
            {
                callback.accept(data.asNumeric().boolValue());
            }
        });
    }

    @Override
    public void renameFolder(String path, String name, Consumer<Boolean> callback)
    {
        MapType mapType = new MapType();

        mapType.putString("from", path);
        mapType.putString("to", name);

        ClientNetwork.sendManagerData(RepositoryOperation.RENAME_FOLDER, mapType, (data) ->
        {
            if (data.isNumeric())
            {
                callback.accept(data.asNumeric().boolValue());
            }
        });
    }

    @Override
    public void deleteFolder(String path, Consumer<Boolean> callback)
    {
        MapType mapType = new MapType();

        mapType.putString("folder", path);

        ClientNetwork.sendManagerData(RepositoryOperation.DELETE_FOLDER, mapType, (data) ->
        {
            if (data.isNumeric())
            {
                callback.accept(data.asNumeric().boolValue());
            }
        });
    }
}
