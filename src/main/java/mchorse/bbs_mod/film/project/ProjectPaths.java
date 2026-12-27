package mchorse.bbs_mod.film.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Archive paths are portable relative names, never OS paths or links outside the asset root. */
public final class ProjectPaths
{
    private ProjectPaths()
    {}

    public static String validate(String name) throws IOException
    {
        if (name.isEmpty() || name.startsWith("/") || name.contains("\\") || name.contains(":"))
        {
            throw new IOException("Invalid project path: " + name);
        }
        for (String part : name.split("/", -1))
        {
            if (part.equals("..") || part.equals(".") || part.isEmpty())
            {
                throw new IOException("Invalid project path: " + name);
            }
        }
        return name;
    }

    public static Path resolve(Path root, String name) throws IOException
    {
        Path base = root.toAbsolutePath().normalize();
        Path result = base.resolve(validate(name)).normalize();
        Path ancestor = result;
        while (!Files.exists(ancestor) && ancestor.getParent() != null)
        {
            ancestor = ancestor.getParent();
        }
        if (!result.startsWith(base) || !ancestor.toRealPath().startsWith(base.toRealPath()))
        {
            throw new IOException("Project path escapes its root: " + name);
        }
        return result;
    }

    /** Arbitrary JSON strings are only candidates, never guaranteed file paths. */
    public static Path relativeCandidate(Path parent, String value)
    {
        for (int i = 0; i < value.length(); i++)
        {
            char character = value.charAt(i);
            if (character < 32 || "<>:\"|?*".indexOf(character) >= 0) return null;
        }
        try
        {
            Path candidate = parent.resolve(value).normalize();
            return candidate.toString().isEmpty() || candidate.isAbsolute() || candidate.startsWith("..") ? null : candidate;
        }
        catch (InvalidPathException invalid)
        {
            return null;
        }
    }

    public static String imported(String name, String namespace) throws IOException
    {
        validate(name);
        validate(namespace);
        int slash = name.indexOf('/');
        /* Fonts are only read from the folder itself, so theirs is a name and not a subfolder */
        if (name.startsWith("fonts/") && name.indexOf('/', slash + 1) < 0) return "fonts/" + namespace + "_" + name.substring(slash + 1);
        return slash < 0 ? "imported_projects/" + namespace + "/" + name
            : name.substring(0, slash) + "/imported_projects/" + namespace + "/" + name.substring(slash + 1);
    }
}
