package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.resources.ImageFormats;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * File operations for the texture browser (rename, duplicate, delete, move, copy, create).
 */
public class TextureFiles
{
    public static final String COPY_SUFFIX = "_copy";
    private static final String[] SIDECARS = {".mcmeta", ".dat", ".bbs-texture.dat"};

    public static File file(Link link)
    {
        return link == null ? null : BBSMod.getProvider().getFile(link);
    }

    public static boolean canModify(Link link)
    {
        File file = file(link);

        return link != null && Link.isAssets(link) && file != null && file.exists() && isInsideAssets(file);
    }

    public static boolean canDelete(Link link)
    {
        return canModify(link) && !file(link).toPath().toAbsolutePath().normalize()
            .equals(BBSMod.getAssetsFolder().toPath().toAbsolutePath().normalize());
    }

    public static boolean isReadOnly(Link folder)
    {
        return folder == null || !canModify(folder) || !isFolder(folder);
    }

    public static boolean isFolder(Link link)
    {
        File file = file(link);

        return file != null && file.isDirectory();
    }

    public static boolean isTexture(Link link)
    {
        return link != null && ImageFormats.isImage(link.path);
    }

    public static Link rename(Link link, String newName)
    {
        File file = file(link);

        if (!canModify(link) || !validName(newName))
        {
            return null;
        }

        File target = new File(file.getParentFile(), newName);

        if (target.exists())
        {
            return null;
        }

        return moveFile(link, file, target);
    }

    private static Link moveFile(Link link, File file, File target)
    {
        try
        {
            transfer(file, target, true);
        }
        catch (IOException e)
        {
            e.printStackTrace();
            return null;
        }

        return done(target, link);
    }

    public static Link duplicate(Link link)
    {
        File file = file(link);

        if (!canModify(link) || !file.isFile())
        {
            return null;
        }

        File target = uniqueCopy(file);

        try
        {
            transfer(file, target, false);
        }
        catch (IOException e)
        {
            e.printStackTrace();
            return null;
        }

        return done(target, link);
    }

