package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.text.Text;

import java.util.stream.Stream;

/** One adapter for safe rich text capture and presentation; never dispatches component actions. */
public final class PovClientText
{
    public static PovText capture(Text text)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (text == null)
        {
            return PovText.empty();
        }
        RegistryWrapper.WrapperLookup registries = client.world == null ? RegistryWrapper.WrapperLookup.of(Stream.empty()) : client.world.getRegistryManager();
        return new PovText(Text.Serialization.toJsonString(text, registries), text.getString());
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
                Text component = Text.Serialization.fromJson(rich, registries);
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
