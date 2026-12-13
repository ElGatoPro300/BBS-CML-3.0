package mchorse.bbs_mod.utils.manager;

import mchorse.bbs_mod.utils.StringUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pure domain policy for timestamped backup creation, interval gating, listing,
 * and bounded retention rotation.
 */
public final class BackupPolicy
{
    public static final long TEN_MINUTES_MS = 10L * 60L * 1000L;
    public static final long ONE_HOUR_MS = 60L * 60L * 1000L;
    public static final int DEFAULT_MAX_BACKUPS = 20;

    private static final String[] TIMESTAMP_PATTERNS = {
        "yyyy_MM_dd_HH_mm_ss",
        "yyyy_MM_dd_HH_mm",
        "yyyy_MM_dd_HH"
    };

    public record BackupEntry(File file, String fileName, long timestampMs, long sizeBytes)
    {}

    public static File getBackupFolder(File targetFile, String id)
    {
        if (targetFile == null || targetFile.getParentFile() == null || id == null || id.isEmpty())
        {
            return null;
        }

        String baseName = StringUtils.fileName(id);

        return new File(targetFile.getParentFile(), "_" + baseName);
    }

    public static long minIntervalMs(boolean minutesBackup)
    {
        return minutesBackup ? TEN_MINUTES_MS : ONE_HOUR_MS;
    }

    public static File createBackupIfDue(File targetFile, String id, String extension, long minIntervalMs, int maxBackups, boolean force) throws IOException
    {
        if (targetFile == null || !targetFile.isFile() || id == null || id.isEmpty())
        {
            return null;
        }

        File folder = getBackupFolder(targetFile, id);

        if (folder == null)
        {
            return null;
        }

        String baseName = StringUtils.fileName(id);
        long nowMs = System.currentTimeMillis();

        if (!force && !shouldCreateBackup(folder, baseName, extension, minIntervalMs, nowMs))
        {
            return null;
        }

        if (!folder.exists())
        {
            folder.mkdirs();
        }

        File destination = uniqueBackupFile(folder, baseName, extension, nowMs);

        Files.copy(targetFile.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING);
        pruneOldBackups(folder, baseName, extension, maxBackups);

        return destination;
    }

    public static boolean shouldCreateBackup(File folder, String baseName, String extension, long minIntervalMs, long nowMs)
    {
        if (minIntervalMs <= 0L || folder == null || !folder.isDirectory())
        {
            return true;
        }

        List<BackupEntry> entries = listBackups(folder, baseName, extension);

        if (entries.isEmpty())
        {
            return true;
        }

        long elapsed = nowMs - entries.get(0).timestampMs();

        return elapsed >= minIntervalMs;
    }

    public static List<BackupEntry> listBackups(File folder, String baseName, String extension)
    {
        List<BackupEntry> result = new ArrayList<>();

        if (folder == null || !folder.isDirectory() || baseName == null || baseName.isEmpty() || extension == null)
        {
            return result;
        }

        File[] files = folder.listFiles();

        if (files == null)
        {
            return result;
        }

        String prefix = baseName + ".";

        for (File file : files)
        {
            if (file == null || !file.isFile())
            {
                continue;
            }

            String name = file.getName();

            if (!name.startsWith(prefix) || !name.endsWith(extension) || name.endsWith(".tmp"))
            {
                continue;
            }

            String stamp = name.substring(prefix.length(), name.length() - extension.length());
            long timestampMs = parseTimestamp(stamp, file.lastModified());

            result.add(new BackupEntry(file, name, timestampMs, file.length()));
        }

        result.sort(Comparator.comparingLong(BackupEntry::timestampMs).reversed()
            .thenComparing(BackupEntry::fileName, Comparator.reverseOrder()));

        return result;
    }

    public static File resolveSafeBackupFile(File folder, String baseName, String extension, String fileName)
    {
        if (folder == null || fileName == null || fileName.isEmpty())
        {
            return null;
        }

        if (fileName.contains("/") || fileName.contains("\\") || fileName.contains(".."))
        {
            return null;
        }

        String prefix = baseName + ".";

        if (!fileName.startsWith(prefix) || !fileName.endsWith(extension))
        {
            return null;
        }

        File candidate = new File(folder, fileName);

        try
        {
            if (!candidate.isFile())
            {
                return null;
            }

            if (!candidate.toPath().toRealPath().startsWith(folder.toPath().toRealPath()))
            {
                return null;
            }

            return candidate;
        }
        catch (IOException e)
        {
            return null;
        }
    }

    public static void pruneOldBackups(File folder, String baseName, String extension, int maxBackups)
    {
        if (maxBackups <= 0)
        {
            return;
        }

        List<BackupEntry> entries = listBackups(folder, baseName, extension);

        for (int i = maxBackups; i < entries.size(); i++)
        {
            try
            {
                Files.deleteIfExists(entries.get(i).file().toPath());
            }
            catch (IOException ignored)
            {}
        }
    }

    private static File uniqueBackupFile(File folder, String baseName, String extension, long nowMs)
    {
        String stamp = new SimpleDateFormat(TIMESTAMP_PATTERNS[0], Locale.ROOT).format(new Date(nowMs));
        File candidate = new File(folder, baseName + "." + stamp + extension);

        if (!candidate.exists())
        {
            return candidate;
        }

        for (int suffix = 1; suffix < 1000; suffix++)
        {
            File next = new File(folder, baseName + "." + stamp + "_" + suffix + extension);

            if (!next.exists())
            {
                return next;
            }
        }

        return candidate;
    }

    private static long parseTimestamp(String stamp, long fallbackMs)
    {
        if (stamp == null || stamp.isEmpty())
        {
            return fallbackMs;
        }

        String trimmed = stamp;
        int dashSuffix = trimmed.lastIndexOf('_');

        /* Strip optional collision suffix (_1, _2) from yyyy_MM_dd_HH_mm_ss_N */
        if (trimmed.length() > 19 && dashSuffix == 19)
        {
            trimmed = trimmed.substring(0, 19);
        }

        for (String pattern : TIMESTAMP_PATTERNS)
        {
            if (trimmed.length() != pattern.length())
            {
                continue;
            }

            try
            {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.ROOT);

                format.setLenient(false);

                Date parsed = format.parse(trimmed);

                if (parsed != null)
                {
                    return parsed.getTime();
                }
            }
            catch (ParseException ignored)
            {}
        }

        return fallbackMs;
    }

    private BackupPolicy()
    {}
}
