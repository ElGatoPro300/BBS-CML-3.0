package mchorse.bbs_mod.film.converter.io.mineimator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collection;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** The walks and runs that come with Mine-imator, read from where the person has it: they do not come with this mod. */
public final class MineimatorCycles
{
    private static final String FOLDER = "assets/minecraft/models/character/loops/";
    private static final String EXTENSION = ".miframes";

    public enum Kind
    {
        WALK("walk"), RUN("run");

        private final String id;

        Kind(String id)
        {
            this.id = id;
        }
    }

    private MineimatorCycles()
    {}

    /** Whether a folder is the one of a Mine-imator, or is inside of it. */
    public static boolean isInstallation(Path folder)
    {
        try
        {
            return MineimatorInstallation.findArchive(folder) != null;
        }
        catch (IOException exception)
        {
            return false;
        }
    }

    /**
     * @param folder one of a Mine-imator
     * @param names what the character can be called; the first one that has a cycle is taken
     * @return the text of the file, or {@code null} when that character has none
     */
    public static String read(Path folder, Collection<String> names, Kind kind) throws IOException
    {
        Path archive = MineimatorInstallation.findArchive(folder);

        if (archive == null)
        {
            return null;
        }

        try (ZipFile zip = new ZipFile(archive.toFile()))
        {
            for (String name : names)
            {
                ZipEntry entry = zip.getEntry(FOLDER + name + "_" + kind.id + EXTENSION);

                if (entry != null)
                {
                    return new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }

        return null;
    }
}
