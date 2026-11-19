package mchorse.bbs_mod.utils.ffmpeg;

import mchorse.bbs_mod.utils.OS;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Pure-Java FFmpeg downloader, SHA-256 verifier, and archive extractor.
 */
public final class FFmpegInstaller
{
    public static final String DEFAULT_MANIFEST_URL = "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/FFmpeg/manifest.json";

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_MANIFEST_BYTES = 256 * 1024;
    private static final long MAX_DOWNLOAD_BYTES = 256L * 1024L * 1024L;
    private static final int BUFFER_SIZE = 32 * 1024;

    private static boolean isTrustedHost(URI uri, boolean allowCdnSubdomains)
    {
        if (!"https".equalsIgnoreCase(uri.getScheme()))
        {
            return false;
        }

        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);

        if ("raw.githubusercontent.com".equals(host) || "github.com".equals(host))
        {
            return true;
        }

        return allowCdnSubdomains && host.endsWith(".githubusercontent.com");
    }

    private static HttpURLConnection openConnection(String url, boolean allowCdnRedirects) throws IOException
    {
        String currentUrl = url;

        for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++)
        {
            URI uri = URI.create(currentUrl);

            if (!isTrustedHost(uri, allowCdnRedirects))
            {
                throw new IOException("Untrusted FFmpeg host: " + uri.getHost());
            }

            HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();

            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "BBS-CML/3.0");

            int status = connection.getResponseCode();

            if (status >= 300 && status < 400)
            {
                String location = connection.getHeaderField("Location");

                connection.disconnect();

                if (location == null || location.isBlank())
                {
                    throw new IOException("Redirect without Location header");
                }

                currentUrl = uri.resolve(location).toString();
                continue;
            }

            if (status != HttpURLConnection.HTTP_OK)
            {
                connection.disconnect();
                throw new IOException("HTTP " + status);
            }

            return connection;
        }

        throw new IOException("Too many HTTP redirects");
    }

    private static FFmpegManifest fetchManifest(String manifestUrl, AtomicBoolean cancelled) throws IOException
    {
        checkCancelled(cancelled);
        HttpURLConnection connection = openConnection(manifestUrl, false);

        try (InputStream input = connection.getInputStream())
        {
            long contentLength = connection.getContentLengthLong();

            if (contentLength > MAX_MANIFEST_BYTES)
            {
                throw new IOException("FFmpeg manifest exceeds size limit");
            }

            byte[] bytes = input.readNBytes(MAX_MANIFEST_BYTES + 1);

            if (bytes.length > MAX_MANIFEST_BYTES)
            {
                throw new IOException("FFmpeg manifest exceeds size limit");
            }

            checkCancelled(cancelled);

            return FFmpegManifest.parse(new String(bytes, StandardCharsets.UTF_8));
        }
        finally
        {
            connection.disconnect();
        }
    }

    private static String downloadAndHash(
        String url,
        long declaredSize,
        Path destination,
        ProgressListener listener,
        AtomicBoolean cancelled
    ) throws IOException
    {
        HttpURLConnection connection = openConnection(url, true);

        try
        {
            long contentLength = connection.getContentLengthLong();
            long totalBytes = contentLength > 0L ? contentLength : declaredSize;

            if (contentLength > MAX_DOWNLOAD_BYTES)
            {
                throw new IOException("FFmpeg package exceeds maximum allowed size");
            }

            MessageDigest digest = sha256Digest();
            byte[] buffer = new byte[BUFFER_SIZE];
            long transferred = 0L;

            try (InputStream input = connection.getInputStream();
                 OutputStream output = Files.newOutputStream(destination))
            {
                int read;

                while ((read = input.read(buffer)) != -1)
                {
                    checkCancelled(cancelled);
                    transferred += read;

                    if (transferred > MAX_DOWNLOAD_BYTES)
                    {
                        throw new IOException("FFmpeg package exceeds maximum allowed size");
                    }

                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                    notify(listener, Stage.DOWNLOADING, transferred, totalBytes);
                }
            }

            return HexFormat.of().formatHex(digest.digest());
        }
        finally
        {
            connection.disconnect();
        }
    }

    private static boolean isZipFile(String url, Path file) throws IOException
    {
        if (url.toLowerCase(Locale.ROOT).endsWith(".zip"))
        {
            return true;
        }

        byte[] magic = new byte[2];

        try (InputStream input = Files.newInputStream(file))
        {
            return input.read(magic) == 2 && magic[0] == 'P' && magic[1] == 'K';
        }
    }

    private static void extractBinaryFromZip(Path zipPath, String expectedEntry, Path outputTemp, AtomicBoolean cancelled) throws IOException
    {
        byte[] buffer = new byte[BUFFER_SIZE];

        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(zipPath)))
        {
            ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null)
            {
                checkCancelled(cancelled);

                if (entry.isDirectory())
                {
                    continue;
                }

                String name = entry.getName().replace('\\', '/');

                if (name.contains(".."))
                {
                    continue;
                }

                String baseName = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;

                if (baseName.equalsIgnoreCase(expectedEntry))
                {
                    long extracted = 0L;

                    try (OutputStream output = Files.newOutputStream(outputTemp))
                    {
                        int read;

                        while ((read = zip.read(buffer)) != -1)
                        {
                            checkCancelled(cancelled);
                            extracted += read;

                            if (extracted > MAX_DOWNLOAD_BYTES)
                            {
                                throw new IOException("Extracted FFmpeg binary exceeds size limit");
                            }

                            output.write(buffer, 0, read);
                        }
                    }

                    return;
                }
            }
        }

        throw new IOException("Missing " + expectedEntry + " inside FFmpeg archive");
    }

    private static MessageDigest sha256Digest() throws IOException
    {
        try
        {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException exception)
        {
            throw new IOException("SHA-256 is unavailable", exception);
        }
    }

    private static void checkCancelled(AtomicBoolean cancelled) throws CancelledException
    {
        if (cancelled != null && cancelled.get())
        {
            throw new CancelledException();
        }
    }

    private static void notify(ProgressListener listener, Stage stage, long transferred, long total)
    {
        if (listener != null)
        {
            listener.onProgress(stage, transferred, total);
        }
    }

    public static Path install(Path targetDir, ProgressListener listener, AtomicBoolean cancelled) throws IOException
    {
        return install(DEFAULT_MANIFEST_URL, targetDir, listener, cancelled);
    }

    public static Path install(String manifestUrl, Path targetDir, ProgressListener listener, AtomicBoolean cancelled) throws IOException
    {
        Files.createDirectories(targetDir);
        notify(listener, Stage.FETCHING_MANIFEST, 0L, -1L);

        FFmpegManifest manifest = fetchManifest(manifestUrl, cancelled);
        FFmpegManifest.PlatformEntry platform = manifest.resolveCurrentPlatform();

        if (platform == null)
        {
            throw new UnsupportedPlatformException(FFmpegManifest.currentPlatformKey());
        }

        Path downloadTemp = Files.createTempFile(targetDir, "ffmpeg-download-", ".tmp");
        Path binaryTemp = Files.createTempFile(targetDir, "ffmpeg-bin-", ".tmp");
        Path finalBinary = targetDir.resolve(platform.entry());

        try
        {
            notify(listener, Stage.DOWNLOADING, 0L, platform.size());
            String actualHash = downloadAndHash(platform.url(), platform.size(), downloadTemp, listener, cancelled);

            notify(listener, Stage.VERIFYING, 0L, 0L);

            if (!platform.sha256().equalsIgnoreCase(actualHash))
            {
                throw new IOException("FFmpeg SHA-256 verification failed");
            }

            checkCancelled(cancelled);

            if (isZipFile(platform.url(), downloadTemp))
            {
                notify(listener, Stage.EXTRACTING, 0L, 0L);
                extractBinaryFromZip(downloadTemp, platform.entry(), binaryTemp, cancelled);
            }
            else
            {
                Files.move(downloadTemp, binaryTemp, StandardCopyOption.REPLACE_EXISTING);
            }

            if (OS.CURRENT != OS.WINDOWS)
            {
                binaryTemp.toFile().setExecutable(true, false);
            }

            Files.move(binaryTemp, finalBinary, StandardCopyOption.REPLACE_EXISTING);
            notify(listener, Stage.DONE, 1L, 1L);

            return finalBinary;
        }
        finally
        {
            Files.deleteIfExists(downloadTemp);
            Files.deleteIfExists(binaryTemp);
        }
    }

    private FFmpegInstaller()
    {}

    public enum Stage
    {
        FETCHING_MANIFEST,
        DOWNLOADING,
        VERIFYING,
        EXTRACTING,
        DONE
    }

    @FunctionalInterface
    public interface ProgressListener
    {
        void onProgress(Stage stage, long transferredBytes, long totalBytes);
    }

    public static final class UnsupportedPlatformException extends IOException
    {
        public UnsupportedPlatformException(String platform)
        {
            super("Unsupported platform for automatic FFmpeg download: " + platform);
        }
    }

    public static final class CancelledException extends IOException
    {
        public CancelledException()
        {
            super("FFmpeg download cancelled");
        }
    }
}
