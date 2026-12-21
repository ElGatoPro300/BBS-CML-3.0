package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.modifiers.outline.OutlineScreenGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * The custom gradients of the styles of a frame as a float texture, one row per style id (the row {@code id - 1}), for the composition pass
 * that colors the outline from the style it selects. A row is {@link #WIDTH} texels of four floats: the axis ({@code cos}, {@code sin}), the
 * cycles and the offset; then the count of colors; then {@link OutlineGradient#MAX_STOPS} colors (rgba); then their positions (in the red); then the
 * <b>frame</b>: a flag (1 when the form gave one) and the bottom and the top of the box of the model of the form on the screen, at its center (u, v), so the gradient lies on the
 * form (from its bottom to its top along the axis, repeating beyond) and not on the whole screen.
 * One texture is kept and written again each frame that has a gradient; the draws of the outline run on the render thread, one after the other.
 */
final class OutlineGradientRows implements AutoCloseable
{
    /** The texels of a row: the axis, the count, the colors and the positions. */
    static final int WIDTH = 2 + OutlineGradient.MAX_STOPS * 2 + 1 + 2;

    private final List<OutlineScreenGradient> rows = new ArrayList<>();
    /** The frame of each style id (bottom and top as u, v pairs), or {@code null}. */
    private final List<float[]> frames = new ArrayList<>();
    private int texture;
    private Texture gpuTexture;

    /** Sets the gradient of a style id ({@code null} or an inactive one is a row nothing reads). */
    void set(int id, OutlineScreenGradient gradient)
    {
        while (this.rows.size() < id)
        {
            this.rows.add(null);
        }

        this.rows.set(id - 1, gradient != null && gradient.active() ? gradient : null);
    }

    /** Sets the frame of a style id: the eight corners of the box of its form on the screen, as 4 numbers (u, v of the bottom, u, v of the top). */
    void setFrame(int id, float[] corners)
    {
        while (this.frames.size() < id)
        {
            this.frames.add(null);
        }

        this.frames.set(id - 1, corners);
    }

    /** The frame of a style id, or {@code null}. */
    float[] frameOf(int id)
    {
        return id >= 1 && id <= this.frames.size() ? this.frames.get(id - 1) : null;
    }

    boolean isEmpty()
    {
        for (OutlineScreenGradient row : this.rows)
        {
            if (row != null)
            {
                return false;
            }
        }

        return true;
    }

    void clear()
    {
        this.rows.clear();
        this.frames.clear();
    }

    /** @return the id of the texture with one row for each style id, written now */
    int upload()
    {
        return this.uploadRenderPearl();
    }

    /** One row: see the class comment. A row nothing reads is zeros. */
    private void write(FloatBuffer pixels, OutlineScreenGradient gradient, float[] frame)
    {
        if (gradient == null)
        {
            for (int i = 0; i < WIDTH * 4; i++)
            {
                pixels.put(0F);
            }

            return;
        }

        List<OutlineGradient.Stop> stops = gradient.colors().stops();
        double angle = Math.toRadians(gradient.angle());

        pixels.put((float) Math.cos(angle)).put((float) Math.sin(angle)).put(gradient.colors().cycles()).put(gradient.offset());
        pixels.put(stops.size()).put(0F).put(0F).put(0F);

        for (int i = 0; i < OutlineGradient.MAX_STOPS; i++)
        {
            int argb = i < stops.size() ? stops.get(i).argb() : 0;

            pixels.put((argb >> 16 & 255) / 255F).put((argb >> 8 & 255) / 255F).put((argb & 255) / 255F).put((argb >>> 24) / 255F);
        }

        for (int i = 0; i < OutlineGradient.MAX_STOPS; i++)
        {
            pixels.put(i < stops.size() ? stops.get(i).position() : 0F).put(0F).put(0F).put(0F);
        }

        pixels.put(frame == null ? 0F : 1F).put(0F).put(0F).put(0F);

        for (int i = 0; i < 2; i++)
        {
            pixels.put(frame == null ? 0F : frame[i * 2]).put(frame == null ? 0F : frame[i * 2 + 1]).put(0F).put(0F);
        }
    }

    private int uploadRenderPearl()
    {
        int height = Math.max(1, this.rows.size());

        if (this.gpuTexture == null || !this.gpuTexture.isValid())
        {
            this.gpuTexture = new Texture();
            this.gpuTexture.setFormat(TextureFormat.RGBA_F32);
            this.gpuTexture.setFilter(FilterMode.NEAREST);
            this.gpuTexture.setWrap(AddressMode.CLAMP_TO_EDGE);
        }

        ByteBuffer bytes = MemoryUtil.memAlloc(WIDTH * height * 16);

        try
        {
            FloatBuffer pixels = bytes.asFloatBuffer();

            for (int row = 0; row < height; row++)
            {
                this.write(pixels, row < this.rows.size() ? this.rows.get(row) : null, row < this.frames.size() ? this.frames.get(row) : null);
            }

            bytes.position(0).limit(WIDTH * height * 16);
            this.gpuTexture.uploadRawBytes(bytes, WIDTH, height);
        }
        finally
        {
            MemoryUtil.memFree(bytes);
        }

        return this.gpuTexture.id;
    }

    @Override
    public void close()
    {
        if (this.gpuTexture != null)
        {
            this.gpuTexture.delete();
            this.gpuTexture = null;
        }

        if (this.texture != 0)
        {
            this.texture = 0;
        }
    }
}
