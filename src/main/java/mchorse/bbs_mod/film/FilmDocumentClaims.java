package mchorse.bbs_mod.film;

import mchorse.bbs_mod.api.film.FilmDocumentOwner;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.manager.storage.IDataStorage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/** Manager-local ownership and checkpoints. No global registry or caller-controlled bypass. */
final class FilmDocumentClaims
{
    private static final Logger LOGGER = LoggerFactory.getLogger(FilmDocumentClaims.class);
    private static final int MAX_CLAIMS = 128;

    private final Supplier<File> folder;
    private final IDataStorage storage;
    private final Map<Path, Owner> owners = new HashMap<>();

    FilmDocumentClaims(Supplier<File> folder, IDataStorage storage)
    {
        this.folder = folder;
        this.storage = storage;
    }

    synchronized FilmDocumentOwner claim(String id, Supplier<MapType> source)
    {
        Path path = this.resolve(id, false);

        Objects.requireNonNull(source);

        if (path == null || this.owners.keySet().stream().anyMatch(owned -> owned.startsWith(path) || path.startsWith(owned)) || this.owners.size() >= MAX_CLAIMS)
        {
            throw new IllegalStateException("Film document cannot be claimed");
        }

        Owner owner = new Owner(id, path, source);

        this.owners.put(path, owner);

        return owner;
    }

    synchronized boolean canWrite(String id)
    {
        Path path = this.resolve(id, false);

        return path != null && this.owners.keySet().stream().noneMatch(owned -> owned.startsWith(path) || path.startsWith(owned));
    }

    synchronized boolean canChangeFolder(String id)
    {
        Path folder = this.resolve(id, true);

        return folder != null && this.owners.keySet().stream().noneMatch(path -> path.startsWith(folder) || folder.startsWith(path));
    }

    synchronized boolean isClaimed(String id)
    {
        Path path = this.resolve(id, false);

        return path != null && this.owners.containsKey(path);
    }

    synchronized List<String> ids()
    {
        return this.owners.values().stream().filter(this::isActive).map(owner -> owner.id).toList();
    }

    synchronized MapType snapshot(String id)
    {
        Path path = this.resolve(id, false);
        Owner owner = path == null ? null : this.owners.get(path);

        return owner == null ? null : owner.snapshot();
    }

    private Path resolve(String id, boolean directory)
    {
        try
        {
            if (id == null || (!directory && id.isBlank()) || Path.of(id).isAbsolute())
            {
                return null;
            }

            Path root = this.folder.get().getCanonicalFile().toPath();
            Path path = new File(root.toFile(), directory ? id : id + ".dat").getCanonicalFile().toPath();

            return path.startsWith(root) && (directory || !path.equals(root)) ? path : null;
        }
        catch (IOException | RuntimeException failure)
        {
            return null;
        }
    }

    private boolean isActive(Owner owner)
    {
        return this.owners.get(owner.path) == owner && owner.path.equals(this.resolve(owner.id, false));
    }

    private boolean checkpoint(Owner owner)
    {
        if (!this.isActive(owner) || owner.writing)
        {
            return false;
        }

        Path temporary = null;

        owner.writing = true;

        try
        {
            MapType snapshot = owner.snapshot();

            if (!this.isActive(owner))
            {
                return false;
            }

            Files.createDirectories(owner.path.getParent());
            temporary = Files.createTempFile(owner.path.getParent(), ".bbs-checkpoint-", ".tmp");
            this.storage.save(temporary.toFile(), snapshot);

            try
            {
                Files.move(temporary, owner.path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            catch (AtomicMoveNotSupportedException failure)
            {
                LOGGER.warn("Filesystem cannot atomically checkpoint owned film {}", owner.id, failure);

                return false;
            }

            return true;
        }
        catch (IOException | RuntimeException failure)
        {
            LOGGER.error("Unable to checkpoint owned film {}", owner.id, failure);

            return false;
        }
        finally
        {
            owner.writing = false;

            if (temporary != null)
            {
                try
                {
                    Files.deleteIfExists(temporary);
                }
                catch (IOException failure)
                {
                    LOGGER.warn("Unable to remove checkpoint temporary file {}", temporary, failure);
                }
            }
        }
    }

    private final class Owner implements FilmDocumentOwner
    {
        private final String id;
        private final Path path;
        private final Supplier<MapType> source;
        private boolean writing;
        private boolean closed;

        private Owner(String id, Path path, Supplier<MapType> source)
        {
            this.id = id;
            this.path = path;
            this.source = source;
        }

        @Override
        public String id()
        {
            return this.id;
        }

        @Override
        public MapType snapshot()
        {
            synchronized (FilmDocumentClaims.this)
            {
                if (this.closed || !FilmDocumentClaims.this.isActive(this))
                {
                    throw new IllegalStateException("Film ownership is no longer active in this world");
                }

                return Objects.requireNonNull(this.source.get()).copy().asMap();
            }
        }

        @Override
        public boolean checkpoint()
        {
            synchronized (FilmDocumentClaims.this)
            {
                return FilmDocumentClaims.this.checkpoint(this);
            }
        }

        @Override
        public void close()
        {
            synchronized (FilmDocumentClaims.this)
            {
                if (this.closed)
                {
                    return;
                }

                if (!this.checkpoint())
                {
                    throw new IllegalStateException("Film checkpoint failed; ownership retained");
                }

                FilmDocumentClaims.this.owners.remove(this.path, this);
                this.closed = true;
            }
        }
    }
}
