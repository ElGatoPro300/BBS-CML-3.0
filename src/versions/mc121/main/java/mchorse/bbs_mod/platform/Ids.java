package mchorse.bbs_mod.platform;

import net.minecraft.resources.Identifier;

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
}
