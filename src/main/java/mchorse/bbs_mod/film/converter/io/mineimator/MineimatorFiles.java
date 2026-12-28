package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.project.ProjectPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** The folder of a project and the stage where the files that are used go. */
final class MineimatorFiles
{
    private final Path folder;
    private final Path stage;
    private final Set<String> paths = new TreeSet<>();
    private final Set<String> names = new HashSet<>();

    MineimatorFiles(Path folder, Path stage)
    {
        this.folder = folder;
        this.stage = stage;
    }

    Path getFolder()
    {
        return this.folder;
    }

    /** The paths of the files in the stage. */
    Set<String> getPaths()
    {
        return this.paths;
    }

    /** A file of the project, or {@code null}. */
    Path find(String name)
    {
        return this.find(this.folder, name);
    }

    /** A file that is inside of a folder, or {@code null}: a project cannot name files of other places. */
    Path find(Path parent, String name)
    {
        try
        {
            Path file = name.isEmpty() ? null : ProjectPaths.resolve(parent, name.replace('\\', '/'));

            return file != null && Files.isRegularFile(file) ? file : null;
        }
        catch (IOException | IllegalArgumentException exception)
        {
            return null;
        }
    }

    /** A file of the stage, or {@code null} when it is not there. */
    Path getCopy(String path) throws IOException
    {
        return this.paths.contains(path) ? ProjectPaths.resolve(this.stage, path) : null;
    }

    void copy(Path source, String path) throws IOException
    {
        if (!this.paths.contains(path))
        {
            Files.copy(source, this.create(path));
        }
    }

    void write(String path, String text) throws IOException
    {
        Files.write(this.create(path), text.getBytes(StandardCharsets.UTF_8));
    }

    /** Where in the stage a file goes, for whoever writes it. */
    Path create(String path) throws IOException
    {
        Path target = ProjectPaths.resolve(this.stage, path);

        Files.createDirectories(target.getParent());
        this.paths.add(path);

        return target;
    }

    /** Leaves out a file that could not be written after all. */
    void remove(String path) throws IOException
    {
        this.paths.remove(path);
        Files.deleteIfExists(ProjectPaths.resolve(this.stage, path));
    }

    /**
     * A name for a file that every system takes and no other one has.
     *
     * @param kind the folder of the assets, with its slash
     * @param file the name it had
     */
    String createName(String kind, String file)
    {
        int dot = file.lastIndexOf('.');
        String base = (dot <= 0 ? file : file.substring(0, dot)).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        String name = base;

        for (int i = 2; !this.names.add(kind + name); i++)
        {
            name = base + "_" + i;
        }

        return name;
    }
}
