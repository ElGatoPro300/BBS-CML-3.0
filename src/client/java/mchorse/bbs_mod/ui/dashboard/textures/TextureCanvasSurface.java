package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;

/** Owns the native composite and GPU texture; uploads only invalidated pixels. */
public final class TextureCanvasSurface
{
    private Pixels pixels;
    private Texture texture;
    private PixelRegion dirty;
    private long generation;

    public long generation()
    {
        return this.generation;
    }

    public Pixels pixels()
    {
        return this.pixels;
    }

    public Texture texture()
    {
        return this.texture;
    }

    public void invalidate(PixelRegion region)
    {
        if (this.dirty == null)
        {
            this.dirty = region;
        }
        else
        {
            int x = Math.min(this.dirty.x(), region.x());
            int y = Math.min(this.dirty.y(), region.y());
            int right = Math.max(this.dirty.x() + this.dirty.width(), region.x() + region.width());
            int bottom = Math.max(this.dirty.y() + this.dirty.height(), region.y() + region.height());
            this.dirty = new PixelRegion(x, y, right - x, bottom - y);
        }
    }

    public void update(TextureProject project)
    {
        int width = project.width.get();
        int height = project.height.get();
        boolean allocate = this.pixels == null || width != this.pixels.width || height != this.pixels.height;

        if (allocate)
        {
            this.close();
            this.pixels = Pixels.fromSize(width, height);
            this.dirty = new PixelRegion(0, 0, width, height);
        }

        if (this.dirty == null)
        {
            return;
        }

        PixelRegion region = PixelRegion.between(this.dirty.x(), this.dirty.y(),
            this.dirty.x() + this.dirty.width() - 1, this.dirty.y() + this.dirty.height() - 1, width, height);
        Color color = new Color();

        for (int y = region.y(); y < region.y() + region.height(); y++)
        {
            for (int x = region.x(); x < region.x() + region.width(); x++)
            {
                this.pixels.setColor(x, y, color.set(project.composite(x + y * width), true));
            }
        }

        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);

        try
        {
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);

            if (allocate)
            {
                this.texture = new Texture();
                this.texture.setFilter(GL11.GL_NEAREST);
                this.pixels.rewindBuffer();
                this.texture.updateTexture(this.pixels);
            }
            else if (region.width() > 0 && region.height() > 0)
            {
                ByteBuffer bytes = this.pixels.getBuffer().duplicate();
                bytes.clear();
                bytes.position((region.x() + region.y() * width) * 4);
                this.texture.bind();
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, width);
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, region.x(), region.y(), region.width(), region.height(),
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, bytes);
            }
        }
        finally
        {
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
        }

        this.dirty = null;
        this.generation++;
    }

    public void close()
    {
        if (this.texture != null)
        {
            this.texture.delete();
            this.texture = null;
        }

        if (this.pixels != null)
        {
            this.pixels.delete();
            this.pixels = null;
        }

        this.dirty = null;
    }
}
