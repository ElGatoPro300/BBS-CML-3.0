package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.utils.iris.IrisTextureBridge;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import net.irisshaders.iris.pbr.loader.PBRTextureLoader;
import net.irisshaders.iris.pbr.loader.PBRTextureLoaderRegistry;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;
import net.irisshaders.iris.pbr.texture.PBRType;
import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;

import com.mojang.blaze3d.textures.GpuTexture;

/** The specular and normal textures Iris keeps for each texture, whose classes changed of package with 1.21. */
public final class PbrTextures
{
    private PbrTextures()
    {}

    /** Says where the companions of a kind of texture come from. */
    public static <T extends AbstractTexture> void register(Class<T> type, Loader<T> loader)
    {
        PBRTextureLoaderRegistry.INSTANCE.register(type, new PBRTextureLoader<T>()
        {
            @Override
            public void load(T texture, ResourceManager resources, PBRTextureConsumer consumer)
            {
                loader.load(texture, new Companions()
                {
                    @Override
                    public void normal(AbstractTexture companion)
                    {
                        consumer.acceptNormalTexture(companion);
                    }

                    @Override
                    public void specular(AbstractTexture companion)
                    {
                        consumer.acceptSpecularTexture(companion);
                    }
                });
            }
        });
    }

    /** A normal texture that says nothing. */
    public static NativeImageBackedSingleColorTexture flatNormal()
    {
        return new NativeImageBackedSingleColorTexture(PBRType.NORMAL.getDefaultValue());
    }

    /** A specular texture that says nothing. */
    public static NativeImageBackedSingleColorTexture flatSpecular()
    {
        return new NativeImageBackedSingleColorTexture(PBRType.SPECULAR.getDefaultValue());
    }

    public static void notifyChanged()
    {
        PBRTextureManager.notifyPBRTexturesChanged();
    }

    public static AbstractTexture specularOf(int id)
    {
        GpuTexture texture = IrisTextureBridge.resolveGpuTexture(id);

        return texture == null ? null : PBRTextureManager.INSTANCE.getOrLoadHolder(texture).specularTexture();
    }

    public static AbstractTexture normalOf(int id)
    {
        GpuTexture texture = IrisTextureBridge.resolveGpuTexture(id);

        return texture == null ? null : PBRTextureManager.INSTANCE.getOrLoadHolder(texture).normalTexture();
    }

    public interface Loader<T extends AbstractTexture>
    {
        void load(T texture, Companions companions);
    }

    /** Takes the companions of a texture. */
    public interface Companions
    {
        void normal(AbstractTexture companion);

        void specular(AbstractTexture companion);
    }
}
