package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;

/**
 * The texels a flat outline is cut to: a texture of the mod or one of the game (a mob), by its GL id and size. The field of the silhouette reads nothing else of it.
 */
public final class OutlineFlatImage
{
    public final int id;
    public final int width;
    public final int height;

    public OutlineFlatImage(int id, int width, int height)
    {
        this.id = id;
        this.width = width;
        this.height = height;
    }

    public static OutlineFlatImage of(Texture texture)
    {
        return new OutlineFlatImage(texture.id, texture.width, texture.height);
    }

    /** @return the texture of the game with this GL id (its size is read from the GL), or {@code null} when it has none */
    public static OutlineFlatImage of(int id)
    {
        if (id <= 0)
        {
            return null;
        }

        if (!GlState.isOpenGl())
        {
            TextureHandle handle = GpuTextureRegistry.getHandle(id);

            if (handle instanceof Texture texture)
            {
                return texture.width > 0 && texture.height > 0 ? new OutlineFlatImage(id, texture.width, texture.height) : null;
            }

            if (handle != null && handle.textureView() != null && !handle.textureView().isClosed())
            {
                GpuTextureView view = handle.textureView();
                int width = view.getWidth(0);
                int height = view.getHeight(0);

                return width > 0 && height > 0 ? new OutlineFlatImage(id, width, height) : null;
            }

            return null;
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);

        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return width <= 0 || height <= 0 ? null : new OutlineFlatImage(id, width, height);
    }
}
