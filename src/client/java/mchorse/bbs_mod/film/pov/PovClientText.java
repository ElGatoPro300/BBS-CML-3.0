package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;

import com.mojang.serialization.JsonOps;

import com.google.gson.JsonParser;

import java.util.Optional;
import java.util.stream.Stream;

/** One adapter for safe rich text capture and presentation; never dispatches component actions. */
public final class PovClientText
{
    public static MutableText toText(OrderedText text)
    {
        MutableText result = Text.empty();
        text.accept((index, style, codePoint) ->
        {
            result.append(Text.literal(new String(Character.toChars(codePoint))).setStyle(style));
            return true;
        });
        return result;
    }

    public static PovText capture(OrderedText text)
    {
        return capture(toText(text));
    }

    public static Text slice(Text text, int start, int end)
    {
        MutableText result = Text.empty();
        int[] position = {0};
        text.visit((style, segment) ->
        {
            int left = Math.max(0, start - position[0]);
            int right = Math.min(segment.length(), end - position[0]);
            if (left < right) result.append(Text.literal(segment.substring(left, right)).setStyle(style));
            position[0] += segment.length();
            return Optional.empty();
        }, Style.EMPTY);
        return result;
    }

    public static PovText capture(Text text)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (text == null)
        {
            return PovText.empty();
        }
        RegistryWrapper.WrapperLookup registries = client.world == null ? RegistryWrapper.WrapperLookup.of(Stream.empty()) : client.world.getRegistryManager();
        String rich = TextCodecs.CODEC.encodeStart(registries.getOps(JsonOps.INSTANCE), text).result().map(Object::toString).orElse("");
        return new PovText(rich, text.getString());
    }

    public static Text resolve(PovText text)
    {
        return resolve(text.rich(), text.plain());
    }

    public static Text resolve(String rich, String plain)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!rich.isEmpty())
        {
            try
            {
                RegistryWrapper.WrapperLookup registries = client.world == null ? RegistryWrapper.WrapperLookup.of(Stream.empty()) : client.world.getRegistryManager();
                Text component = TextCodecs.CODEC.parse(registries.getOps(JsonOps.INSTANCE), JsonParser.parseString(rich)).result().orElse(null);
                if (component != null)
                {
                    return component;
                }
            }
            catch (RuntimeException ignored)
            {}
        }
        return Text.literal(plain);
    }

    private PovClientText()
    {}
}
