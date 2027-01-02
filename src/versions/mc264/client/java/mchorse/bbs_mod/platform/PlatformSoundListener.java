package mchorse.bbs_mod.platform;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;

/** Is told of the sounds of the game. */
public interface PlatformSoundListener extends SoundEventListener
{
    void onSound(SoundInstance sound, WeighedSoundEvents set);

    @Override
    default void onPlaySound(SoundInstance sound, WeighedSoundEvents set, float range, boolean start)
    {
        this.onSound(sound, set);
    }
}
