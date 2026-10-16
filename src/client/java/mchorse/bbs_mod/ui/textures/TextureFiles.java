package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.resources.ImageFormats;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * File operations for the texture browser (rename, duplicate, delete, move, copy, create).
 */
public class TextureFiles
{
    public static final String COPY_SUFFIX = "_copy";
    private static final String[] SIDECARS = {".mcmeta", ".dat"};

    public static File file(Link link)
    {
        return link == null ? null : BBSMod.getProvider().getFile(link);
    }

    public static boolean canModify(Link link)
    {
        File file = file(link);

        return file != null && file.exists();
    }

    public static boolean canDelete(Link link)
    {
        return canModify(link);
    }

    public static boolean isReadOnly(Link folder)
    {
        return folder != null && !folder.source.isEmpty() && !isFolder(folder);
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

        if (file == null || !file.exists() || newName.isEmpty())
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
            Files.move(file.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            moveSidecars(file, target);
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

        if (file == null || !file.isFile())
        {
            return null;
        }

        File target = uniqueCopy(file);

        try
        {
            Files.copy(file.toPath(), target.toPath());
            copySidecars(file, target);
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

        if (file == null || !file.exists())
        {
            return false;
        }

        deleteSidecars(file);

        if (file.isDirectory())
        {
            deleteRecursive(file);
            return true;
        }

        return file.delete();
    }

    private static void deleteRecursive(File folder)
    {
        File[] files = folder.listFiles();

        if (files != null)
        {
            for (File child : files)
            {
                if (child.isDirectory())
                {
                    deleteRecursive(child);
                }
                else
                {
                    child.delete();
                }
            }
        }

        folder.delete();
    }

    public static Link move(Link link, Link targetFolder)
    {
        File file = file(link);
        File destFolder = file(targetFolder);

        if (file == null || !file.exists() || destFolder == null || !destFolder.isDirectory())
        {
            return null;
        }

        File target = new File(destFolder, file.getName());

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

        if (file == null || !file.isFile() || destFolder == null || !destFolder.isDirectory())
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
            Files.copy(file.toPath(), target.toPath());
            copySidecars(file, target);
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

        if (parent == null || !parent.isDirectory())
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

        if (parent == null || !parent.isDirectory())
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

            PNGEncoder.writeToFile(pixels, target);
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

    private static Link done(File target, Link baseLink)
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder != null && target.getAbsolutePath().startsWith(assetsFolder.getAbsolutePath()))
        {
            String relative = target.getAbsolutePath().substring(assetsFolder.getAbsolutePath().length());

            relative = relative.replace('\\', '/');

            if (relative.startsWith("/"))
            {
                relative = relative.substring(1);
            }

            if (target.isDirectory() && !relative.endsWith("/"))
            {
                relative += "/";
            }

            return Link.assets(relative);
        }

        return baseLink;
    }

    private static void moveSidecars(File file, File target)
    {
        for (String ext : SIDECARS)
        {
            File side = new File(file.getParentFile(), file.getName() + ext);

            if (side.exists())
            {
                try
                {
                    Files.move(side.toPath(), new File(target.getParentFile(), target.getName() + ext).toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                catch (IOException ignored)
                {}
            }
        }
    }

    private static void copySidecars(File file, File target)
    {
        for (String ext : SIDECARS)
        {
            File side = new File(file.getParentFile(), file.getName() + ext);

            if (side.exists())
            {
                try
                {
                    Files.copy(side.toPath(), new File(target.getParentFile(), target.getName() + ext).toPath());
                }
                catch (IOException ignored)
                {}
            }
        }
    }

    private static void deleteSidecars(File file)
    {
        for (String ext : SIDECARS)
        {
            File side = new File(file.getParentFile(), file.getName() + ext);

            if (side.exists())
            {
                side.delete();
            }
        }
    }
}
