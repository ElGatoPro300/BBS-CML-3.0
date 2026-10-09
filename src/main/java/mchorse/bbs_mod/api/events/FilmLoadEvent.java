package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.FilmManager;

import java.nio.file.Path;
import java.util.Objects;

/** Before a file-backed film is deserialized. Replacement IDs determine subsequent saves. */
public final class FilmLoadEvent
{
    public static final String LOADED_ID = "_bbs_loaded_id";
    private final FilmManager manager;
    private final Path source;
    private MapType data;
    private String id;
    private boolean rejected;
    private boolean replaced;

    public FilmLoadEvent(FilmManager manager, String id, Path source, MapType data)
    {
        this.manager = manager;
        this.id = id;
        this.source = source;
        this.data = data;
    }

    public FilmManager manager() { return this.manager; }
    public Path source() { return this.source; }
    public String id() { return this.id; }
    public MapType data() { return this.data.copy().asMap(); }
    public boolean isRejected() { return this.rejected; }
    public boolean isReplaced() { return this.replaced; }

    /** A handler must provide a valid distinct ID if it needs to preserve the source on save. */
    public void replace(String id, MapType data)
    {
        this.id = Objects.requireNonNull(id);
        this.data = Objects.requireNonNull(data).copy().asMap();
        this.replaced = true;
    }

    public void reject()
    {
        this.rejected = true;
    }
}
