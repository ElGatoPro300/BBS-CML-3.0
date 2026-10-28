package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Resolves serialized Film references and dependencies within JSON assets without UI state. */
public final class ProjectDependencies
{
    private final ProjectAssetSource assets;
    private final Set<String> files = new LinkedHashSet<>();
    private final Deque<String> pending = new ArrayDeque<>();

    public ProjectDependencies(Path root)
    {
        this(ProjectAssetSource.directory(root));
    }

    public ProjectDependencies(ProjectAssetSource assets)
    {
        this.assets = assets;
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
                try (InputStream input = this.assets.open(file))
                {
                    int limit = 16 * 1024 * 1024;
                    byte[] bytes = input.readNBytes(limit + 1);
                    if (bytes.length > limit)
                    {
                        throw new IOException("JSON dependency is too large: " + file);
                    }
                    BaseType data = DataParser.parse(new String(bytes, StandardCharsets.UTF_8));
                    if (data != null)
                    {
                        this.scan(data, "", Path.of(file).resolveSibling(""));
                    }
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
                Path candidate = ProjectPaths.relativeCandidate(relativeTo, value);
                if (candidate != null
                    && this.assets.isFile(candidate.toString().replace('\\', '/')))
                {
                    this.add(candidate.toString().replace('\\', '/'), true);
                }
            }
        }
    }

    private void add(String name, boolean required) throws IOException
    {
        ProjectPaths.validate(name);
        if (this.assets.isFile(name))
        {
            if (this.files.add(name)) this.pending.addLast(name);
            if (this.files.size() > 10000) throw new IOException("Too many project assets");
            return;
        }
        List<String> children = this.assets.list(name);
        if (children.isEmpty() && required) throw new IOException("Missing project asset: " + name);
        for (String child : children) this.add(child, true);
    }
}
