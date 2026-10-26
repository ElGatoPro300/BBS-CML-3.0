package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;

/** Resolves serialized Film references and dependencies within JSON assets without UI state. */
public final class ProjectDependencies
{
    private final Path root;
    private final Set<String> files = new LinkedHashSet<>();
    private final Deque<String> pending = new ArrayDeque<>();

    public ProjectDependencies(Path root)
    {
        this.root = root.toAbsolutePath().normalize();
    }

    public Set<String> collect(MapType film) throws IOException
    {
        this.files.clear();
        this.pending.clear();
        this.scan(film, "", null);
        while (!this.pending.isEmpty())
        {
            String file = this.pending.removeFirst();
            if (file.endsWith(".json") || file.endsWith(".gltf") || file.endsWith(".bbmodel"))
            {
                Path path = ProjectPaths.resolve(this.root, file);
                if (Files.size(path) > 16L * 1024L * 1024L)
                {
                    throw new IOException("JSON dependency is too large: " + file);
                }
                BaseType data = DataParser.parse(Files.readString(path));
                if (data != null)
                {
                    this.scan(data, "", path.getParent());
                }
            }
        }
        return Set.copyOf(this.files);
    }

    private void scan(BaseType data, String key, Path relativeTo) throws IOException
    {
        if (data == null) return;
        if (data.isMap())
        {
            MapType map = data.asMap();
            for (String child : map.keys()) this.scan(map.get(child), child, relativeTo);
        }
        else if (data.isList())
        {
            for (BaseType child : data.asList()) this.scan(child, key, relativeTo);
        }
        else if (data.isString())
        {
            if (key.equals("name") || key.equals("description") || key.equals("thumbnail") || key.equals("uuid")) return;
            String value = data.asString();
            if (value.startsWith("assets:")) this.add(value.substring(7), true);
            else if (key.equals("model") && !value.isEmpty() && !value.contains(":")) this.add("models/" + value, false);
            else if (key.equals("effect")) this.add("particles/" + value + ".json", false);
            else if (key.equals("structure_file") && !value.isEmpty()) this.add(value, true);
            else if (relativeTo != null && !value.isEmpty() && !value.contains(":") && !value.startsWith("#"))
            {
                Path candidate = relativeTo.resolve(value).normalize();
                if (candidate.startsWith(this.root.toAbsolutePath().normalize()) && Files.isRegularFile(candidate))
                {
                    this.add(this.root.toAbsolutePath().normalize().relativize(candidate).toString().replace('\\', '/'), true);
                }
            }
        }
    }

    private void add(String name, boolean required) throws IOException
    {
        Path path = ProjectPaths.resolve(this.root, name);
        if (!Files.exists(path))
        {
            if (required) throw new IOException("Missing project asset: " + name);
            return;
        }
        if (Files.isDirectory(path))
        {
            try (Stream<Path> children = Files.walk(path))
            {
                for (Path file : children.filter(Files::isRegularFile).toList())
                {
                    this.add(this.root.toAbsolutePath().normalize().relativize(file).toString().replace('\\', '/'), true);
                }
            }
        }
        else
        {
            if (this.files.add(name)) this.pending.addLast(name);
            if (this.files.size() > 10000) throw new IOException("Too many project assets");
        }
    }
}
