package mchorse.bbs_mod.film.converter.io;

import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.presets.PresetType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Finds the presets of CML 2, and the ones that cannot be told apart, in the settings and in the models. */
public final class PresetScanner
{
    public static final String BACKUP_FOLDER_NAME = "_cml2_preset_backups";

    /**
     * @param name the path of the preset as its list shows it, or the one of the model for the poses
     */
    public record PresetEntry(PresetType type, Path file, Path backupRoot, String relativePath, String name, FilmDetector.Kind kind)
    {}

    private PresetScanner()
    {}

    public static List<PresetEntry> scan(Path settingsFolder, Path assetsFolder)
    {
        List<PresetEntry> found = new ArrayList<>();

        if (settingsFolder == null)
        {
            return found;
        }

        Path backups = settingsFolder.resolve(BACKUP_FOLDER_NAME);

        for (PresetType type : PresetType.values())
        {
            if (type.folder != null)
            {
                scanFolder(type, settingsFolder.resolve("presets").resolve(type.folder), backups.resolve(type.folder), found);
            }
            else if (assetsFolder != null)
            {
                scanFolder(type, assetsFolder.resolve("models"), backups.resolve("models"), found);
            }
        }

        return found;
    }

    private static void scanFolder(PresetType type, Path root, Path backupRoot, List<PresetEntry> found)
    {
        if (!Files.isDirectory(root))
        {
            return;
        }

        try (Stream<Path> files = Files.walk(root))
        {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList())
            {
                String fileName = file.getFileName().toString();

                if (type == PresetType.POSES ? !fileName.equals("poses.json") : !fileName.endsWith(".json"))
                {
                    continue;
                }

                add(type, root, backupRoot, file, found);
            }
        }
        catch (IOException ignored)
        {}
    }

    private static void add(PresetType type, Path root, Path backupRoot, Path file, List<PresetEntry> found)
    {
        try
        {
            FilmDetector.Kind kind = type.detect(FilmConversionIO.readFilm(file));

            if (kind != FilmDetector.Kind.LEGACY && kind != FilmDetector.Kind.AMBIGUOUS)
            {
                return;
            }

            String relative = root.relativize(file).toString().replace('\\', '/');
            String name = type == PresetType.POSES ? relative.replaceFirst("/?poses\\.json$", "") : relative.substring(0, relative.length() - ".json".length());

            found.add(new PresetEntry(type, file, backupRoot, relative, name, kind));
        }
        catch (IOException ignored)
        {
            /* A file that cannot be read is not a preset to offer */
        }
    }
}
