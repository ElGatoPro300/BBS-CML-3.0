package mchorse.bbs_mod.ui.film.thumbnails;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.repos.IRepository;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import java.util.concurrent.CompletableFuture;

/** One visible repository entry; keeps no document or filesystem state after loading. */
public final class FilmThumbnailEntry
{
    private final IRepository<? extends ValueGroup> repository;
    private final String id;
    private boolean requested;
    private String encoded = "";

    public FilmThumbnailEntry(IRepository<? extends ValueGroup> repository, String id)
    {
        this.repository = repository;
        this.id = id;
    }

    public Texture get()
    {
        if (!this.requested)
        {
            this.requested = true;
            Runnable load = () -> this.repository.load(this.id, data ->
            {
                String image = data instanceof Film film ? film.thumbnail.get() : "";
                MinecraftClient.getInstance().execute(() -> this.encoded = image);
            });
            if (this.repository.getFolder() == null)
            {
                load.run();
            }
            else
            {
                CompletableFuture.runAsync(load, Util.getIoWorkerExecutor());
            }
        }
        return BBSModClient.getTextures().getFilmThumbnails().get(this.encoded);
    }
}
