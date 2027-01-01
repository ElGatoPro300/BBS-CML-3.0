package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.VertexBufferAccessor;
import mchorse.bbs_mod.platform.VertexElements;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import com.google.common.collect.ImmutableMap;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The formats of the game whose vertices have no room for the place of the holes (a glint, a plain color), with that room at the end: what a program knows of a vertex is where it always was. It goes in
 * the element of the overlay, and the program takes it from an attribute of its own ({@link HoleSourcePatch#PLACE}). Render thread only.
 *
 * <p>In 1.20.4 a vertex is written in the order of its format, so who writes one of these gives the overlay the last. Two formats with the same elements in another order are equal there too, so
 * they are told apart by which one they are.</p>
 */
public final class PlacedFormats
{
    private static final List<VertexFormat> ROOMLESS = List.of(DefaultVertexFormat.POSITION_TEX, DefaultVertexFormat.POSITION_COLOR, DefaultVertexFormat.POSITION, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR, DefaultVertexFormat.BLOCK);
    private static final Map<VertexFormat, VertexFormat> PLACED = new IdentityHashMap<>();
    /** The format of the game each one of them comes from. */
    private static final Map<VertexFormat, VertexFormat> SOURCES = new IdentityHashMap<>();
    /** The ones whose vertices give their place to the attribute. */
    private static final Set<VertexFormat> CONNECTED = Collections.newSetFromMap(new IdentityHashMap<>());

    private PlacedFormats()
    {}

    /** @return whether a format has no room for the place, and there is one that has. A shader pack needs more of the vertices of a block than the game writes, and only gets it in the format of the game */
    static boolean isRoomless(VertexFormat format)
    {
        return ROOMLESS.stream().anyMatch((each) -> each == format) && !(format == DefaultVertexFormat.BLOCK && BBSRendering.isIrisShadersEnabled());
    }

    /** @return the same with room for the place, or itself when it has it already or there is none */
    public static VertexFormat of(VertexFormat format)
    {
        if (!isRoomless(format))
        {
            return format;
        }

        VertexFormat placed = PLACED.computeIfAbsent(format, PlacedFormats::withRoom);

        SOURCES.put(placed, format);
        connect(placed);

        return placed;
    }

    /** Whether it is one of these: all its vertices have to be given an overlay, after all the rest. */
    public static boolean isPlaced(VertexFormat format)
    {
        return SOURCES.containsKey(format);
    }

    /** @return the format of the game one of these comes from, or itself when it is not one of them */
    public static VertexFormat sourceOf(VertexFormat format)
    {
        return SOURCES.getOrDefault(format, format);
    }

    private static VertexFormat withRoom(VertexFormat format)
    {
        ImmutableMap.Builder<String, VertexFormatElement> elements = ImmutableMap.builder();

        /* What fills the space between two of them is one more */
        for (int i = 0; i < format.getElements().size(); i++)
        {
            elements.put(format.getElementAttributeNames().get(i), format.getElements().get(i));
        }

        return new VertexFormat(elements.put(HoleSources.OVERLAY, DefaultVertexFormat.ELEMENT_UV1).build());
    }

    /** Gives the attribute of the place what the vertices of a format have in the overlay. The game draws all of them from one buffer, so it is done once. */
    static void connect(VertexFormat format)
    {
        if (!format.getElements().contains(DefaultVertexFormat.ELEMENT_UV1) || !CONNECTED.add(format))
        {
            return;
        }

        int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int array = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        VertexBuffer buffer = format.getImmediateDrawVertexBuffer();

        /* It says too that the last buffer is not the one of the last draw any more */
        buffer.bind();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, ((VertexBufferAccessor) buffer).bbs$id());
        GL20.glEnableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), VertexElements.offset(format, DefaultVertexFormat.ELEMENT_UV1));
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, array);
    }

    /** Whether the quads of a layer are drawn from the farthest to the closest. */
    static boolean isSorted(RenderType layer)
    {
        return layer.sortOnUpload;
    }
}
