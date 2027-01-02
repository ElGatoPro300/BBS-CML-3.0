package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisPipelines;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Puts the holes of a dissolve into the programs of a shader pack that draw the blocks of a form and its texts, their shadows too, as {@link HoleSourcePatch} does with the ones of the game. */
public final class PackHolePrograms
{
    private static final List<String> NAMES = List.of("entities_", "block_entity", "be_translucent", "shadow_entities_cutout", "shadow_block");
    private static final List<String> TEXTS = List.of("text", "text_intensity", "text_be", "text_intensity_be", "shadow_text", "shadow_text_intensity");
    /** They have neither an overlay nor a light: a glint, a color and a flash. Their vertices are given an overlay for the place ({@link PlacedFormats}). */
    private static final List<String> ROOMLESS = List.of("glint", "basic_color", "shadow_basic_color", "lightning", "shadow_lightning");
    /** What Iris calls the overlay of a vertex, and its light. */
    private static final String OVERLAY = "iris_UV1";
    private static final String LIGHT = "iris_UV2";

    /** The programs of the pack that took the holes, with the attribute each one has for the place. */
    private static final Map<String, String> PATCHED = new ConcurrentHashMap<>();

    /** @return the attribute the program of the pack takes the place from for a pipeline, or {@code null} when it did not take the holes */
    public static String slotOf(RenderPipeline pipeline)
    {
        return Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline shaders && IrisPipelines.getPipeline(shaders, pipeline) instanceof ShaderKey key ? PATCHED.get(key.getName()) : null;
    }

    private PackHolePrograms()
    {}

    public static Map<PatchShaderType, String> patch(String name, Map<PatchShaderType, String> sources)
    {
        if (name != null)
        {
            PATCHED.remove(name);
        }

        boolean text = TEXTS.contains(name);

        if (sources == null || name == null || !text && !ROOMLESS.contains(name) && NAMES.stream().noneMatch(name::startsWith) || !isPlain(sources))
        {
            return sources;
        }

        String vertex = sources.get(PatchShaderType.VERTEX);
        String patched = HoleSourcePatch.vertex(vertex, text ? LIGHT : OVERLAY, false);

        if (patched.equals(vertex))
        {
            return sources;
        }

        Map<PatchShaderType, String> result = new EnumMap<>(sources);

        result.put(PatchShaderType.VERTEX, patched);
        result.put(PatchShaderType.FRAGMENT, HoleSourcePatch.fragment(sources.get(PatchShaderType.FRAGMENT), false));

        PATCHED.put(name, text ? "UV2" : "UV1");

        return result;
    }

    /** What goes from the vertices to the pixels would be lost in a stage between them. */
    private static boolean isPlain(Map<PatchShaderType, String> sources)
    {
        return sources.get(PatchShaderType.VERTEX) != null && sources.get(PatchShaderType.FRAGMENT) != null
            && sources.get(PatchShaderType.GEOMETRY) == null && sources.get(PatchShaderType.TESS_CONTROL) == null && sources.get(PatchShaderType.TESS_EVAL) == null;
    }
}
