package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovText;

import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import com.mojang.serialization.JsonOps;

import com.google.gson.JsonParser;

import java.util.Optional;
import java.util.stream.Stream;

/** One adapter for safe rich text capture and presentation; never dispatches component actions. */
public final class PovClientText
{
    public static MutableComponent toText(FormattedCharSequence text)
    {
        MutableComponent result = Component.empty();
        text.accept((index, style, codePoint) ->
        {
            result.append(Component.literal(new String(Character.toChars(codePoint))).setStyle(style));
            return true;
        });
        return result;
    }

    public static PovText capture(FormattedCharSequence text)
    {
        return capture(toText(text));
    }

    public static Component slice(Component text, int start, int end)
    {
        String plain = text.getString();
        int from = Math.max(0, Math.min(start, plain.length()));
        int to = Math.max(from, Math.min(end, plain.length()));

        return Component.literal(plain.substring(from, to)).setStyle(text.getStyle());
    }

    public static PovText capture(Component text)
    {
        Minecraft client = Minecraft.getInstance();
        if (text == null)
        {
            return PovText.empty();
        }
        HolderLookup.Provider registries = client.level == null ? HolderLookup.Provider.create(Stream.empty()) : client.level.registryAccess();
        String rich = ComponentSerialization.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), text).result().map(Object::toString).orElse("");
        return new PovText(rich, text.getString());
    }

    public static Component resolve(PovText text)
    {
        return resolve(text.rich(), text.plain());
    }

    public static Component resolve(String rich, String plain)
    {
        Minecraft client = Minecraft.getInstance();
        if (!rich.isEmpty())
        {
            try
            {
                HolderLookup.Provider registries = client.level == null ? HolderLookup.Provider.create(Stream.empty()) : client.level.registryAccess();
                Component component = ComponentSerialization.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(rich)).result().orElse(null);
                if (component != null)
                {
                    return component;
                }
            }
            catch (RuntimeException ignored)
            {}
        }
        return Component.literal(plain);
    }

    private PovClientText()
    {}
}
