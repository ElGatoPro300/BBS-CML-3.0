package mchorse.bbs_mod.client.rendering.holes;

import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;

import com.mojang.blaze3d.shaders.CompiledShader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.Set;

/** Gives the sources of the programs that draw a form with the holes in them ({@link HoleSourcePatch}), whoever brings them: the game, the mod, another mod or a resource pack. */
public final class HoleSources
{
    /** The names the attributes have in the programs. */
    static final String OVERLAY = "UV1";
    static final String LIGHT = "UV2";
    private static final String MASK = "outline_mask";
    /**
     * The programs that draw parts of a form and have nothing in their vertices that can give them the place: the glints of the game, its blocks that move, what some mobs and blocks bring, and the
     * click on an image with no light. The solid blocks go with the ones that are cut out ({@link PlacedLayer}), as leaving pixels out makes the ones of the world slower.
     */
    private static final Set<String> ROOMLESS = Set.of(
        "rendertype_glint", "rendertype_glint_translucent", "rendertype_entity_glint", "rendertype_entity_glint_direct", "rendertype_armor_entity_glint", "rendertype_cutout", "rendertype_cutout_mipped",
        "rendertype_translucent_moving_block", "rendertype_beacon_beam", "rendertype_lightning", "rendertype_end_portal", "picker_billboard_no_shading"
    );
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
        if (format.getElementAttributeNames().contains(OVERLAY))
        {
            return OVERLAY;
        }

        return format.equals(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP) ? LIGHT : null;
    }

    /** @return the same for a program: some take it from an attribute of its own ({@link HoleSourcePatch#PLACE}). The one of the mask of an outline has the marks of the cubes in the overlay */
    public static String slotOf(ShaderProgram key)
    {
        String path = key.configId().getPath();
        String program = path.substring(path.lastIndexOf('/') + 1);

        return program.endsWith(MASK) || ROOMLESS.contains(program) ? HoleSourcePatch.PLACE : slotOf(key.vertexFormat());
    }

    /** @return what tells apart the sources that were given the holes in an attribute from the same ones with others */
    public static ShaderDefines mark(String slot)
    {
        return ShaderDefines.builder().define("BBS_HOLES_" + slot).build();
    }

    /** @param slot the one of the program that is being loaded */
    public static String patch(String source, CompiledShader.Type type, String slot)
    {
        return source.contains(IRIS) ? source : type == CompiledShader.Type.VERTEX ? HoleSourcePatch.vertex(source, slot) : HoleSourcePatch.fragment(source);
    }
}
