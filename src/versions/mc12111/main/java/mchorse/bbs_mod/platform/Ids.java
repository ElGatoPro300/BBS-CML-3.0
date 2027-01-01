package mchorse.bbs_mod.platform;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** Makes the identifiers of the game. */
public final class Ids
{
    private Ids()
    {}

    public static Identifier of(String namespace, String path)
    {
        return Identifier.fromNamespaceAndPath(namespace, path);
    }

    /** @throws RuntimeException when it is not an identifier */
    public static Identifier parse(String id)
    {
        return Identifier.parse(id);
    }

    /** The name of what a key is for. */
    public static Identifier of(ResourceKey<?> key)
    {
        return key.identifier();
    }
}
