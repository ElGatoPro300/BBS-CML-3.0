package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.news.AboutManifest;
import mchorse.bbs_mod.news.AddonCatalogManifest;
import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.news.NewsCatalog;
import mchorse.bbs_mod.news.PriorityAnnouncement;

import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

/** Bounded HTTP and disk cache. Called exclusively on background workers. */
final class NewsSource
{
    private static final String BASE = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/News_Panel/news";
    private static final String PRIORITY = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/Priority_Panel/priority_announcement";
    private static final String ABOUT = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/About_Panel/about.json";
    private static final String ADDONS = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/Addons_Panel/addons";
    private static final byte[] PNG_MAGIC = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };
    private final Path folder;
    private final Path assets;

    public record ImageFetch(Path file, boolean downloaded)
    {}

    private static byte[] download(String url, int limit) throws IOException
    {
        URI uri = URI.create(url);

        if (!"https".equalsIgnoreCase(uri.getScheme()) || !"raw.githubusercontent.com".equalsIgnoreCase(uri.getHost()))
        {
            throw new IOException("Unsupported news source");
        }

        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", "BBS-CML/3.0");

        try
        {
            if (connection.getResponseCode() != 200 || connection.getContentLengthLong() > limit)
            {
                throw new IOException("News HTTP status " + connection.getResponseCode());
            }

            try (InputStream input = connection.getInputStream())
            {
                byte[] bytes = input.readNBytes(limit + 1);

                if (bytes.length > limit)
                {
                    throw new IOException("News response exceeds byte limit");
                }

                return bytes;
            }
        }
        finally
        {
            connection.disconnect();
        }
    }

    private static void write(Path file, byte[] bytes) throws IOException
    {
        if (Files.isRegularFile(file) && Files.size(file) == bytes.length
            && Arrays.equals(Files.readAllBytes(file), bytes))
        {
            return;
        }

        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "news-", ".tmp");

        try
        {
            Files.write(temporary, bytes);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    NewsSource(Path folder, Path assets)
    {
        this.folder = folder;
        this.assets = assets;
    }

    /** Read old metadata without writing into the watched asset tree again. */
    private Path cached(String name)
    {
        Path local = this.folder.resolve(name);

        return Files.isRegularFile(local) ? local : this.assets.resolve(name);
    }

    List<NewsArticle> read(String language, boolean online) throws IOException
    {
        String suffix = language.isEmpty() ? "" : "." + language;
        Path cache = this.folder.resolve("feed" + suffix + ".json");

        if (online)
        {
            byte[] bytes = download(BASE + suffix + ".json", 2 * 1024 * 1024);
            List<NewsArticle> entries = NewsCatalog.parse(new String(bytes, StandardCharsets.UTF_8));

            write(cache, bytes);

            return entries;
        }

        cache = this.cached(cache.getFileName().toString());

        return Files.isRegularFile(cache) && Files.size(cache) <= 2 * 1024 * 1024
            ? NewsCatalog.parse(Files.readString(cache)) : List.of();
    }

    PriorityAnnouncement readPriority(String language, boolean online) throws IOException
    {
        String suffix = language.isEmpty() ? "" : "." + language;
        Path cache = this.folder.resolve("priority" + suffix + ".json");

        if (online)
        {
            byte[] bytes = download(PRIORITY + suffix + ".json", 256 * 1024);
            PriorityAnnouncement announcement = PriorityAnnouncement.parse(new String(bytes, StandardCharsets.UTF_8));
            write(cache, bytes);

            return announcement;
        }

        cache = this.cached(cache.getFileName().toString());

        return Files.isRegularFile(cache) && Files.size(cache) <= 256 * 1024
            ? PriorityAnnouncement.parse(Files.readString(cache)) : null;
    }

    AboutManifest readAbout(boolean online) throws IOException
    {
        Path cache = this.folder.resolve("about.json");

        if (online)
        {
            byte[] bytes = download(ABOUT, 512 * 1024);
            AboutManifest manifest = AboutManifest.parse(new String(bytes, StandardCharsets.UTF_8));
            write(cache, bytes);

            return manifest;
        }

        cache = this.cached(cache.getFileName().toString());

        return Files.isRegularFile(cache) && Files.size(cache) <= 512 * 1024
            ? AboutManifest.parse(Files.readString(cache)) : null;
    }

    AddonCatalogManifest readAddons(String language, boolean online) throws IOException
    {
        String suffix = language == null || language.isEmpty() ? "" : "." + language;
        Path cache = this.folder.resolve("addons" + suffix + ".json");

        if (online)
        {
            byte[] bytes = download(ADDONS + suffix + ".json", 512 * 1024);
            AddonCatalogManifest manifest = AddonCatalogManifest.parse(new String(bytes, StandardCharsets.UTF_8));
            write(cache, bytes);

            return manifest;
        }

        cache = this.cached(cache.getFileName().toString());

        return Files.isRegularFile(cache) && Files.size(cache) <= 512 * 1024
            ? AddonCatalogManifest.parse(Files.readString(cache)) : null;
    }

    Path image(String url) throws Exception
    {
        return this.fetchImage(url, this.assets).file();
    }

    ImageFetch fetchImage(String url, Path targetFolder) throws Exception
    {
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest(url.getBytes(StandardCharsets.UTF_8)));
        Path file = targetFolder.resolve(hash + ".png");

        if (Files.isRegularFile(file))
        {
            return new ImageFetch(file, false);
        }

        byte[] bytes = download(url, 8 * 1024 * 1024);

        validatePngBounds(bytes);
        write(file, bytes);

        return new ImageFetch(file, true);
    }

    private static void validatePngBounds(byte[] bytes) throws IOException
    {
        if (bytes.length < PNG_MAGIC.length)
        {
            throw new IOException("Unsupported news image");
        }

        for (int i = 0; i < PNG_MAGIC.length; i++)
        {
            if (bytes[i] != PNG_MAGIC[i])
            {
                throw new IOException("Unsupported news image");
            }
        }

        ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            buffer.put(bytes).flip();
            IntBuffer width = stack.mallocInt(1);
            IntBuffer height = stack.mallocInt(1);
            IntBuffer channels = stack.mallocInt(1);

            if (!STBImage.stbi_info_from_memory(buffer, width, height, channels))
            {
                throw new IOException("Unsupported news image");
            }

            long pixels = (long) width.get(0) * height.get(0);

            if (pixels <= 0L || pixels > 16_000_000L)
            {
                throw new IOException("News image exceeds texture limits");
            }
        }
        finally
        {
            MemoryUtil.memFree(buffer);
        }
    }
}
