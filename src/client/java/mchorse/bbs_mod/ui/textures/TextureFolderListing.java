package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import net.minecraft.util.Util;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Folder tree expansion uses cached asynchronous listings rather than render-time disk IO. */
public final class TextureFolderListing
{
    private final Map<Link, CompletableFuture<List<Link>>> pending = new LinkedHashMap<>();
    private final Map<Link, List<Link>> folders = new LinkedHashMap<>();

    public List<Link> children(Link folder)
    {
        if (!this.folders.containsKey(folder) && !this.pending.containsKey(folder) && this.pending.size() < 8)
        {
            this.pending.put(folder, CompletableFuture.supplyAsync(() -> BBSMod.getProvider().getLinksFromPath(folder, false).stream()
                .filter(link -> link.path.endsWith("/"))
                .sorted((a, b) -> NaturalOrderComparator.compare(true, a.path, b.path)).toList(), Util.getIoWorkerExecutor()));
        }

        return this.folders.getOrDefault(folder, List.of());
    }

    public boolean hasChildren(Link folder)
    {
        return !this.children(folder).isEmpty() || !this.folders.containsKey(folder);
    }

    public boolean poll()
    {
        boolean changed = false;
        Iterator<Map.Entry<Link, CompletableFuture<List<Link>>>> iterator = this.pending.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<Link, CompletableFuture<List<Link>>> entry = iterator.next();

            if (entry.getValue().isDone())
            {
                try
                {
                    this.folders.put(entry.getKey(), entry.getValue().join());
                }
                catch (Exception exception)
                {
                    this.folders.put(entry.getKey(), List.of());
                }

                iterator.remove();
                changed = true;
            }
        }

        return changed;
    }

    public void clear()
    {
        this.pending.clear();
        this.folders.clear();
    }
}
