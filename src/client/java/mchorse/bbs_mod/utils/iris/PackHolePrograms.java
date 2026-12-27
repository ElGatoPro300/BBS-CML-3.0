package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Puts the holes of a dissolve into the programs of a shader pack that draw the blocks of a form, its shadow too, as {@link HoleSourcePatch} does with the ones of the game. */
public final class PackHolePrograms
{
    private static final List<String> NAMES = List.of("entities_", "block_entity", "be_translucent", "shadow_entities_cutout", "shadow_block");
    /** What Iris calls the overlay of a vertex. */
    private static final String OVERLAY = "iris_UV1";

    private PackHolePrograms()
    {}

    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        if (sources == null || name == null || NAMES.stream().noneMatch(name::startsWith) || !isPlain(sources))
        {
            return sources;
        }

        String vertex = sources.get(PatchShaderType.VERTEX);
        String patched = HoleSourcePatch.vertex(vertex, OVERLAY);

        if (patched.equals(vertex))
        {
            return sources;
        }

        Map<PatchShaderType, String> result = new EnumMap<>(sources);

        result.put(PatchShaderType.VERTEX, patched);
        result.put(PatchShaderType.FRAGMENT, HoleSourcePatch.fragment(sources.get(PatchShaderType.FRAGMENT)));

        return result;
    }

    /** What goes from the vertices to the pixels would be lost in a stage between them. */
    private static boolean isPlain(Map<PatchShaderType, String> sources)
    {
        return sources.get(PatchShaderType.VERTEX) != null && sources.get(PatchShaderType.FRAGMENT) != null
            && sources.get(PatchShaderType.GEOMETRY) == null && sources.get(PatchShaderType.TESS_CONTROL) == null && sources.get(PatchShaderType.TESS_EVAL) == null;
    }
}
