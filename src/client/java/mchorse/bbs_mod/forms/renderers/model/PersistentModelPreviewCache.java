package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.FormAssetCollector;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.storage.AtomicFiles;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

/**
 * Persistent PNG cache for static form previews (models, saved user forms, and their body parts).
 * Keys incorporate recursive model, texture/MultiLink, and structure file revisions so any edit
 * invalidates only the affected form thumbnail. GL uploads stay on the client thread.
 */
public final class PersistentModelPreviewCache
{
    private static final int MAX_MEMORY_ENTRIES = 256;
    private static final int MAX_TEXTURE_BYTES = 48 * 1024 * 1024;
    private static final int MAX_IMAGE_EDGE = 320;
    private static final long MAX_IMAGE_BYTES = 16L * 1024L * 1024L;
    private static final int MAX_DISK_FILES = 2048;
    private static final long MAX_DISK_BYTES = 256L * 1024L * 1024L;
    private static final String FORMAT_VERSION = "form-preview-v3";
    private static final Logger LOGGER = LoggerFactory.getLogger(PersistentModelPreviewCache.class);

    public enum Status
    {
        PENDING, MISS, HIT, FAILED
    }

    public record Lookup(Status status, Texture texture)
    {}

    private static final class Entry
    {
        private Status status = Status.PENDING;
        private Texture texture;
    }

    private static final class FormSlotKey
    {
        private final Form form;
        private final int width;
        private final int height;

