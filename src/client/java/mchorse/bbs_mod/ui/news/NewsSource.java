package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.news.AboutManifest;
import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.news.NewsCatalog;
import mchorse.bbs_mod.news.PriorityAnnouncement;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Bounded HTTP and disk cache. Called exclusively on background workers. */
final class NewsSource
{
    private static final String BASE = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/News_Panel/news";
    private static final String PRIORITY = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/Priority_Panel/priority_announcement";
    private static final String ABOUT = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/About_Panel/about.json";
    private final Path folder;
    private final Path assets;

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

    Path image(String url) throws Exception
    {
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest(url.getBytes(StandardCharsets.UTF_8)));
        Path file = this.assets.resolve(hash + ".png");

        if (Files.isRegularFile(file))
        {
            return file;
        }

        byte[] bytes = download(url, 8 * 1024 * 1024);

        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes)))
        {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);

            if (!readers.hasNext())
            {
                throw new IOException("Unsupported news image");
            }

            ImageReader reader = readers.next();

            try
            {
                reader.setInput(input);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);

                if (!reader.getFormatName().equalsIgnoreCase("png") || pixels > 16_000_000L)
                {
                    throw new IOException("News image exceeds texture limits");
                }
            }
            finally
            {
                reader.dispose();
            }
        }

        write(file, bytes);

        return file;
    }
}
