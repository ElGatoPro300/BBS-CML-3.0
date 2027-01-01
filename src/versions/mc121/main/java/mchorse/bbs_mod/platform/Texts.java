package mchorse.bbs_mod.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;

/** Texts as JSON. Only the versions since 1.20.5 use the registries. */
public final class Texts
{
    private Texts()
    {}

    public static String toJson(Component text, HolderLookup.Provider registries)
    {
        return Component.Serializer.toJson(text, registries);
    }

    public static Component fromJson(String json, HolderLookup.Provider registries)
    {
        return Component.Serializer.fromJson(json, registries);
    }
}
