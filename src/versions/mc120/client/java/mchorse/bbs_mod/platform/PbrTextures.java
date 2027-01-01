package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;
import net.irisshaders.iris.texture.TextureTracker;
import net.irisshaders.iris.texture.pbr.PBRTextureManager;
import net.irisshaders.iris.texture.pbr.PBRType;
import net.irisshaders.iris.texture.pbr.loader.PBRTextureLoader;
import net.irisshaders.iris.texture.pbr.loader.PBRTextureLoaderRegistry;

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

    /** Tells Iris which texture has an id. */
    public static void track(int id, AbstractTexture texture)
    {
        TextureTracker.INSTANCE.trackTexture(id, texture);
    }

    /** The id is of no texture any more. */
    public static void untrack(int id)
    {
        TextureTracker.INSTANCE.onDeleteTexture(id);
    }

    /** The companions of a texture are asked for again the next time. */
    public static void forget(int id)
    {
        PBRTextureManager.INSTANCE.onDeleteTexture(id);
    }

    public static void notifyChanged()
    {
        PBRTextureManager.notifyPBRTexturesChanged();
    }

    public static AbstractTexture specularOf(int id)
    {
        return PBRTextureManager.INSTANCE.getOrLoadHolder(id).specularTexture();
    }

    public static AbstractTexture normalOf(int id)
    {
        return PBRTextureManager.INSTANCE.getOrLoadHolder(id).normalTexture();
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
