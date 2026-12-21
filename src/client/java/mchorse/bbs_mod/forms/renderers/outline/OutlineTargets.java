package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.renderpearl.api.textures.FilterMode;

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
    int width;
    int height;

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
        this.mask.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, FilterMode.NEAREST));
        this.mask.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_F16, FilterMode.NEAREST));
        this.mask.attach(OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, FilterMode.NEAREST));
        this.mask.attachments(2);
        this.horizontal = new Framebuffer().deleteTextures();
        this.horizontal.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, FilterMode.NEAREST));
        this.sceneDepth = OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, FilterMode.NEAREST);

        int tilesWidth = (width + TILE - 1) / TILE;
        int tilesHeight = (height + TILE - 1) / TILE;

        this.tiles = new Framebuffer().deleteTextures();
        this.tiles.attach(OffscreenTextures.create(tilesWidth, tilesHeight, TextureFormat.RGBA_F16, FilterMode.NEAREST));
        this.tilesNear = new Framebuffer().deleteTextures();
        this.tilesNear.attach(OffscreenTextures.create(tilesWidth, tilesHeight, TextureFormat.RGBA_F16, FilterMode.NEAREST));
    }

    void clear()
    {
        this.mask.bind();
        this.mask.clear();
    }

    void copySceneDepth(int framebuffer, int x, int y)
    {
        OffscreenTextures.copyDepth(this.sceneDepth, framebuffer, x, y);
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
    }
}
