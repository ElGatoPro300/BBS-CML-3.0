package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;
import mchorse.bbs_mod.utils.iris.PackHolePrograms;

import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ShaderType;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells which programs can leave out the holes of a dissolve ({@link HoleSourcePatch}), whoever brings them: the game, the mod, another mod or a resource pack. The ones that draw with no holes stay as
 * they are: what has them is drawn with a copy of the pipeline, whose sources have names of their own ({@link #holed}) and are made from the ones it copies as they are asked for.
 */
public final class HoleSources
{
    /** The names the attributes have in the programs. */
    static final String OVERLAY = "UV1";
    static final String LIGHT = "UV2";
    /** It has the marks of the cubes in the overlay, and no use for the light. */
    private static final String MASK = "outline_mask";
    private static final String HOLED = "holes/";
    /** The programs that did not load with the holes: what they draw is whole. */
    private static final Set<String> BROKEN = ConcurrentHashMap.newKeySet();

    private HoleSources()
    {}

    /**
     * @return the attribute that has room for the place of a vertex in what a program draws, or {@code null} when it does not draw forms. A text has no overlay; it takes its light, and it shares some
     * programs with the rest.
     */
    public static String slotOf(VertexFormat format)
    {
        if (format != null && format.contains(OVERLAY))
        {
            return OVERLAY;
        }

        return DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP.equals(format) || BBSRendering.isIrisLoaded() && IrisFormPipelines.isTextFormat(format) ? LIGHT : null;
    }

    /** @return the attribute the place of a vertex goes in for what is drawn now with a pipeline, or {@code null} when it does not leave the holes out: then it is drawn whole */
    public static String slotOf(RenderPipeline pipeline)
    {
        RenderPipeline drawn = BBSRendering.resolveImmediatePipeline(pipeline);

        if (drawn == null || drawn.getVertexFormatBindings().isEmpty())
        {
            return null;
        }

        VertexFormat format = drawn.getVertexFormatBinding(0);

        if (BBSRendering.isIrisLoaded() && RenderPearlDraw.isPackDraw(drawn))
        {
            String slot = PackHolePrograms.slotOf(drawn);

            return slot != null && format.contains(slot) ? slot : null;
        }

        return isBroken(drawn) ? null : ownSlotOf(drawn);
    }

    /** @return the one for its own program, whether a shader pack draws it now or not */
    public static String ownSlotOf(RenderPipeline pipeline)
    {
        VertexFormat format = pipeline.getVertexFormatBinding(0);

        if (pipeline.getShaders().get(ShaderType.FRAGMENT).getPath().endsWith(MASK))
        {
            return format.contains(LIGHT) ? LIGHT : null;
        }

        return slotOf(format);
    }

    private static String programOf(RenderPipeline pipeline)
    {
        return pipeline.getShaders().get(ShaderType.VERTEX) + " " + pipeline.getShaders().get(ShaderType.FRAGMENT);
    }

    public static boolean isBroken(RenderPipeline pipeline)
    {
        return BROKEN.contains(programOf(pipeline));
    }

    /** The program of a pipeline did not load with the holes. */
    public static void failed(RenderPipeline pipeline)
    {
        BROKEN.add(programOf(pipeline));
    }

    /** The programs are about to be loaded again, maybe from another resource pack. */
    public static void retry()
    {
        BROKEN.clear();
    }

    /** @return the name of the source of a shader with the holes in it */
    public static Identifier holed(Identifier shader, String slot)
    {
        return Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, HOLED + (slot.equals(LIGHT) ? "light/" : "overlay/") + shader.getNamespace() + "/" + shader.getPath());
    }

    /** @return the shader a name of {@link #holed} was made from, or {@code null} for any other one */
    public static Identifier wholeOf(Identifier shader)
    {
        if (!shader.getNamespace().equals(BBSMod.MOD_ID) || !shader.getPath().startsWith(HOLED))
        {
            return null;
        }

        String[] parts = shader.getPath().split("/", 4);

        return Identifier.fromNamespaceAndPath(parts[2], parts[3]);
    }

    /**
     * @param shader a name of {@link #holed}
     * @param source the one of the shader it was made from
     */
    public static String patch(Identifier shader, ShaderType type, String source)
    {
        if (source == null)
        {
            return null;
        }

        String slot = shader.getPath().startsWith(HOLED + "light/") ? LIGHT : OVERLAY;

        return type == ShaderType.VERTEX ? HoleSourcePatch.vertex(source, slot, true) : type == ShaderType.FRAGMENT ? HoleSourcePatch.fragment(source, true) : source;
    }
}
