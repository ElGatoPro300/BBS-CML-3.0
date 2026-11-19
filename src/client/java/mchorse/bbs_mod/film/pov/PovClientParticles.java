package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;

import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

/** Native codecs and registry-backed settings remain on the client side of the snapshot contract. */
public final class PovClientParticles
{
    public static ParticleSettings resolve(String snapshot)
    {
        ParticleSettings settings = new ParticleSettings();
        try
        {
            settings.fromData(DataToString.mapFromString(snapshot.isBlank() ? PovParticleClip.DEFAULT_SETTINGS : snapshot));
        }
        catch (Exception ignored)
        {
            settings.fromData(DataToString.mapFromString(PovParticleClip.DEFAULT_SETTINGS));
        }
        return settings;
    }

    public static String capture(ParticleSettings settings)
    {
        MapType data = new MapType();
        settings.toData(data);
        return DataToString.toString(data, true);
    }

    @SuppressWarnings("unchecked")
    public static String capture(ParticleOptions effect)
    {
        ParticleSettings settings = new ParticleSettings();
        settings.particle = BuiltInRegistries.PARTICLE_TYPE.getKey(effect.getType());
        settings.arguments = ((MapCodec<ParticleOptions>) effect.getType().codec()).codec()
            .encodeStart(Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE), effect).getOrThrow().toString();
        return capture(settings);
    }

    private PovClientParticles()
    {}
}
