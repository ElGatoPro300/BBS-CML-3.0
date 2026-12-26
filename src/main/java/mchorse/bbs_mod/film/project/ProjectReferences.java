package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.types.BaseType;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Rewrites only references whose files are present in this package. */
public final class ProjectReferences
{
    private ProjectReferences()
    {}

    public static void remapFilm(BaseType film, Map<String, String> paths) throws IOException
    {
        ProjectReferenceWalker.walk(film, true, (role, value) -> ProjectReferenceFiles.relocate(role, value, paths));
    }

    public static void remapAsset(BaseType data, Map<String, String> paths, String sourceFile, String targetFile) throws IOException
    {
        ProjectReferenceWalker.walk(data, false, (role, value) ->
        {
            String result = ProjectReferenceFiles.relocate(role, value, paths);

            /* A model or an effect that is not in the package can still be the name of a file next to this one */
            return result.equals(value) && role != ReferenceRole.ASSET ? relative(value, paths, sourceFile, targetFile) : result;
        });
    }

    private static String relative(String value, Map<String, String> paths, String sourceFile, String targetFile)
    {
        Path candidate = ProjectPaths.relativeCandidate(Path.of(sourceFile).resolveSibling(""), value);
        String mapped = candidate == null ? null : paths.get(candidate.toString().replace('\\', '/'));

        return mapped == null ? value : Path.of(targetFile).getParent().relativize(Path.of(mapped)).toString().replace('\\', '/');
    }
}
