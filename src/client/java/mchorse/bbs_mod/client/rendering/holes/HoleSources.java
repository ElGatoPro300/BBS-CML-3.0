package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.ShaderDefines;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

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
        String path = pipeline.getFragmentShader().getPath();

        return path.endsWith(MASK) || path.endsWith(FLAT_PICKER) || PlacedFormats.isPlaced(pipeline.getVertexFormatBinding(0)) ? HoleSourcePatch.PLACE : slotOf(pipeline.getVertexFormatBinding(0));
    }

    /** @return what tells apart the sources that were given the holes in an attribute from the same ones with others */
    public static ShaderDefines mark(String slot)
    {
        return ShaderDefines.builder().define("BBS_HOLES_" + slot).build();
    }

    /** @param slot the one of the program that is being loaded */
    public static String patch(String source, ShaderType type, String slot)
    {
        return source.contains(IRIS) ? source : type == ShaderType.VERTEX ? HoleSourcePatch.vertex(source, slot) : HoleSourcePatch.fragment(source);
    }
}