    public static boolean delete(Link link)
    {
        File file = file(link);

        if (!canDelete(link))
        {
            return false;
        }

        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath()))
        {
            return deleteRecursive(file);
        }

        if (!file.delete())
        {
            return false;
        }

        return deleteSidecars(file);
    }

    private static boolean deleteRecursive(File folder)
    {
        File[] files = folder.listFiles();

        if (files != null)
        {
            for (File child : files)
            {
                if (child.isDirectory() && !Files.isSymbolicLink(child.toPath()))
                {
                    if (!deleteRecursive(child))
                    {
                        return false;
                    }
                }
                else
                {
                    if (!child.delete())
                    {
                        return false;
                    }
                }
            }
        }

        return folder.delete();
    }

    public static Link move(Link link, Link targetFolder)
    {
        File file = file(link);
        File destFolder = file(targetFolder);

        if (!canDelete(link) || isReadOnly(targetFolder))
        {
            return null;
        }

        File target = new File(destFolder, file.getName());

        if (target.toPath().toAbsolutePath().normalize().startsWith(file.toPath().toAbsolutePath().normalize()))
        {
            return null;
        }

        if (target.exists())
        {
            return null;
        }

        return moveFile(link, file, target);
    }

    public static Link copy(Link link, Link targetFolder)
    {
        File file = file(link);
        File destFolder = file(targetFolder);

        if (file == null || !file.isFile() || isReadOnly(targetFolder))
        {
            return null;
        }

        File target = new File(destFolder, file.getName());

        if (target.exists())
        {
            target = uniqueCopy(target);
        }

        try
        {
            transfer(file, target, false);
        }
        catch (IOException e)
        {
            e.printStackTrace();
            return null;
        }

        return done(target, link);
    }

    public static Link createFolder(Link parentFolder, String name)
    {
        File parent = file(parentFolder);

        if (isReadOnly(parentFolder) || !validName(name))
        {
            return null;
        }

        File folder = new File(parent, name);

        if (folder.exists() || !folder.mkdirs())
        {
            return null;
        }

        return done(folder, parentFolder);
    }

    public static Link createTexture(Link parentFolder, String name, int width, int height)
    {
        File parent = file(parentFolder);

        if (isReadOnly(parentFolder) || !validName(name) || width < 1 || height < 1 || width > 4096 || height > 4096)
        {
            return null;
        }

        if (!name.endsWith(".png"))
        {
            name += ".png";
        }

        File target = new File(parent, name);

        if (target.exists())
        {
            return null;
        }

        try
        {
            Pixels pixels = Pixels.fromSize(Math.max(1, width), Math.max(1, height));

            try
            {
                writePixels(pixels, target, false);
            }
            finally
            {
                pixels.delete();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return null;
        }

        return done(target, parentFolder);
    }

    private static File uniqueCopy(File file)
    {
        String name = file.getName();
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');

        if (dot != -1)
        {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }

        File target = new File(file.getParentFile(), base + COPY_SUFFIX + ext);
        int i = 2;

        while (target.exists())
        {
            target = new File(file.getParentFile(), base + COPY_SUFFIX + "_" + i + ext);
            i++;
        }

        return target;
    }

    /** Publish a complete PNG only after encoding succeeds; never truncate the original on failure. */
    public static void writePixels(Pixels pixels, File target, boolean overwrite) throws IOException
    {
        if (!isInsideAssets(target))
        {
            throw new IOException("Texture destination is outside assets");
        }

        Path destination = target.toPath();
        Files.createDirectories(destination.toAbsolutePath().getParent());
        Path temporary = Files.createTempFile(destination.toAbsolutePath().getParent(), ".bbs-texture-", ".tmp");

        try
        {
            PNGEncoder.writeToFile(pixels, temporary.toFile());

            if (!overwrite)
            {
                Files.move(temporary, destination);
            }
            else
            {
                try
                {
                    Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                }
                catch (AtomicMoveNotSupportedException e)
                {
                    Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    private static Link done(File target, Link baseLink)
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder != null && isInsideAssets(target))
        {
            String relative = assetsFolder.toPath().toAbsolutePath().normalize()
                .relativize(target.toPath().toAbsolutePath().normalize()).toString().replace('\\', '/');

            if (target.isDirectory() && !relative.endsWith("/"))
            {
                relative += "/";
            }

            return Link.assets(relative);
        }

        return baseLink;
    }

    public static boolean isInsideAssets(File file)
    {
        try
        {
            return file.getCanonicalFile().toPath().startsWith(BBSMod.getAssetsFolder().getCanonicalFile().toPath());
        }
        catch (IOException e)
        {
            return false;
        }
    }

    /** Stage every member first and restore previous files if publishing a bundle fails. */
    public static void writeBundle(Map<File, byte[]> files) throws IOException
    {
        Map<Path, Path> staged = new LinkedHashMap<>();
        Map<Path, Path> backups = new LinkedHashMap<>();
        List<Path> published = new ArrayList<>();
        Set<Path> retained = new HashSet<>();

        try
        {
            for (Map.Entry<File, byte[]> entry : files.entrySet())
            {
                if (!isInsideAssets(entry.getKey()))
                {
                    throw new IOException("Texture destination is outside assets");
                }

                Path target = entry.getKey().toPath().toAbsolutePath().normalize();
                Files.createDirectories(target.getParent());
                Path stage = Files.createTempFile(target.getParent(), ".bbs-stage-", ".tmp");
                staged.put(target, stage);
                Files.write(stage, entry.getValue());

                if (Files.exists(target))
                {
                    Path backup = Files.createTempFile(target.getParent(), ".bbs-backup-", ".tmp");
                    backups.put(target, backup);
                    Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
                }
            }

            for (Map.Entry<Path, Path> entry : staged.entrySet())
            {
                Files.move(entry.getValue(), entry.getKey(), StandardCopyOption.REPLACE_EXISTING);
                published.add(entry.getKey());
            }
        }
        catch (IOException failure)
        {
            for (Path target : published)
            {
                try
                {
                    Path backup = backups.get(target);

                    if (backup == null)
                    {
                        Files.deleteIfExists(target);
                    }
                    else
                    {
                        Files.move(backup, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                catch (IOException rollback)
                {
                    failure.addSuppressed(rollback);
                    if (backups.containsKey(target))
                    {
                        retained.add(backups.get(target));
                    }
                }
            }

            throw failure;
        }
        finally
        {
            for (Path temporary : staged.values())
            {
                if (!retained.contains(temporary))
                {
                    try
                    {
                        Files.deleteIfExists(temporary);
                    }
                    catch (IOException cleanup)
                    {
                        cleanup.printStackTrace();
                    }
                }
            }

            for (Path temporary : backups.values())
            {
                if (!retained.contains(temporary))
                {
                    try
                    {
                        Files.deleteIfExists(temporary);
                    }
                    catch (IOException cleanup)
                    {
                        cleanup.printStackTrace();
                    }
                }
            }
        }
    }

    private static boolean validName(String name)
    {
        return name != null && !name.isBlank() && !name.equals(".") && !name.equals("..")
            && name.chars().noneMatch((c) -> c < 32 || "<>:\"/\\|?*".indexOf(c) >= 0)
            && !name.endsWith(".") && !name.endsWith(" ");
    }

    private static void transfer(File file, File target, boolean move) throws IOException
    {
        List<Path> sources = new ArrayList<>();
        List<Path> targets = new ArrayList<>();

        sources.add(file.toPath());
        targets.add(target.toPath());

        for (String extension : SIDECARS)
        {
            File sidecar = new File(file.getParentFile(), file.getName() + extension);

            if (sidecar.exists())
            {
                sources.add(sidecar.toPath());
                targets.add(new File(target.getParentFile(), target.getName() + extension).toPath());
            }
        }

        for (Path destination : targets)
        {
            if (Files.exists(destination))
            {
                throw new IOException("Texture destination already exists: " + destination);
            }
        }

        int completed = 0;

        try
        {
            for (; completed < sources.size(); completed++)
            {
                if (move)
                {
                    Files.move(sources.get(completed), targets.get(completed));
                }
                else
                {
                    Files.copy(sources.get(completed), targets.get(completed));
                }
            }
        }
        catch (IOException error)
        {
            for (int i = completed - 1; i >= 0; i--)
            {
                try
                {
                    if (move)
                    {
                        Files.move(targets.get(i), sources.get(i));
                    }
                    else
                    {
                        Files.delete(targets.get(i));
                    }
                }
                catch (IOException rollback)
                {
                    error.addSuppressed(rollback);
                }
            }

            throw error;
        }
    }

    private static boolean deleteSidecars(File file)
    {
        boolean success = true;

        for (String extension : SIDECARS)
        {
            File sidecar = new File(file.getParentFile(), file.getName() + extension);

            if (sidecar.exists() && !sidecar.delete())
            {
                success = false;
            }
        }

        return success;
    }
}
