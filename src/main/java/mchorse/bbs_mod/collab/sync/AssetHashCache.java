package mchorse.bbs_mod.collab.sync;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared thread-safe SHA-1 digest helper and {@code (mtime, size) -> sha1} cache
 * with optional text persistence outside the assets tree.
 */
public final class AssetHashCache
{
    public static final int MAX_CACHED_ENTRIES = 250_000;
    private static final int PERSIST_LOAD_CAP = 200_000;
    private static final int IO_BUFFER_BYTES = 65_536;

    private final ConcurrentHashMap<String, Entry> cache = new ConcurrentHashMap<>();
    private final Object hashLock = new Object();
    private final Object persistLock = new Object();

    private File persistFile;
    private volatile boolean loaded;
    private volatile boolean dirty;

    public static String sha1OfFile(Path path) throws IOException
    {
        try
        {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[IO_BUFFER_BYTES];

            try (InputStream in = Files.newInputStream(path))
            {
                int read;

                while ((read = in.read(buffer)) != -1)
                {
                    md.update(buffer, 0, read);
                }
            }

            return toHex(md.digest());
        }
        catch (IOException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new IOException("SHA-1 calculation failed for " + path, e);
        }
    }

    public static String toHex(byte[] digest)
    {
        StringBuilder sb = new StringBuilder(digest.length * 2);

        for (byte b : digest)
        {
            int val = b & 0xFF;

            if (val < 16)
            {
                sb.append('0');
            }

            sb.append(Integer.toHexString(val));
        }

        return sb.toString();
    }

    public void setPersistFile(File file)
    {
        synchronized (this.persistLock)
        {
            this.persistFile = file;
            this.loaded = false;
            this.dirty = false;
            this.cache.clear();
        }
    }

    public void clear()
    {
        synchronized (this.persistLock)
        {
            this.cache.clear();
            this.loaded = false;
            this.dirty = false;
        }
    }

    public String getSha1(Path path) throws IOException
    {
        this.ensureLoaded();

        long mtime = Files.getLastModifiedTime(path).toMillis();
        long size = Files.size(path);
        String key = path.toString();
        Entry hit = this.cache.get(key);

        if (hit != null && hit.mtime == mtime && hit.size == size)
        {
            return hit.sha1;
        }

        synchronized (this.hashLock)
        {
            Entry again = this.cache.get(key);

            if (again != null && again.mtime == mtime && again.size == size)
            {
                return again.sha1;
            }

            String sha1 = sha1OfFile(path);

            this.putEntry(key, new Entry(mtime, size, sha1));
            this.dirty = true;

            return sha1;
        }
    }

    public void putKnown(Path path, String sha1)
    {
        if (path == null || sha1 == null || sha1.isEmpty())
        {
            return;
        }

        try
        {
            long mtime = Files.getLastModifiedTime(path).toMillis();
            long size = Files.size(path);

            this.putEntry(path.toString(), new Entry(mtime, size, sha1));
            this.dirty = true;
        }
        catch (Exception ignored)
        {}
    }

    public void saveIfDirty()
    {
        if (!this.dirty || this.persistFile == null)
        {
            return;
        }

        synchronized (this.persistLock)
        {
            if (!this.dirty || this.persistFile == null)
            {
                return;
            }

            this.dirty = false;

            try
            {
                StringBuilder builder = new StringBuilder(this.cache.size() * 80);

                builder.append("# bbs collab local sha1 cache: sha1\\tsize\\tmtime\\tpath\n");

                for (Map.Entry<String, Entry> item : this.cache.entrySet())
                {
                    Entry value = item.getValue();

                    builder.append(value.sha1).append('\t')
                        .append(value.size).append('\t')
                        .append(value.mtime).append('\t')
                        .append(item.getKey()).append('\n');
                }

                Path target = this.persistFile.toPath();

                if (target.getParent() != null)
                {
                    Files.createDirectories(target.getParent());
                }

                Path tmp = target.resolveSibling(target.getFileName() + ".tmp");

                Files.write(tmp, builder.toString().getBytes(StandardCharsets.UTF_8));
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            catch (Exception ignored)
            {}
        }
    }

    private void putEntry(String key, Entry entry)
    {
        if (this.cache.size() >= MAX_CACHED_ENTRIES && !this.cache.containsKey(key))
        {
            this.cache.clear();
        }

        this.cache.put(key, entry);
    }

    private void ensureLoaded()
    {
        if (this.loaded)
        {
            return;
        }

        synchronized (this.persistLock)
        {
            if (this.loaded)
            {
                return;
            }

            this.loaded = true;

            if (this.persistFile == null || !this.persistFile.isFile())
            {
                return;
            }

            try
            {
                int count = 0;

                for (String line : Files.readAllLines(this.persistFile.toPath(), StandardCharsets.UTF_8))
                {
                    if (line.isEmpty() || line.charAt(0) == '#')
                    {
                        continue;
                    }

                    String[] parts = line.split("\t", 4);

                    if (parts.length != 4)
                    {
                        continue;
                    }

                    this.cache.put(parts[3], new Entry(Long.parseLong(parts[2]), Long.parseLong(parts[1]), parts[0]));

                    if (++count >= PERSIST_LOAD_CAP)
                    {
                        break;
                    }
                }
            }
            catch (Exception ignored)
            {}
        }
    }

    private static final class Entry
    {
        final long mtime;
        final long size;
        final String sha1;

        Entry(long mtime, long size, String sha1)
        {
            this.mtime = mtime;
            this.size = size;
            this.sha1 = sha1;
        }
    }
}
