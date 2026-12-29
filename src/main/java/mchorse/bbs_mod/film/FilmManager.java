package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.events.FilmLoadEvent;
import mchorse.bbs_mod.api.film.FilmDocumentOwner;
import mchorse.bbs_mod.collab.commits.FilmLoadContext;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.manager.BaseManager;
import mchorse.bbs_mod.utils.manager.DeferredWriter;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;

import net.minecraft.server.network.ServerPlayerEntity;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class FilmManager extends BaseManager<Film>
{
    private final FilmDocumentClaims documents;

    public FilmManager(Supplier<File> folder)
    {
        super(folder);

        this.backUps = true;
        this.storage = new CompressedDataStorage();
        this.documents = new FilmDocumentClaims(this::getFolder, this.storage);
    }

    public FilmDocumentOwner claimDocument(String id, Supplier<MapType> snapshot)
    {
        /* A claimed film checkpoints to the same file; a save still queued must not land after it */
        DeferredWriter.get().await(this.getFile(id));

        return this.documents.claim(id, snapshot);
    }

    @Override
    public boolean save(String id, MapType data)
    {
        ServerPlayerEntity branchPlayer = FilmLoadContext.get();

        if (branchPlayer != null)
        {
            String branch = CollabFilmBranchBridge.branchOf(id, branchPlayer.getUuid());

            if (!CollabFilmBranchBridge.isDefaultBranch(id, branch) && FilmLoadContext.beginBranchSave())
            {
                try
                {
                    synchronized (this.documents)
                    {
                        if (!this.documents.canWrite(id))
                        {
                            return false;
                        }
                    }

                    Film film = this.create(id, data);

                    return CollabFilmBranchBridge.save(id, branch, film);
                }
                finally
                {
                    FilmLoadContext.endBranchSave();
                }
            }
        }

        synchronized (this.documents)
        {
            return this.documents.canWrite(id) && super.save(id, data);
        }
    }

    @Override
    public boolean saveDeferred(String id, MapType data)
    {
        synchronized (this.documents)
        {
            return this.documents.canWrite(id) && super.saveDeferred(id, data);
        }
    }

    @Override
    public void saveDeferred(String id, MapType data, Consumer<Boolean> callback)
    {
        synchronized (this.documents)
        {
            if (this.documents.canWrite(id))
            {
                super.saveDeferred(id, data, callback);

                return;
            }
        }

        callback.accept(false);
    }

    @Override
    public boolean rename(String from, String to)
    {
        synchronized (this.documents)
        {
            return this.documents.canWrite(from) && this.documents.canWrite(to) && super.rename(from, to);
        }
    }

    @Override
    public boolean delete(String id)
    {
        synchronized (this.documents)
        {
            return this.documents.canWrite(id) && super.delete(id);
        }
    }

    @Override
    public boolean renameFolder(String from, String to)
    {
        synchronized (this.documents)
        {
            return this.documents.canChangeFolder(from) && this.documents.canChangeFolder(to) && super.renameFolder(from, to);
        }
    }

    @Override
    public boolean deleteFolder(String path)
    {
        synchronized (this.documents)
        {
            return this.documents.canChangeFolder(path) && super.deleteFolder(path);
        }
    }

    @Override
    public boolean addFolder(String path)
    {
        synchronized (this.documents)
        {
            return this.documents.canChangeFolder(path) && super.addFolder(path);
        }
    }

    @Override
    public Collection<String> getKeys()
    {
        Collection<String> keys = new HashSet<>(super.getKeys());

        keys.addAll(this.documents.ids());

        return keys;
    }

    @Override
    protected boolean isData(File file)
    {
        return super.isData(file) || file.getName().endsWith(".json");
    }

    @Override
    public boolean exists(String id)
    {
        return this.documents.isClaimed(id) || super.exists(id) || new File(this.getFolder(), id + ".json").isFile();
    }

    @Override
    public Film load(String id)
    {
        ServerPlayerEntity branchPlayer = FilmLoadContext.get();

        if (branchPlayer != null)
        {
            String branch = CollabFilmBranchBridge.branchOf(id, branchPlayer.getUuid());

            if (!CollabFilmBranchBridge.isDefaultBranch(id, branch) && FilmLoadContext.beginBranchLoad())
            {
                try
                {
                    Film working = CollabFilmBranchBridge.working(id, branch);

                    if (working != null)
                    {
                        return working;
                    }
                }
                finally
                {
                    FilmLoadContext.endBranchLoad();
                }
            }
        }

        DeferredWriter.get().await(this.getFile(id));

        try
        {
            MapType live = this.documents.snapshot(id);

            if (live != null)
            {
                return this.create(id, live);
            }

            Path root = this.getFolder().toPath().toRealPath();
            Path source = this.getFile(id).toPath().toAbsolutePath().normalize();
            boolean json = !Files.isRegularFile(source);

            if (json)
            {
                source = root.resolve(id + ".json").normalize();
            }

            if (!Files.isRegularFile(source))
            {
                return null;
            }

            source = source.toRealPath();
            if (!source.startsWith(root) || Files.size(source) > 67108864L) return null;
            MapType data = json ? DataParser.parse(Files.readString(source)).asMap() : this.storage.load(source.toFile());
            FilmLoadEvent event = new FilmLoadEvent(this, id, source, data);
            BBSMod.events.post(event);
            if (event.isRejected() || event.id().isBlank()) return null;
            Path destination = this.getFile(event.id()).toPath().toAbsolutePath().normalize();
            if (!destination.startsWith(root)) return null;
            return this.create(event.id(), event.data());
        }
        catch (Exception exception)
        {
            exception.printStackTrace();
            return null;
        }
    }

    @Override
    protected Film createData(String id, MapType mapType)
    {
        Film film = new Film();

        if (mapType != null)
        {
            film.fromData(mapType);
        }

        return film;
    }

    @Override
    protected String getExtension()
    {
        return ".dat";
    }
}
