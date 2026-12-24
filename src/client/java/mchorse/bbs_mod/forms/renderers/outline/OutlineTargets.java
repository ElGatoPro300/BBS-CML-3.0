package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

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
            this.cubes = OffscreenTextures.create(this.width, this.height, TextureFormat.RGBA_U8, FilterMode.NEAREST);
            this.mask.attach(this.cubes);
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
        GpuDevice device = RenderSystem.tryGetDevice();
        GpuTexture texture = this.cubes.getGpuTexture();

        if (device != null && texture != null && !texture.isClosed())
        {
            device.createCommandEncoder().clearColorTexture(texture, new Vector4f());
        }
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
        /* Deleted with the mask it is attached to */
        this.cubes = null;
        this.cubesOn = false;
    }
}
