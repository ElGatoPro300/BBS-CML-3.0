package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.ISourcePack;

/**
 * Posted on both sides when source packs are being registered into the asset provider.
 */
public class RegisterSourcePacksEvent
{
    public final AssetProvider provider;

    public RegisterSourcePacksEvent(AssetProvider provider)
    {
        this.provider = provider;
    }

    public void register(ISourcePack sourcePack)
    {
        this.provider.register(sourcePack);
    }
}
