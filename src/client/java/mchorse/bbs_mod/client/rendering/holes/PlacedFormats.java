package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.render.VertexFormats;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The formats of the game whose vertices have no room for the place of the holes (a glint, a plain color), with that room at the end: what a program knows of a vertex is where it always was. It goes in
 * the element of the overlay, so who writes a quad does not know either, and the program takes it from an attribute of its own ({@link HoleSourcePatch#PLACE}). Render thread only.
 */
public final class PlacedFormats
{
    private static final List<VertexFormat> ROOMLESS = List.of(VertexFormats.POSITION_TEXTURE, VertexFormats.POSITION_COLOR, VertexFormats.POSITION, VertexFormats.POSITION_TEXTURE_LIGHT_COLOR, VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL);
    private static final Map<VertexFormat, VertexFormat> PLACED = new HashMap<>();

    private PlacedFormats()
    {}

    /** @return whether a format has no room for the place, and there is one that has. A shader pack needs more of the vertices of a block than the game writes, and only gets it in the format of the game */
    static boolean isRoomless(VertexFormat format)
    {
        return ROOMLESS.contains(format) && !(format.equals(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL) && BBSRendering.isIrisShadersEnabled());
    }

    /** @return the same with room for the place, or itself when it has it already or there is none */
    public static VertexFormat of(VertexFormat format)
    {
        if (!isRoomless(format))
        {
            return format;
        }

        return PLACED.computeIfAbsent(format, PlacedFormats::withRoom);
    }

    /** Whether it is one of these: all its vertices have to be given an overlay. */
    public static boolean isPlaced(VertexFormat format)
    {
        return PLACED.containsValue(format);
    }

    private static VertexFormat withRoom(VertexFormat format)
    {
        VertexFormat.Builder builder = VertexFormat.builder();

        for (VertexFormatElement element : format.getElements())
        {
            builder.add(format.getElementName(element), element);

            if (paddingAfter(format, element) > 0)
            {
                builder.padding(paddingAfter(format, element));
            }
        }

        return builder.add(HoleSources.OVERLAY, VertexFormatElement.UV1).build();
    }

    /** The bytes between an element and the next one, or the end. */
    private static int paddingAfter(VertexFormat format, VertexFormatElement element)
    {
        int end = format.getOffset(element) + element.byteSize();
        int next = format.getVertexSize();

        for (VertexFormatElement each : format.getElements())
        {
            next = format.getOffset(each) >= end ? Math.min(next, format.getOffset(each)) : next;
        }

        return next - end;
    }

    /** Gives the attribute of the place what the vertices of a buffer have in the overlay, in the vertex array that is bound. */
    public static void connect(VertexFormat format, int buffer)
    {
        int array = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL20.glEnableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), format.getOffset(VertexFormatElement.UV1));
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, array);
    }
}