        private FormSlotKey(Form form, int width, int height)
        {
            this.form = form;
            this.width = width;
            this.height = height;
        }

        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof FormSlotKey other))
            {
                return false;
            }

            return this.form == other.form && this.width == other.width && this.height == other.height;
        }

        @Override
        public int hashCode()
        {
            int result = System.identityHashCode(this.form);

            result = 31 * result + this.width;
            result = 31 * result + this.height;

            return result;
        }
    }

    private record KeyEntry(BaseType data, String key)
    {}

    private final Map<String, Entry> entries = new LinkedHashMap<>(32, 0.75F, true);
    private final Map<FormSlotKey, KeyEntry> formKeys = new LinkedHashMap<>(64, 0.75F, true);
    private final Map<String, String> sourceRevisions = new LinkedHashMap<>();
    private final Map<String, String> resourceRevisions = new LinkedHashMap<>();
    private final Path folder = BBSMod.getLocalPath("model_previews").toPath();
    private long generation;
    private long textureBytes;

    public String key(Form form, BaseType data, int width, int height)
    {
        FormSlotKey slot = new FormSlotKey(form, width, height);
        KeyEntry cached = this.formKeys.get(slot);

        if (cached != null && cached.data().equals(data))
        {
            return cached.key();
        }

        FormAssetCollector.FormAssets assets = FormAssetCollector.collect(form);
        StringBuilder source = new StringBuilder(FORMAT_VERSION)
            .append('\n')
            .append(width).append('x').append(height)
            .append('\n')
            .append(DataToString.toString(data));

        List<String> modelIds = new ArrayList<>(assets.modelIds());
        modelIds.sort(String::compareTo);

        for (String modelId : modelIds)
        {
            String sourceRevision = this.sourceRevisions.computeIfAbsent(modelId, this::sourceRevision);

            source.append('\n').append("m:").append(modelId).append('=').append(sourceRevision);
        }

        List<Link> sourceLinks = new ArrayList<>(assets.sourceLinks());
        sourceLinks.sort(Comparator.comparing(Link::toString));

        for (Link link : sourceLinks)
        {
            this.appendResourceRevision(source, link);
        }

        List<String> structureIds = new ArrayList<>(assets.structureIds());
        structureIds.sort(String::compareTo);

        for (String structureId : structureIds)
        {
            this.appendStructureRevision(source, structureId);
        }

        String key = digest(source.toString());

        this.formKeys.put(slot, new KeyEntry(data, key));

        while (this.formKeys.size() > MAX_MEMORY_ENTRIES * 2)
        {
            this.formKeys.remove(this.formKeys.keySet().iterator().next());
        }

        return key;
    }

    public Lookup lookup(String key)
    {
        Entry entry = this.entries.get(key);

        if (entry == null)
        {
            entry = new Entry();
            this.entries.put(key, entry);
            this.load(key, entry, this.generation);
            this.trim();
        }

        return new Lookup(entry.status, entry.texture);
    }

    public void store(String key, int width, int height, byte[] rgba)
    {
        if (width < 1 || height < 1 || width > MAX_IMAGE_EDGE || height > MAX_IMAGE_EDGE || rgba.length != width * height * 4)
        {
            return;
        }

        byte[] copy = rgba.clone();
        Entry entry = this.entries.get(key);

        if (entry == null)
        {
            entry = new Entry();
            this.entries.put(key, entry);
        }

        if (entry.texture != null)
        {
            this.textureBytes -= (long) entry.texture.width * entry.texture.height * 4L;
            entry.texture.delete();
            entry.texture = null;
        }

        entry.status = Status.PENDING;
        Entry target = entry;
        long expectedGeneration = this.generation;
        CompletableFuture.supplyAsync(() -> this.write(key, width, height, copy), Util.ioPool()).thenAccept(written ->
        {
            if (written)
            {
                this.load(key, target, expectedGeneration);
            }
            else
            {
                Minecraft.getInstance().execute(() ->
                {
                    if (expectedGeneration == this.generation && this.entries.get(key) == target)
                    {
                        target.status = Status.FAILED;
                    }
                });
            }
        });

        this.trim();
    }

    public void clearMemory()
    {
        this.generation += 1L;

        for (Entry entry : this.entries.values())
        {
            if (entry.texture != null)
            {
                entry.texture.delete();
            }
        }

        this.entries.clear();
        this.formKeys.clear();
        this.sourceRevisions.clear();
        this.resourceRevisions.clear();
        this.textureBytes = 0L;
    }

    public int clearDisk()
    {
        this.clearMemory();

        if (!Files.isDirectory(this.folder))
        {
            return 0;
        }

        int removed = 0;

        try (Stream<Path> files = Files.list(this.folder))
        {
            List<Path> paths = files.toList();

            for (Path path : paths)
            {
                String name = path.getFileName().toString();

                if ((name.endsWith(".png") || name.endsWith(".png.bak")) && Files.deleteIfExists(path))
                {
                    removed += 1;
                }
            }
        }
        catch (IOException exception)
        {
            LOGGER.warn("Could not clear form preview cache directory", exception);
        }

        return removed;
    }

    private static String digest(String value)
    {
        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        }
        catch (NoSuchAlgorithmException exception)
        {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String sourceRevision(String modelId)
    {
        String version = FabricLoader.getInstance().getModContainer(BBSMod.MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        StringBuilder revision = new StringBuilder(version);

        try
        {
            Link folderLink = modelId.contains(":") ? Link.create(modelId) : Link.assets("models/" + modelId);
            List<Link> links = new ArrayList<>(BBSModClient.getModels().provider.getLinksFromPath(folderLink, true));
            links.sort(Comparator.comparing(Link::toString));

            for (Link link : links)
            {
                revision.append('\n').append(link);
                File file = BBSModClient.getModels().provider.getFile(link);

                if (file != null && file.isFile())
                {
                    revision.append(':').append(file.length()).append(':').append(file.lastModified());
                }
            }
        }
        catch (RuntimeException exception)
        {
            revision.append("\nsource-unavailable");
        }

        return digest(revision.toString());
    }

    private void appendResourceRevision(StringBuilder target, Link link)
    {
        if (link == null)
        {
            return;
        }

        String key = link.toString();
        String revision = this.resourceRevisions.computeIfAbsent(key, value ->
        {
            try
            {
                File file = BBSModClient.getModels().provider.getFile(link);

                return value + (file != null && file.isFile() ? ":" + file.length() + ":" + file.lastModified() : ":" + FORMAT_VERSION);
            }
            catch (RuntimeException exception)
            {
                return value + ":resource-unavailable";
            }
        });

        target.append('\n').append(revision);
    }

    private void appendStructureRevision(StringBuilder target, String structureId)
    {
        String key = "s:" + structureId;
        String revision = this.resourceRevisions.computeIfAbsent(key, value ->
        {
            try
            {
                Link link = structureId.contains(":") ? Link.create(structureId) : Link.assets("structures/" + structureId);
                File file = BBSModClient.getModels().provider.getFile(link);

                return value + (file != null && file.isFile() ? ":" + file.length() + ":" + file.lastModified() : ":" + FORMAT_VERSION);
            }
            catch (RuntimeException exception)
            {
                return value + ":structure-unavailable";
            }
        });

        target.append('\n').append(revision);
    }

    private void load(String key, Entry entry, long expectedGeneration)
    {
        CompletableFuture.supplyAsync(() -> this.read(key), Util.ioPool()).thenAccept(image -> Minecraft.getInstance().execute(() ->
        {
            if (expectedGeneration != this.generation || this.entries.get(key) != entry)
            {
                return;
            }

            if (image == null)
            {
                entry.status = Status.MISS;
                return;
            }

            entry.texture = this.upload(image);
            entry.status = Status.HIT;
            this.textureBytes += (long) image.width() * image.height() * 4L;
            this.trim();
        }));
    }

    private FilmThumbnailImage read(String key)
    {
        Path path = this.path(key);

        try
        {
            if (!Files.isRegularFile(path) || Files.size(path) > MAX_IMAGE_BYTES)
            {
                return null;
            }

            BufferedImage image = ImageIO.read(path.toFile());

            if (image == null || image.getWidth() < 1 || image.getHeight() < 1
                || image.getWidth() > MAX_IMAGE_EDGE || image.getHeight() > MAX_IMAGE_EDGE)
            {
                return null;
            }

            byte[] rgba = new byte[image.getWidth() * image.getHeight() * 4];

            for (int y = 0; y < image.getHeight(); y++)
            {
                for (int x = 0; x < image.getWidth(); x++)
                {
                    int color = image.getRGB(x, y);
                    int index = ((image.getHeight() - y - 1) * image.getWidth() + x) * 4;

                    rgba[index] = (byte) (color >> 16);
                    rgba[index + 1] = (byte) (color >> 8);
                    rgba[index + 2] = (byte) color;
                    rgba[index + 3] = (byte) (color >> 24);
                }
            }

            return new FilmThumbnailImage(image.getWidth(), image.getHeight(), rgba);
        }
        catch (IOException | RuntimeException exception)
        {
            return null;
        }
    }

    private boolean write(String key, int width, int height, byte[] rgba)
    {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                int index = ((height - y - 1) * width + x) * 4;
                int color = (rgba[index + 3] & 255) << 24 | (rgba[index] & 255) << 16 | (rgba[index + 1] & 255) << 8 | rgba[index + 2] & 255;

                image.setRGB(x, y, color);
            }
        }

        try (ByteArrayOutputStream output = new ByteArrayOutputStream())
        {
            if (ImageIO.write(image, "png", output))
            {
                AtomicFiles.replace(this.path(key), output.toByteArray());
                Files.deleteIfExists(this.path(key).resolveSibling(key + ".png.bak"));
                this.prune();
                return true;
            }
        }
        catch (IOException exception)
        {
            LOGGER.warn("Could not save form preview cache entry", exception);
        }

        return false;
    }

    private Texture upload(FilmThumbnailImage image)
    {
        ByteBuffer buffer = MemoryUtil.memAlloc(image.rgba().length);

        buffer.put(image.rgba()).flip();

        Pixels pixels = new Pixels(buffer, image.width(), image.height(), 4);
        boolean openGl = GlState.isOpenGl();
        int alignment = openGl ? GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT) : 4;

        try (RenderPassState state = new RenderPassState())
        {
            Texture texture = new Texture();

            texture.setFilter(GL11.GL_LINEAR);
            texture.uploadTexture(pixels);
            texture.unbind();

            return texture;
        }
        finally
        {
            if (openGl)
            {
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
            }
        }
    }

    private void trim()
    {
        while (this.entries.size() > MAX_MEMORY_ENTRIES || this.textureBytes > MAX_TEXTURE_BYTES)
        {
            String oldest = this.entries.keySet().iterator().next();
            Entry removed = this.entries.remove(oldest);

            if (removed.texture != null)
            {
                this.textureBytes -= (long) removed.texture.width * removed.texture.height * 4L;
                removed.texture.delete();
            }
        }
    }

    private void prune()
    {
        try (Stream<Path> files = Files.list(this.folder))
        {
            List<Path> paths = files.filter(path -> path.getFileName().toString().endsWith(".png"))
                .sorted(Comparator.comparingLong(this::lastModified)).toList();
            long bytes = 0L;

            for (Path path : paths)
            {
                bytes += Files.size(path);
            }

            int index = 0;

            while (paths.size() - index > MAX_DISK_FILES || bytes > MAX_DISK_BYTES)
            {
                Path oldest = paths.get(index++);

                bytes -= Files.size(oldest);
                Files.deleteIfExists(oldest);
            }
        }
        catch (IOException exception)
        {
            LOGGER.warn("Could not prune form preview cache", exception);
        }
    }

    private long lastModified(Path path)
    {
        try
        {
            return Files.getLastModifiedTime(path).toMillis();
        }
        catch (IOException exception)
        {
            return 0L;
        }
    }

    private Path path(String key)
    {
        return this.folder.resolve(key + ".png");
    }

    private record FilmThumbnailImage(int width, int height, byte[] rgba)
    {}
}
