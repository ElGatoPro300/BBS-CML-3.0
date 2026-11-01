package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.ImageFormats;

import net.minecraft.util.Util;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Cancellable listing and metadata work. Only immutable results cross back to the UI. */
public final class TextureBrowserListing
{
    private CompletableFuture<Result> pending;
    private volatile int generation;
    private Map<Link, Metadata> metadata = Map.of();

    public static Metadata readMetadata(Link link, boolean dimensions)
    {
        File file = TextureFiles.file(link);
        long size = file != null && file.isFile() ? file.length() : 0L;
        long modified = file != null ? file.lastModified() : 0L;
        int width = 0;
        int height = 0;

        if (dimensions && ImageFormats.isImage(link.path))
        {
            try (InputStream stream = BBSMod.getProvider().getAsset(link);
                 ImageInputStream image = ImageIO.createImageInputStream(stream))
            {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(image);

                if (readers.hasNext())
                {
                    ImageReader reader = readers.next();

                    try
                    {
                        reader.setInput(image);
                        width = reader.getWidth(0);
                        height = reader.getHeight(0);
                    }
                    finally
                    {
                        reader.dispose();
                    }
                }
            }
            catch (Exception exception)
            {}
        }

        return new Metadata(size, modified, width, height);
    }

    public static boolean matches(TextureEntry entry, Metadata metadata, String query)
    {
        for (String token : query.toLowerCase(Locale.ROOT).trim().split("\\s+"))
        {
            if (token.startsWith("ext:"))
            {
                String extension = token.substring(4).replaceFirst("^\\.", "");

                if (entry.folder() || !entry.name().toLowerCase(Locale.ROOT).endsWith("." + extension))
                {
                    return false;
                }
            }
            else if (token.startsWith("dim:"))
            {
                if (!(metadata.width + "x" + metadata.height).equals(token.substring(4)))
                {
                    return false;
                }
            }
            else if (!entry.caption().toLowerCase(Locale.ROOT).contains(token))
            {
                return false;
            }
        }

        return true;
    }

    public void request(Link path, String query, boolean recursive, TextureSort sort, boolean descending)
    {
        int ticket = ++this.generation;
        List<String> sources = List.copyOf(BBSMod.getProvider().getSourceKeys());
        this.pending = CompletableFuture.supplyAsync(() ->
        {
            List<TextureEntry> entries = new ArrayList<>();
            Map<Link, Metadata> details = new HashMap<>();

            if (path.source.isEmpty())
            {
                for (String source : sources)
                {
                    entries.add(TextureEntry.source(source));
                }
            }
            else
            {
                ArrayDeque<Link> folders = new ArrayDeque<>();
                Set<Link> visited = new HashSet<>();
                folders.add(path);

                while (!folders.isEmpty() && this.generation == ticket)
                {
                    Link folder = folders.removeFirst();

                    if (!visited.add(folder))
                    {
                        continue;
                    }

                    for (Link link : BBSMod.getProvider().getLinksFromPath(folder, false))
                    {
                        if (this.generation != ticket)
                        {
                            return new Result(List.of(), Map.of());
                        }

                        TextureEntry entry = TextureEntry.of(link);

                        if (entry.folder())
                        {
                            File file = TextureFiles.file(link);

                            if (recursive && (file == null || !Files.isSymbolicLink(file.toPath())))
                            {
                                folders.add(link);
                            }
                        }

                        if (entry.folder() || TextureFiles.isTexture(link))
                        {
                            if (recursive && !folder.equals(path))
                            {
                                entry = entry.withCaption(link.path.substring(path.path.length()));
                            }

                            details.put(link, readMetadata(link, !entry.folder()));
                            entries.add(entry);
                        }
                    }
                }
            }

            entries.removeIf(entry -> !matches(entry, details.getOrDefault(entry.link(), Metadata.EMPTY), query));
            Comparator<TextureEntry> comparator = (a, b) ->
            {
                if (a.folder() != b.folder())
                {
                    return a.folder() ? -1 : 1;
                }

                return (descending ? -1 : 1) * sort.compare(a, b, details);
            };
            entries.sort(comparator);
            return new Result(List.copyOf(entries), Map.copyOf(details));
        }, Util.getIoWorkerExecutor());
    }

    public boolean isLoading()
    {
        return this.pending != null;
    }

    public Result poll()
    {
        if (this.pending == null || !this.pending.isDone())
        {
            return null;
        }

        CompletableFuture<Result> completed = this.pending;
        this.pending = null;
        Result result = completed.join();
        this.metadata = result.metadata;
        return result;
    }

    public Metadata metadata(Link link)
    {
        return this.metadata.getOrDefault(link, Metadata.EMPTY);
    }

    public void cancel()
    {
        this.generation++;
        this.pending = null;
    }

    public record Metadata(long size, long modified, int width, int height)
    {
        public static final Metadata EMPTY = new Metadata(0L, 0L, 0, 0);
    }

    public record Result(List<TextureEntry> entries, Map<Link, Metadata> metadata)
    {}
}
