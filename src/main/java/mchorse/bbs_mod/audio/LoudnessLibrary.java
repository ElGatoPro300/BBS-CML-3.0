package mchorse.bbs_mod.audio;

import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/** Measures the sound files, each one once and apart from who asks: until a file is measured, it is silent. */
public final class LoudnessLibrary
{
    private final AssetProvider provider;
    private final Map<Link, CompletableFuture<Loudness>> files = new ConcurrentHashMap<>();
    /** Whether who asks has to wait for it, as in a recorded video, where nothing can be missing. */
    private volatile BooleanSupplier waits = () -> false;

    public LoudnessLibrary(AssetProvider provider)
    {
        this.provider = provider;
    }

    public void setWaits(BooleanSupplier waits)
    {
        this.waits = waits;
    }

    /** The loudness of a file, or null when it is still being measured. */
    public Loudness get(Link file)
    {
        CompletableFuture<Loudness> measured = this.files.computeIfAbsent(file, (link) -> CompletableFuture.supplyAsync(() -> this.measure(link)));

        return this.waits.getAsBoolean() ? measured.join() : measured.getNow(null);
    }

    private Loudness measure(Link file)
    {
        try
        {
            return Loudness.create(AudioReader.read(this.provider, file));
        }
        catch (Exception e)
        {
            /* A file that is missing or cannot be read is silent */
            return Loudness.create(null);
        }
    }

    /** The file has changed. */
    public void forget(Link file)
    {
        this.files.remove(file);
    }
}
