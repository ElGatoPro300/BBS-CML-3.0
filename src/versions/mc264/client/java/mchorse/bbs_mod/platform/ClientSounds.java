package mchorse.bbs_mod.platform;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;

/** The sounds of the interface and of the blocks. */
public final class ClientSounds
{
    private ClientSounds()
    {}

    public static SimpleSoundInstance ui(SoundEvent event, float pitch)
    {
        return ui(event, pitch, 0.25F);
    }

    public static SimpleSoundInstance ui(SoundEvent event, float pitch, float volume)
    {
        return SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(event), pitch, volume);
    }

    public static SimpleSoundInstance ui(Holder<SoundEvent> event, float pitch)
    {
        return ui(event.value(), pitch);
    }

    public static SimpleSoundInstance ui(Holder<SoundEvent> event, float pitch, float volume)
    {
        return ui(event.value(), pitch, volume);
    }

    /** Whether there is nothing to hear in it. */
    public static boolean isNone(Sound sound)
    {
        return sound == null;
    }

    /** The step on a block. */
    public static void step(Level world, BlockState state, double x, double y, double z)
    {
        BlockSoundSet group = state.getSounds(world);

        group.stepSound().ifPresent((sound) -> world.playLocalSound(x, y, z, sound.value(), SoundSource.PLAYERS, group.volume() * 0.15F, group.pitch(), false));
    }
}
