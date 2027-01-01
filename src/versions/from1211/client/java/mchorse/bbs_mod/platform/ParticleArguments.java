package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;

import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

import com.google.gson.JsonParser;

/** The arguments of the particles of the game. */
public final class ParticleArguments
{
    private ParticleArguments()
    {}

    public static ParticleOptions fromJson(ParticleType<?> type, String json)
    {
        Minecraft client = Minecraft.getInstance();

        return type.codec().codec().parse(client.level == null ? JsonOps.INSTANCE : client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE),
            JsonParser.parseString(json)).result().orElse(null);
    }

    /** @return the effect of a type that needs arguments only in this version, or {@code null} */
    public static ParticleOptions withoutArguments(ParticleType<?> type)
    {
        return type == ParticleTypes.ENTITY_EFFECT ? ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, -1) : null;
    }

    /** @return the effect with arguments written as in the commands of the game, or {@code null} when this version does not have them */
    public static ParticleOptions fromCommand(ParticleType<?> type, String arguments) throws Exception
    {
        return null;
    }

    /** Whether the particle is made of a block. */
    public static boolean isOfBlock(ParticleType<?> type)
    {
        return type == ParticleTypes.BLOCK || type == ParticleTypes.BLOCK_MARKER || type == ParticleTypes.FALLING_DUST || type == ParticleTypes.DUST_PILLAR;
    }

    /** @return the color of an effect of a potion, or {@code null} when it is not one or has no color */
    public static Integer potionColor(ParticleOptions effect)
    {
        return effect instanceof ColorParticleOption color ? Colors.A100 | color(color.getRed()) << 16 | color(color.getGreen()) << 8 | color(color.getBlue()) : null;
    }

    /** @return arguments to begin with for a type that has them only in this version, or {@code null} */
    public static String example(ParticleType<?> type)
    {
        return type == ParticleTypes.ENTITY_EFFECT ? "{\"color\":[0.3,0.8,1.0,1.0]}" : null;
    }

    private static int color(float value)
    {
        return Math.max(0, Math.min(255, Math.round(value * 255F)));
    }

    @SuppressWarnings("unchecked")
    public static String toJson(ParticleOptions effect)
    {
        return ((MapCodec<ParticleOptions>) effect.getType().codec()).codec()
            .encodeStart(Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE), effect).getOrThrow().toString();
    }
}
