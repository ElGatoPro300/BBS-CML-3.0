package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.storage.AtomicFiles;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Filesystem path & atomic IO helpers for per-film commit and branch sidecar folders inside
 * BBS' own {@code _<film>/} backup directories.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmFolders
{
    private static final String SIDECAR_PREFIX = "_";

    public static final String TOGETHER = "_together";
    public static final String LEGACY = "_commits";

    public static File filmRoot()
    {
        try
        {
            return BBSMod.getFilms().getFolder();
        }
        catch (Exception e)
        {
            return null;
        }
    }

    public static File sidecarFolder(String filmId)
    {
        File film = filmFile(filmId);

        if (film == null)
        {
            return null;
        }

        String name = film.getName();

        if (name.endsWith(".dat"))
        {
            name = name.substring(0, name.length() - 4);
        }
        else
        {
            int dot = name.lastIndexOf('.');

            if (dot > 0)
            {
                name = name.substring(0, dot);
            }
        }

        return new File(film.getParentFile(), SIDECAR_PREFIX + name);
    }

    public static File togetherFolder(String filmId)
    {
        File sidecar = sidecarFolder(filmId);

        return sidecar == null ? null : new File(sidecar, TOGETHER);
    }

    public static File legacyFolder(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return null;
        }

        File films = filmRoot();

        if (films == null)
        {
            return null;
        }

        return new File(new File(films, LEGACY), filmId.replace('/', File.separatorChar));
    }

    public static String filmIdOfTogetherFolder(File filmsRoot, File together)
    {
        if (filmsRoot == null || together == null || !TOGETHER.equals(together.getName()))
        {
            return null;
        }

        File sidecar = together.getParentFile();

        if (sidecar == null || !sidecar.getName().startsWith(SIDECAR_PREFIX))
        {
            return null;
        }

        String name = sidecar.getName().substring(SIDECAR_PREFIX.length());

        if (name.isEmpty())
        {
            return null;
        }

        try
        {
            String parent = filmsRoot.toPath().toAbsolutePath().normalize()
                .relativize(sidecar.getParentFile().toPath().toAbsolutePath().normalize())
                .toString()
                .replace(File.separatorChar, '/');

            return parent.isEmpty() ? name : parent + "/" + name;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    public static boolean hasEntries(File folder)
    {
        File[] children = folder == null ? null : folder.listFiles();

        return children != null && children.length > 0;
    }

    public static void deleteEmptyParents(File folder, File stop)
    {
        if (stop == null)
        {
            return;
        }

        File current = folder;

        while (current != null && !current.equals(stop))
        {
            File[] children = current.listFiles();

            if (children == null || children.length > 0 || !current.delete())
            {
                return;
            }

            current = current.getParentFile();
        }
    }

    public static void deleteRecursively(File file)
    {
        if (file == null || !file.exists())
        {
            return;
        }

        File[] children = file.listFiles();

        if (children != null)
        {
            for (File child : children)
            {
                deleteRecursively(child);
            }
        }

        file.delete();
    }

    public static boolean move(File from, File to)
    {
        if (from == null || to == null || !from.exists())
        {
            return false;
        }

        try
        {
            File parent = to.getParentFile();

            if (parent != null)
            {
                Files.createDirectories(parent.toPath());
            }

            Files.move(from.toPath(), to.toPath());

            return true;
        }
        catch (IOException e)
        {
            System.err.println("[BBS Collab] Failed to move " + from + " to " + to + ": " + e);

            return false;
        }
    }

    public static void writeAtomic(File target, byte[] bytes) throws IOException
    {
        writeAtomic(target, bytes, false);
    }

    /** With {@code sync} it waits for the disk before the swap: for a file that is the only copy of the work of the user. */
    public static void writeAtomic(File target, byte[] bytes, boolean sync) throws IOException
    {
        File parent = target.getParentFile();

        if (parent != null)
        {
            Files.createDirectories(parent.toPath());
        }

        File temp = new File(parent, target.getName() + ".tmp");

        Files.write(temp.toPath(), bytes);

        if (sync)
        {
            AtomicFiles.sync(temp.toPath());
        }

        try
        {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException e)
        {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static File filmFile(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return null;
        }

        try
        {
            return BBSMod.getFilms().getFile(filmId);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private FilmFolders()
    {}
}
