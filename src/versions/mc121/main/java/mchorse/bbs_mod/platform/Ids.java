package mchorse.bbs_mod.platform;

import net.minecraft.resources.ResourceLocation;

/** Makes the identifiers of the game. */
public final class Ids
{
    private Ids()
    {}

    public static ResourceLocation of(String namespace, String path)
    {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    /** @throws RuntimeException when it is not an identifier */
    public static ResourceLocation parse(String id)
    {
        return ResourceLocation.parse(id);
    }
}
