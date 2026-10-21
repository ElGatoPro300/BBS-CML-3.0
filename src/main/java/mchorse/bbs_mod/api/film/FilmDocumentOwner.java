package mchorse.bbs_mod.api.film;

import mchorse.bbs_mod.data.types.MapType;

/** Exclusive manager capability. Closing checkpoints first and retains ownership on failure. */
public interface FilmDocumentOwner extends AutoCloseable
{
    String id();

    MapType snapshot();

    boolean checkpoint();

    @Override
    void close();
}
