package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The formats of the game whose vertices have no room for the place of the holes (a glint, a plain color), with that room at the end: what a program knows of a vertex is where it always was. It goes in
 * the element of the overlay, so who writes a quad does not know either, and the program is given that attribute with the holes ({@link HoleSourcePatch#vertex}). Render thread only.
 */
public final class PlacedFormats
{
    private static final List<VertexFormat> ROOMLESS = List.of(DefaultVertexFormat.POSITION_TEX, DefaultVertexFormat.POSITION_COLOR, DefaultVertexFormat.POSITION, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR, DefaultVertexFormat.BLOCK);
    private static final Map<VertexFormat, VertexFormat> PLACED = new ConcurrentHashMap<>();

    private PlacedFormats()
    {}

    /** @return whether a format has no room for the place, and there is one that has. A shader pack needs more of the vertices of a block than the game writes, and only gets it in the format of the game */
    static boolean isRoomless(VertexFormat format)
    {
        return format != null && ROOMLESS.contains(format) && !(format.equals(DefaultVertexFormat.BLOCK) && BBSRendering.isIrisShadersEnabled());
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
        return format != null && PLACED.containsValue(format);
    }

    private static VertexFormat withRoom(VertexFormat format)
    {
        VertexFormat.Builder builder = VertexFormat.builder(format.getStepRate());

        for (VertexFormatElement element : format.getElements())
        {
            builder.addAttribute(element.name(), spaceOf(format, element), element.format());
        }

        return builder.addAttribute(HoleSources.OVERLAY, GpuFormat.RG16_SINT).build();
    }

    /** The bytes from an element to the next one, or to the end. */
    private static int spaceOf(VertexFormat format, VertexFormatElement element)
    {
        int next = format.getVertexSize();

        for (VertexFormatElement each : format.getElements())
        {
            next = each.offset() > element.offset() ? Math.min(next, each.offset()) : next;
        }

        return next - element.offset();
    }
}
