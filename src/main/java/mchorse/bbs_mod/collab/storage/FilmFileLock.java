package mchorse.bbs_mod.collab.storage;

/**
 * Shared monitor for serialized reads and writes of compressed film data files.
 *
 * <p>Prevents overlapping Netty/server thread writes from truncating gzip streams or triggering
 * concurrent file-handle contention on Windows.</p>
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmFileLock
{
    public static final Object LOCK = new Object();

    private FilmFileLock()
    {}
}
