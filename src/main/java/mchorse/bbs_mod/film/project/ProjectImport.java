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
    private boolean committed;

    ProjectImport(Path stage, MapType film, Set<String> files)
    {
        this.stage = stage;
        this.film = film;
        this.files = files;
    }

    public MapType install(Path root, String namespace) throws IOException
    {
        Files.createDirectories(root);
        Map<String, String> paths = new LinkedHashMap<>();
        for (String file : this.files.stream().sorted().toList()) paths.put(file, ProjectPaths.imported(file, namespace));
        for (String target : paths.values())
        {
            if (Files.exists(ProjectPaths.resolve(root, target))) throw new IOException("Project asset already exists: " + target);
        }
        for (Map.Entry<String, String> entry : paths.entrySet())
        {
            Path source = this.stage.resolve("assets").resolve(entry.getKey());
            Path target = ProjectPaths.resolve(root, entry.getValue());
            Files.createDirectories(target.getParent());
            BaseType json = null;
            if (entry.getKey().endsWith(".json") || entry.getKey().endsWith(".gltf") || entry.getKey().endsWith(".bbmodel"))
            {
                json = DataParser.parse(Files.readString(source));
                ProjectReferences.remap(json, paths, entry.getKey(), entry.getValue());
            }
            try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE))
            {
                this.installed.add(target);
                if (json != null) output.write(DataToString.toString(json, true).getBytes(StandardCharsets.UTF_8));
                else Files.copy(source, output);
            }
        }
        MapType result = (MapType) this.film.copy();
        ProjectReferences.remap(result, paths);
        return result;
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
            for (Path path : this.installed) Files.deleteIfExists(path);
        }
        FilmProjectArchive.deleteStage(this.stage);
    }
}
