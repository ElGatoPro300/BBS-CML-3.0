package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Staged import with collision-free asset paths and rollback until the document is accepted. */
public final class ProjectImport implements AutoCloseable
{
    private final Path stage;
    private final MapType film;
    private final Set<String> files;
    private final List<Path> installed = new ArrayList<>();
    /** The files an original-path import replaced, kept so a failed import can put them back. */
    private final Map<Path, Path> replaced = new LinkedHashMap<>();
    private boolean committed;

    ProjectImport(Path stage, MapType film, Set<String> files)
    {
        this.stage = stage;
        this.film = film;
        this.files = files;
    }

    /** Safe mode: every asset goes under its own namespace and the references to it are rewritten. */
    public MapType install(Path root, String namespace) throws IOException
    {
        return this.install(root, namespace, false);
    }

    /**
     * @param original whether the assets keep the paths they had in the project, replacing what is there (2.2's
     *                 original mode); otherwise they go under the namespace and nothing existing is touched
     */
    public MapType install(Path root, String namespace, boolean original) throws IOException
    {
        Files.createDirectories(root);
        Map<String, String> paths = new LinkedHashMap<>();
        for (String file : this.files.stream().sorted().toList()) paths.put(file, original ? file : ProjectPaths.imported(file, namespace));
        for (String target : paths.values())
        {
            if (!original && Files.exists(ProjectPaths.resolve(root, target))) throw new IOException("Project asset already exists: " + target);
        }
        for (Map.Entry<String, String> entry : paths.entrySet())
        {
            Path source = this.stage.resolve("assets").resolve(entry.getKey());
            Path target = ProjectPaths.resolve(root, entry.getValue());
            Files.createDirectories(target.getParent());
            if (original && Files.exists(target)) this.backUp(target);
            BaseType json = null;
            if (!original && (entry.getKey().endsWith(".json") || entry.getKey().endsWith(".gltf") || entry.getKey().endsWith(".bbmodel")))
            {
                json = DataParser.parse(Files.readString(source));
                ProjectReferences.remapAsset(json, paths, entry.getKey(), entry.getValue());
            }
            try (OutputStream output = Files.newOutputStream(target, original ? StandardOpenOption.CREATE : StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING))
            {
                this.installed.add(target);
                if (json != null) output.write(DataToString.toString(json, true).getBytes(StandardCharsets.UTF_8));
                else Files.copy(source, output);
            }
        }
        MapType result = (MapType) this.film.copy();
        if (!original) ProjectReferences.remapFilm(result, paths);
        return result;
    }

    private void backUp(Path target) throws IOException
    {
        Path backup = this.stage.resolve("replaced").resolve(Integer.toString(this.replaced.size()));
        Files.createDirectories(backup.getParent());
        Files.copy(target, backup);
        this.replaced.put(target, backup);
    }

    public void commit()
    {
        this.committed = true;
    }

    @Override
    public void close() throws IOException
    {
        if (!this.committed)
        {
            for (Path path : this.installed) if (!this.replaced.containsKey(path)) Files.deleteIfExists(path);
            for (Map.Entry<Path, Path> entry : this.replaced.entrySet()) Files.copy(entry.getValue(), entry.getKey(), StandardCopyOption.REPLACE_EXISTING);
        }
        FilmProjectArchive.deleteStage(this.stage);
    }
}
