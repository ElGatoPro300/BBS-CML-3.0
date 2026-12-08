package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.video.VideoCatalog.Entry;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Client adapter that scans {@code assets/video/} into cached {@link Entry} records and
 * performs safe rename/delete file operations with {@link VideoManager} cache invalidation.
 */
public final class VideoLibrarySource
{
    public static File getVideoFolder()
    {
        File folder = BBSMod.getAssetsPath("video");

        if (!folder.exists())
        {
            folder.mkdirs();
        }

        return folder;
    }

    public static List<Entry> listVideos()
    {
        List<Entry> entries = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("video")))
        {
            if (!VideoCatalog.isVideoPath(link.path))
            {
                continue;
            }

            File file = BBSMod.getProvider().getFile(link);
            long size = file != null && file.isFile() ? file.length() : 0L;
            long modified = file != null && file.isFile() ? file.lastModified() : 0L;

            entries.add(Entry.create(link.toString(), size, modified, false));
        }

        return Collections.unmodifiableList(entries);
    }

    public static Entry resolveEntry(String assetLink)
    {
        if (assetLink == null || assetLink.isEmpty())
        {
            return null;
        }

        Link link = Link.create(assetLink);
        File file = BBSMod.getProvider().getFile(link);
        boolean exists = file != null && file.isFile();
        long size = exists ? file.length() : 0L;
        long modified = exists ? file.lastModified() : 0L;

        return Entry.create(assetLink, size, modified, !exists);
    }

    /**
     * Rename a local {@code assets:video/...} file while preserving its extension and subfolder.
     */
    public static String renameVideo(String oldAssetLink, String requestedName)
    {
        if (oldAssetLink == null || requestedName == null)
        {
            return null;
        }

        String trimmed = requestedName.trim();

        if (trimmed.isEmpty())
        {
            return null;
        }

        Link oldLink = Link.create(oldAssetLink);
        File oldFile = BBSMod.getProvider().getFile(oldLink);

        if (oldFile == null || !oldFile.isFile())
        {
            return null;
        }

        String ext = VideoCatalog.extractExtension(oldFile.getName());
        String cleanNewBase = VideoCatalog.stripExtension(trimmed);

        if (cleanNewBase.isEmpty())
        {
            return null;
        }

        File newFile = new File(oldFile.getParentFile(), cleanNewBase + ext);

        if (newFile.exists() || newFile.equals(oldFile))
        {
            return null;
        }

        /* Release any open ffmpeg handles before renaming on Windows. */
        BBSModClient.getVideos().invalidate(oldLink);

        if (BBSModClient.getSounds() != null)
        {
            BBSModClient.getSounds().stop(oldLink);
        }

        if (!oldFile.renameTo(newFile))
        {
            return null;
        }

        String oldRel = VideoCatalog.formatDisplayName(oldAssetLink);
        int lastSlash = oldRel.lastIndexOf('/');
        String dirPrefix = lastSlash >= 0 ? oldRel.substring(0, lastSlash + 1) : "";

        return VideoCatalog.ASSETS_VIDEO_PREFIX + dirPrefix + newFile.getName();
    }

    public static boolean deleteVideo(String assetLink)
    {
        if (assetLink == null || assetLink.isEmpty())
        {
            return false;
        }

        Link link = Link.create(assetLink);
        File file = BBSMod.getProvider().getFile(link);

        if (file == null || !file.isFile())
        {
            return false;
        }

        BBSModClient.getVideos().invalidate(link);

        if (BBSModClient.getSounds() != null)
        {
            BBSModClient.getSounds().stop(link);
        }

        return file.delete();
    }

    private VideoLibrarySource()
    {}
}
