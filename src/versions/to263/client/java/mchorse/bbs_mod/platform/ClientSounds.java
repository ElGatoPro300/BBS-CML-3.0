package mchorse.bbs_mod.platform;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** The sounds of the interface and of the blocks. */
public final class ClientSounds
{
    private ClientSounds()
    {}

    public static SimpleSoundInstance ui(SoundEvent event, float pitch)
    {
        return SimpleSoundInstance.forUI(event, pitch);
    }

    public static SimpleSoundInstance ui(SoundEvent event, float pitch, float volume)
    {
        return SimpleSoundInstance.forUI(event, pitch, volume);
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
        return sound == null || sound == SoundManager.EMPTY_SOUND;
    }

    /** The step on a block. */
    public static void step(Level world, BlockState state, double x, double y, double z)
    {
        SoundType group = state.getSoundType();

        world.playLocalSound(x, y, z, group.getStepSound(), SoundSource.PLAYERS, group.getVolume() * 0.15F, group.getPitch(), false);
    }
}
