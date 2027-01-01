package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.VertexBufferAccessor;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The formats of the game whose vertices have no room for the place of the holes (a glint, a plain color), with that room at the end: what a program knows of a vertex is where it always was. It goes in
 * the element of the overlay, so who writes a quad does not know either, and the program takes it from an attribute of its own ({@link HoleSourcePatch#PLACE}). Render thread only.
 */
public final class PlacedFormats
{
    private static final List<VertexFormat> ROOMLESS = List.of(DefaultVertexFormat.POSITION_TEX, DefaultVertexFormat.POSITION_COLOR, DefaultVertexFormat.POSITION, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR, DefaultVertexFormat.BLOCK);
    private static final Map<VertexFormat, VertexFormat> PLACED = new HashMap<>();
    /** The ones whose vertices give their place to the attribute. */
    private static final Set<VertexFormat> CONNECTED = new HashSet<>();

    private PlacedFormats()
    {}

    /** @return whether a format has no room for the place, and there is one that has. A shader pack needs more of the vertices of a block than the game writes, and only gets it in the format of the game */
    static boolean isRoomless(VertexFormat format)
    {
        return ROOMLESS.contains(format) && !(format.equals(DefaultVertexFormat.BLOCK) && BBSRendering.isIrisShadersEnabled());
    }

    /** @return the same with room for the place, or itself when it has it already or there is none */
    public static VertexFormat of(VertexFormat format)
    {
        if (!isRoomless(format))
        {
            return format;
        }

        VertexFormat placed = PLACED.computeIfAbsent(format, PlacedFormats::withRoom);

        connect(placed);

        return placed;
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
            builder.padding(paddingAfter(format, element));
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

    /** Gives the attribute of the place what the vertices of a format have in the overlay. The game draws all of them from one buffer, so it is done once. */
    static void connect(VertexFormat format)
    {
        if (!format.contains(VertexFormatElement.UV1) || !CONNECTED.add(format))
        {
            return;
        }

        int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int array = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        VertexBuffer buffer = format.getImmediateDrawVertexBuffer();

        /* It says too that the last buffer is not the one of the last draw any more */
        buffer.bind();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, ((VertexBufferAccessor) buffer).bbs$vertices().handle);
        GL20.glEnableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), format.getOffset(VertexFormatElement.UV1));
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, array);
    }

    /** @return the format the vertices of one of these are written as, which here is itself: they are written in any order */
    public static VertexFormat sourceOf(VertexFormat format)
    {
        return format;
    }

    /** Whether the quads of a layer are drawn from the farthest to the closest. */
    static boolean isSorted(RenderType layer)
    {
        return layer.sortOnUpload();
    }
}
