package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Gives the sources of the programs that draw a form with the holes in them ({@link HoleSourcePatch}), whoever brings them: the game, the mod, another mod or a resource pack. */
public final class HoleSources
{
    /** The names the attributes have in the programs. */
    static final String OVERLAY = "UV1";
    static final String LIGHT = "UV2";
    private static final String MASK = "outline_mask";
    /** The click on an image with no light: it has nothing in its vertices that can give it the place. */
    private static final String FLAT_PICKER = "picker_billboard_no_shading";
    /** What Iris makes of a shader pack is full of names of its own; it is patched where its other stages are known. */
    private static final String IRIS = "iris_";

    /** What the engine calls the attributes in the sources it writes again. */
    private static final String INPUT = "_vert_input_%02d";
    /** The attribute with the place for each program with holes, by the name of its pipeline. They are found in the thread that reads the sources, and used in the one of the game. */
    private static final Map<String, String> SLOTS = new ConcurrentHashMap<>();

    private static boolean looked;

    private HoleSources()
    {}

    /** Finds out what the graphics card has, before the first program is given its holes. */
    public static void look()
    {
        if (!looked)
        {
            looked = true;
            HoleSourcePatch.limitTextures(GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS));
        }
    }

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

    /** @return the element of the vertices that has the place, which is the overlay or, when they have none, the light; {@code null} when they have neither */
    public static VertexFormatElement placeOf(VertexFormat format)
    {
        return format.contains(OVERLAY) ? format.getElement(OVERLAY) : format.contains(LIGHT) ? format.getElement(LIGHT) : null;
    }

    /**
     * @return the same for what a pipeline draws. The ones of the mod with room for the place ({@link PlacedFormats}) take it from an attribute of their own ({@link HoleSourcePatch#PLACE}), and so does
     * the mask of an outline, which has the marks of the cubes in the overlay. The pipelines of the game that have no room keep their program as it is: they draw the world too
     */
    public static String slotOf(RenderPipeline pipeline)
    {
        String path = pipeline.getShaders().get(ShaderType.FRAGMENT).getPath();

        return path.endsWith(MASK) || path.endsWith(FLAT_PICKER) || PlacedFormats.isPlaced(pipeline.getVertexFormatBinding(0)) ? HoleSourcePatch.PLACE : slotOf(pipeline.getVertexFormatBinding(0));
    }

    /**
     * Finds the attribute that has the place in the program of a pipeline, by where the engine reads it from. One that its program does not use, or that is only for the holes, is read in the last one.
     *
     * @param info what the engine is about to load for the pipeline
     */
    public static BackendRenderPipeline.CreateInfo prepare(RenderPipeline pipeline, BackendRenderPipeline.CreateInfo info)
    {
        VertexFormat format = pipeline.getVertexFormatBindings().isEmpty() ? null : pipeline.getVertexFormatBinding(0);
        String slot = format == null ? null : slotOf(pipeline);
        VertexFormatElement place = slot == null ? null : placeOf(format);

        SLOTS.remove(info.name());

        if (slot == null)
        {
            return info;
        }

        if (place != null && !slot.equals(HoleSourcePatch.PLACE))
        {
            for (BackendRenderPipeline.CreateInfo.AttribBinding attribute : info.attribBindings())
            {
                if (attribute.bufferSlot() == 0 && attribute.offset() == place.offset())
                {
                    SLOTS.put(info.name(), String.format(Locale.ROOT, INPUT, attribute.location()));

                    return info;
                }
            }
        }

        SLOTS.put(info.name(), HoleSourcePatch.PLACE);

        if (place == null)
        {
            return info;
        }

        List<BackendRenderPipeline.CreateInfo.AttribBinding> attributes = new ArrayList<>(info.attribBindings());

        attributes.add(new BackendRenderPipeline.CreateInfo.AttribBinding(0, HoleSourcePatch.PLACE_LOCATION, place.offset(), place.format()));

        return new BackendRenderPipeline.CreateInfo(
            info.name(), info.shaders(), info.vertexBuffers(), attributes, info.uniforms(), info.pushConstantsSize(), info.depthStencilState(), info.polygonMode(), info.cull(),
            info.colorTargetStates(), info.primitiveTopology()
        );
    }

    /** @return the sources with the holes, or the same map when they are not for them */
    public static Map<BackendRenderPipeline.CreateInfo.Shader, String> patch(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> sources)
    {
        String slot = SLOTS.get(info.name());

        if (slot == null || sources == null)
        {
            return sources;
        }

        look();

        Map<BackendRenderPipeline.CreateInfo.Shader, String> patched = new HashMap<>(sources);

        patched.replaceAll((shader, source) -> source == null || source.contains(IRIS) ? source
            : shader.module().type() == ShaderType.VERTEX ? HoleSourcePatch.vertex(source, slot) : HoleSourcePatch.fragment(source));

        return patched;
    }
}
