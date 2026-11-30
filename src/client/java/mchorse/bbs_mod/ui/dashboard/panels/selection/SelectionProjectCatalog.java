package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.utils.repos.IRepository;

import net.minecraft.util.Util;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/** Coalesces home refreshes and keeps recursive asset scans off the UI thread. */
public final class SelectionProjectCatalog
{
    private boolean requested;
    private CompletableFuture<Map<String, ContentType>> pending;
    /** The names each repository holds, as of the last scan: the same name can be in two of them, and the map of owners keeps only the first. */
    private volatile Map<ContentType, Set<String>> byType = Map.of();

    /** @return whether the repository of a type held a project with this name when it was last scanned */
    public boolean holds(ContentType type, String name)
    {
        return this.byType.getOrDefault(type, Set.of()).contains(name);
    }

    /** Keeps the names of one repository that were asked for on their own, before the full scan was ready. */
    public void remember(ContentType type, Collection<String> names)
    {
        Map<ContentType, Set<String>> merged = new HashMap<>(this.byType);
        Set<String> own = new HashSet<>(merged.getOrDefault(type, Set.of()));

        own.addAll(names);
        merged.put(type, own);

        this.byType = merged;
    }

    public void request()
    {
        this.requested = true;
    }

    /** Called on the UI thread; consumers must defer widget changes until before rendering. */
    public void update(List<ContentType> types, Consumer<Map<String, ContentType>> consumer, Consumer<Throwable> failure)
    {
        if (this.pending != null)
        {
            if (!this.pending.isDone())
            {
                return;
            }

            CompletableFuture<Map<String, ContentType>> completed = this.pending;
            this.pending = null;

            try
            {
                Map<String, ContentType> owners = completed.join();

                /* A mutation during the scan needs a fresh snapshot, not stale names. */
                if (!this.requested)
                {
                    consumer.accept(owners);
                }
            }
            catch (CompletionException exception)
            {
                failure.accept(exception.getCause());
            }
        }

        if (!this.requested)
        {
            return;
        }

        this.requested = false;
        Map<ContentType, CompletableFuture<Collection<String>>> requests = new LinkedHashMap<>();

        for (ContentType type : types)
        {
            CompletableFuture<Collection<String>> result = new CompletableFuture<>();
            requests.put(type, result);

            try
            {
                /* Resolve repositories on the client: film routing reads the connection. */
                IRepository<?> repository = type.getRepository();
                Runnable read = () ->
                {
                    try
                    {
                        repository.requestKeys(names -> result.complete(List.copyOf(names)));
                    }
                    catch (Exception exception)
                    {
                        result.completeExceptionally(exception);
                    }
                };

                if (type == ContentType.MODELS || type == ContentType.AUDIOS)
                {
                    Util.getIoWorkerExecutor().execute(read);
                }
                else
                {
                    /* Remote film requests must still be dispatched by the client. */
                    read.run();
                }
            }
            catch (Exception exception)
            {
                result.completeExceptionally(exception);
            }
        }

        this.pending = CompletableFuture.allOf(requests.values().toArray(new CompletableFuture<?>[0])).thenApply(unused ->
        {
            Map<String, ContentType> owners = new HashMap<>();
            Map<ContentType, Set<String>> names = new HashMap<>();

            for (Map.Entry<ContentType, CompletableFuture<Collection<String>>> entry : requests.entrySet())
            {
                for (String name : entry.getValue().join())
                {
                    if (!name.endsWith("/"))
                    {
                        owners.putIfAbsent(name, entry.getKey());
                        names.computeIfAbsent(entry.getKey(), (key) -> new HashSet<>()).add(name);
                    }
                }
            }

            this.byType = names;

            return owners;
        });
    }
}
