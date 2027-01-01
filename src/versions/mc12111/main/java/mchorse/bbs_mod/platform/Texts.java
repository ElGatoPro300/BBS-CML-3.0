package mchorse.bbs_mod.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import com.mojang.serialization.JsonOps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/** Texts as JSON. Only the versions since 1.20.5 use the registries. */
public final class Texts
{
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private Texts()
    {}

    public static String toJson(Component text, HolderLookup.Provider registries)
    {
        return GSON.toJson(ComponentSerialization.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), text).getOrThrow(JsonParseException::new));
    }

    public static Component fromJson(String json, HolderLookup.Provider registries)
    {
        JsonElement element = JsonParser.parseString(json);

        return element == null ? null : ComponentSerialization.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), element).getOrThrow(JsonParseException::new);
    }
}
