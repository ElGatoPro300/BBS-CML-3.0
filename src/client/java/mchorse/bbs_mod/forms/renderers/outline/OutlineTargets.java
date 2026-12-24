package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/** One set per view, shared by all outlined roots and their attached geometry. */
final class OutlineTargets implements AutoCloseable
{
    /** Side in pixels of a tile of the occupancy map; the same value as {@code OUTLINE_TILE} in the shaders. */
    static final int TILE = 16;

    Framebuffer mask;
    Framebuffer tiles;
    Framebuffer tilesNear;
    Framebuffer horizontal;
    Texture sceneDepth;
    /** The mark of the cube of every pixel of the mask, made the first time an outline goes around the cubes; {@code null} until then. */
    Texture cubes;
    int width;
    int height;
    private boolean cubesOn;

    void ensure(int width, int height)
    {
        if (this.mask != null && this.width == width && this.height == height)
        {
            return;
        }

        this.close();
        this.width = width;
        this.height = height;
        this.mask = new Framebuffer().deleteTextures();
        this.mask.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT0);
        this.mask.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_F16, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT1);
        this.mask.attach(OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, GL11.GL_NEAREST), GL30.GL_DEPTH_ATTACHMENT);
        this.mask.attachments(2);
        OffscreenTextures.check();
        this.horizontal = new Framebuffer().deleteTextures();
        this.horizontal.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT0);
        OffscreenTextures.check();
        this.sceneDepth = OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);

        int tilesWidth = (width + TILE - 1) / TILE;
        int tilesHeight = (height + TILE - 1) / TILE;

        this.tiles = new Framebuffer().deleteTextures();
        this.tiles.attach(OffscreenTextures.create(tilesWidth, tilesHeight, TextureFormat.RGBA_F16, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT0);
        OffscreenTextures.check();
        this.tilesNear = new Framebuffer().deleteTextures();
        this.tilesNear.attach(OffscreenTextures.create(tilesWidth, tilesHeight, TextureFormat.RGBA_F16, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT0);
        OffscreenTextures.check();
    }

    void clear()
    {
        this.mask.bind();
        GlStateManager._disableScissorTest();
        BBSRendering.colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
        GL30.glClearBufferfv(GL30.GL_COLOR, 1, new float[] {0F, 0F, 0F, 0F});
        DepthConvention.clearDepthAttachment();

        if (this.cubesOn)
        {
            this.clearCubes();
        }
    }

    /** Adds the marks of the cubes to what the mask is drawn into, or takes them out: a view with no outline around the cubes does not pay for them. */
    void useCubes(boolean on)
    {
        if (this.cubesOn == on)
        {
            return;
        }

        this.cubesOn = on;

        if (this.cubes == null)
        {
            this.cubes = OffscreenTextures.create(this.width, this.height, TextureFormat.RGBA_U8, GL11.GL_NEAREST);
            this.mask.attach(this.cubes, GL30.GL_COLOR_ATTACHMENT2);
        }

        this.mask.bind();
        this.mask.attachments(on ? 3 : 2);

        if (on)
        {
            this.clearCubes();
        }
    }

    private void clearCubes()
    {
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(15);
        GL30.glClearBufferfv(GL30.GL_COLOR, 2, new float[] {0F, 0F, 0F, 0F});
    }

    void copySceneDepth(int framebuffer, int x, int y)
    {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(this.sceneDepth.id);
        /* Copying depth avoids the identical-format restriction of depth blits (Iris / UI). */
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, this.width, this.height);
    }

    @Override
    public void close()
    {
        if (this.mask != null)
        {
            this.mask.delete();
        }
        if (this.horizontal != null)
        {
            this.horizontal.delete();
        }
        if (this.tiles != null)
        {
            this.tiles.delete();
        }
        if (this.tilesNear != null)
        {
            this.tilesNear.delete();
        }
        if (this.sceneDepth != null)
        {
            this.sceneDepth.delete();
        }
        this.mask = null;
        this.horizontal = null;
        this.tiles = null;
        this.tilesNear = null;
        this.sceneDepth = null;
        /* Deleted with the mask it is attached to */
        this.cubes = null;
        this.cubesOn = false;
    }
}
