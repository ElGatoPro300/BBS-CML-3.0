package mchorse.bbs_mod.film.converter.io;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.MapType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

/** The interpolations drawn in CML 2, one file each in the presets of the game. */
public final class CustomCurveFiles
{
    private static final String EXTENSION = ".json";

    public static Map<String, MapType> load()
    {
        return load(BBSMod.getSettingsPath("presets/interpolations").toPath());
    }

    /** A file that cannot be read is an interpolation that does not exist, and the films that use it say so. */
    public static Map<String, MapType> load(Path folder)
    {
        Map<String, MapType> curves = new HashMap<>();

        if (!Files.isDirectory(folder))
        {
            return curves;
        }

        try (Stream<Path> files = Files.list(folder))
        {
            for (Path file : files.toList())
            {
                String name = file.getFileName().toString();

                if (name.endsWith(EXTENSION))
                {
                    read(file, name.substring(0, name.length() - EXTENSION.length()), curves);
                }
            }
        }
        catch (IOException exception)
        {
            return curves;
        }

        return curves;
    }

    private static void read(Path file, String name, Map<String, MapType> curves)
    {
        try
        {
            curves.put(name, FilmConversionIO.readFilm(file));
        }
        catch (IOException ignored)
        {}
    }

    private CustomCurveFiles()
    {}
}
