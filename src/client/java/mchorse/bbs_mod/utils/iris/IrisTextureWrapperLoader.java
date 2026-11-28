package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import net.irisshaders.iris.pbr.loader.PBRTextureLoader;
import net.irisshaders.iris.pbr.texture.PBRType;
import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;

public class IrisTextureWrapperLoader implements PBRTextureLoader<AbstractTexture>
{
    public NativeImageBackedSingleColorTexture defaultNormalTexture;
    public NativeImageBackedSingleColorTexture defaultSpecularTexture;

    @Override
    public void load(AbstractTexture abstractTexture, ResourceManager resourceManager, PBRTextureLoader.PBRTextureConsumer pbrTextureConsumer)
    {
        if (this.defaultSpecularTexture == null)
        {
            this.defaultNormalTexture = new NativeImageBackedSingleColorTexture(PBRType.NORMAL.getDefaultValue());
            this.defaultSpecularTexture = new NativeImageBackedSingleColorTexture(PBRType.SPECULAR.getDefaultValue());
        }

        if (abstractTexture instanceof IrisTextureWrapper wrapper)
        {
            Link key = wrapper.texture;
            Link normalKey = this.createPrefixedCopy(key, "_n.png");
            Link specularKey = this.createPrefixedCopy(key, "_s.png");

            pbrTextureConsumer.acceptNormalTexture(new IrisTextureWrapper(normalKey, this.defaultNormalTexture, wrapper.index));
            pbrTextureConsumer.acceptSpecularTexture(new IrisTextureWrapper(specularKey, this.defaultSpecularTexture, wrapper.index));
        }
    }

    private Link createPrefixedCopy(Link link, String suffix)
    {
        return PbrLinks.suffixed(link, suffix);
    }
}
