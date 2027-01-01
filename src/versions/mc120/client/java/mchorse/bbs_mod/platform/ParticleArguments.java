package mchorse.bbs_mod.platform;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

import com.mojang.brigadier.StringReader;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import com.google.gson.JsonParser;

/** The arguments of the particles of the game. */
public final class ParticleArguments
{
    private ParticleArguments()
    {}

    public static ParticleOptions fromJson(ParticleType<?> type, String json)
    {
        return type.codec().parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().orElse(null);
    }

    /** @return the effect of a type that needs arguments only in this version, or {@code null} */
    public static ParticleOptions withoutArguments(ParticleType<?> type)
    {
        return null;
    }

    /** @return the effect with arguments written as in the commands of the game, or {@code null} when this version does not have them */
    public static ParticleOptions fromCommand(ParticleType<?> type, String arguments) throws Exception
    {
        return read(type, arguments);
    }

    /** Whether the particle is made of a block. */
    public static boolean isOfBlock(ParticleType<?> type)
    {
        return type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST;
    }

    /** @return the color of an effect of a potion, or {@code null} when it is not one or has no color */
    public static Integer potionColor(ParticleOptions effect)
    {
        return null;
    }

    /** @return arguments to begin with for a type that has them only in this version, or {@code null} */
    public static String example(ParticleType<?> type)
    {
        return null;
    }

    private static <T extends ParticleOptions> T read(ParticleType<T> type, String arguments) throws Exception
    {
        return type.getDeserializer().fromCommand(type, new StringReader(" " + arguments));
    }

    @SuppressWarnings("unchecked")
    public static String toJson(ParticleOptions effect)
    {
        return Results.orThrow(((Codec<ParticleOptions>) effect.getType().codec()).encodeStart(JsonOps.INSTANCE, effect)).toString();
    }
}
