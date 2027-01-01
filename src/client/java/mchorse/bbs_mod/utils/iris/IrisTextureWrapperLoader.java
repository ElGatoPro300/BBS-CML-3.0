package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.platform.PbrTextures;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.PbrLinks;

import net.irisshaders.iris.targets.backed.NativeImageBackedSingleColorTexture;

public class IrisTextureWrapperLoader implements PbrTextures.Loader<IrisTextureWrapper>
{
    public NativeImageBackedSingleColorTexture defaultNormalTexture;
    public NativeImageBackedSingleColorTexture defaultSpecularTexture;

    @Override
    public void load(IrisTextureWrapper wrapper, PbrTextures.Companions companions)
    {
        if (this.defaultSpecularTexture == null)
        {
            this.defaultNormalTexture = PbrTextures.flatNormal();
            this.defaultSpecularTexture = PbrTextures.flatSpecular();
        }

        Link key = wrapper.texture;
        Link normalKey = this.createPrefixedCopy(key, "_n.png");
        Link specularKey = this.createPrefixedCopy(key, "_s.png");

        companions.normal(new IrisTextureWrapper(normalKey, this.defaultNormalTexture, wrapper.index));
        companions.specular(new IrisTextureWrapper(specularKey, this.defaultSpecularTexture, wrapper.index));
    }

    private Link createPrefixedCopy(Link link, String suffix)
    {
        return PbrLinks.suffixed(link, suffix);
    }
}
