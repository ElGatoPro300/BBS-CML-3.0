package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Puts the holes of a dissolve into the programs of a shader pack that draw the blocks of a form and its texts, their shadows too, as {@link HoleSourcePatch} does with the ones of the game. */
public final class PackHolePrograms
{
    private static final List<String> NAMES = List.of("entities_", "block_entity", "be_translucent", "shadow_entities_cutout", "shadow_block");
    private static final List<String> TEXTS = List.of("text", "text_intensity", "text_be", "text_intensity_be", "shadow_text", "shadow_text_intensity");
    /** They have neither an overlay nor a light: a glint, a color and a flash. They are given the places in an attribute of their own ({@link HoleSourcePatch#PLACE}). */
    private static final List<String> ROOMLESS = List.of("glint", "basic_color", "shadow_basic_color", "lightning", "shadow_lightning");
    /** What Iris calls the overlay of a vertex, and its light. */
    private static final String OVERLAY = "iris_UV1";
    private static final String LIGHT = "iris_UV2";

    private PackHolePrograms()
    {}

    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        boolean text = TEXTS.contains(name);

        if (sources == null || name == null || !text && !ROOMLESS.contains(name) && NAMES.stream().noneMatch(name::startsWith) || !isPlain(sources))
        {
            return sources;
        }

        String vertex = sources.get(PatchShaderType.VERTEX);
        String patched = HoleSourcePatch.vertex(vertex, text ? LIGHT : ROOMLESS.contains(name) ? HoleSourcePatch.PLACE : OVERLAY);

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
