package mchorse.bbs_mod.client.rendering.holes;

import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.util.Identifier;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Gives the sources of the programs that draw a form with the holes in them ({@link HoleSourcePatch}), whoever brings them: the game, the mod, another mod or a resource pack. */
public final class HoleSources
{
    /** The names the attributes have in the programs. */
    static final String OVERLAY = "UV1";
    static final String LIGHT = "UV2";
    private static final String MASK = "outline_mask";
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
        if (format.getAttributeNames().contains(OVERLAY))
        {
            return OVERLAY;
        }

        return format.equals(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT) ? LIGHT : null;
    }

    /** @return the same for a program: the one of the mask of an outline has the marks of the cubes in the overlay */
    public static String slotOf(VertexFormat format, String program)
    {
        return program.endsWith(MASK) ? HoleSourcePatch.PLACE : slotOf(format);
    }

    /** @param slot the one of the program that is being loaded */
    public static ResourceFactory of(ResourceFactory factory, String slot)
    {
        return (id) -> factory.getResource(id).map((resource) -> patched(id, resource, slot));
    }

    private static Resource patched(Identifier id, Resource resource, String slot)
    {
        boolean vertex = id.getPath().endsWith(".vsh");

        if (!vertex && !id.getPath().endsWith(".fsh"))
        {
            return resource;
        }

        try (InputStream stream = resource.getInputStream())
        {
            String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            String patched = source.contains(IRIS) ? source : vertex ? HoleSourcePatch.vertex(source, slot) : HoleSourcePatch.fragment(source);

            return patched.equals(source) ? resource : new Resource(resource.getPack(), () -> new ByteArrayInputStream(patched.getBytes(StandardCharsets.UTF_8)));
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }
}
