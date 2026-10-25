package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.utils.repos.RepositoryOperation;

import java.util.UUID;

/** Server-authenticated repository mutation request. Rejection cannot be undone by another listener. */
public final class FilmRepositoryRequestEvent
{
    private final FilmManager manager;
    private final UUID actor;
    private final RepositoryOperation operation;
    private final String source;
    private final String destination;
    private boolean rejected;

    public FilmRepositoryRequestEvent(FilmManager manager, UUID actor, RepositoryOperation operation, String source, String destination)
    {
        this.manager = manager;
        this.actor = actor;
        this.operation = operation;
        this.source = source;
        this.destination = destination;
    }

    public FilmManager manager() { return this.manager; }
    public UUID actor() { return this.actor; }
    public RepositoryOperation operation() { return this.operation; }
    public String source() { return this.source; }
    public String destination() { return this.destination; }
    public boolean isRejected() { return this.rejected; }

    public void reject()
    {
        this.rejected = true;
    }
}
