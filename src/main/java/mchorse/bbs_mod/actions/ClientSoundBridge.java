package mchorse.bbs_mod.actions;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

/**
 * Lets sound clips play on the client without the shared code touching client classes. The game
 * only plays a positioned sound with a seed in a client world when the sound comes from the
 * local player, and only the client knows who that is, so the client registers the way to do it.
 */
public final class ClientSoundBridge
{
    /** Plays a sound at a place with the seed that picks its variant. */
    public interface Player
    {
        void play(Level world, SoundEvent event, SoundSource category, double x, double y, double z, float volume, float pitch, long seed);
    }

    private static volatile Player player;
    /** True while a clip is playing its sound, so the mob capture does not record what the film itself plays. */
    private static volatile boolean playing;

    private ClientSoundBridge()
    {}

    public static void setPlayer(Player value)
    {
        player = value;
    }

    public static void play(Level world, Identifier id, SoundSource category, double x, double y, double z, float volume, float pitch, long seed)
    {
        Player current = player;

        if (current != null)
        {
            playing = true;

            try
            {
                current.play(world, SoundEvent.createVariableRangeEvent(id), category, x, y, z, volume, pitch, seed);
            }
            finally
            {
                playing = false;
            }
        }
    }

    /** Whether the sound being heard right now is one a sound clip is playing. */
    public static boolean isPlaying()
    {
        return playing;
    }
}
