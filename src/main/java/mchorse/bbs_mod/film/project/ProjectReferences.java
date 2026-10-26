package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Rewrites only references whose files are present in this package. */
public final class ProjectReferences
{
    private ProjectReferences()
    {}

    public static void remap(BaseType data, Map<String, String> paths)
    {
        remap(data, paths, null, null);
    }

    public static void remap(BaseType data, Map<String, String> paths, String sourceFile, String targetFile)
    {
        if (data.isMap())
        {
            MapType map = data.asMap();
            for (String key : List.copyOf(map.keys()))
            {
                BaseType child = map.get(key);
                if (child.isString()) map.putString(key, reference(key, child.asString(), paths, sourceFile, targetFile));
                else remap(child, paths, sourceFile, targetFile);
            }
        }
        else if (data.isList())
        {
            ListType list = data.asList();
            for (int i = 0; i < list.size(); i++)
            {
                BaseType child = list.get(i);
                if (child.isString())
                {
                    list.remove(i);
                    list.add(i, new StringType(reference("", child.asString(), paths, sourceFile, targetFile)));
                }
                else remap(child, paths, sourceFile, targetFile);
            }
        }
    }

    private static String reference(String key, String value, Map<String, String> paths, String sourceFile, String targetFile)
    {
        if (key.equals("name") || key.equals("description") || key.equals("thumbnail") || key.equals("uuid")) return value;
        if (value.startsWith("assets:")) return "assets:" + paths.getOrDefault(value.substring(7), value.substring(7));
        if (key.equals("structure_file")) return paths.getOrDefault(value, value);
        String prefix = key.equals("model") ? "models/" : key.equals("effect") ? "particles/" : null;
        if (prefix != null)
        {
            String source = prefix + value + (key.equals("effect") ? ".json" : "");
            if (key.equals("effect") && paths.containsKey(source))
            {
                String target = paths.get(source);
                return target.substring(prefix.length(), target.length() - 5);
            }
            for (Map.Entry<String, String> entry : paths.entrySet())
            {
                if (key.equals("model") && entry.getKey().startsWith(source + "/"))
                {
                    return entry.getValue().substring(prefix.length(), entry.getValue().length() - entry.getKey().length() + source.length());
                }
            }
        }
        if (sourceFile != null && !value.isEmpty() && !value.contains(":") && !value.startsWith("#"))
        {
            Path sourceParent = Path.of(sourceFile).getParent();
            String candidate = (sourceParent == null ? Path.of(value) : sourceParent.resolve(value))
                .normalize().toString().replace('\\', '/');
            String mapped = paths.get(candidate);
            if (mapped != null)
            {
                return Path.of(targetFile).getParent().relativize(Path.of(mapped)).toString().replace('\\', '/');
            }
        }
        return value;
    }
}
