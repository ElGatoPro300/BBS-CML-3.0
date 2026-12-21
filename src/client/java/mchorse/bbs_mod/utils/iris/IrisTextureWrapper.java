package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.CollectionUtils;

import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.server.packs.resources.ResourceManager;

import com.mojang.renderpearl.api.textures.FilterMode;

import java.io.IOException;

public class IrisTextureWrapper extends IrisRawTexture
{
    public final Link texture;
    public final TextureHandle fallback;
    public final int index;

    public IrisTextureWrapper(Link texture, int index)
    {
        this(texture, null, index);
    }

    public IrisTextureWrapper(Link texture, TextureHandle fallback, int index)
    {
        this.texture = texture;
        this.fallback = fallback;
        this.index = index;
    }

    public void load(ResourceManager manager) throws IOException
    {}

    public int getGlId()
    {
        Texture texture = BBSModClient.getTextures().getTexture(this.texture, FilterMode.NEAREST, true);

        if (texture == null || texture == BBSModClient.getTextures().getError())
        {
            return this.fallback == null ? -1 : ShaderDrawScope.getTextureGlId(this.fallback);
        }

        if (this.index >= 0 && texture.getParent() != null)
        {
            Texture frame = CollectionUtils.getSafe(texture.getParent().textures, this.index);

            if (frame != null)
            {
                return frame.id;
            }
        }

        return texture.id;
    }

    public void close()
    {
        BBSModClient.getTextures().delete(this.texture);
    }
}
