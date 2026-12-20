package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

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
        void play(World world, SoundEvent event, SoundCategory category, double x, double y, double z, float volume, float pitch, long seed);
    }

    /** Plays a sound that goes where an entity of the film goes while it sounds. */
    public interface Follower
    {
        void follow(World world, SoundEvent event, SoundCategory category, IEntity entity, float volume, float pitch, long seed, int lifetime);
    }

    private static volatile Player player;
    private static volatile Follower follower;
    /** True while a clip is playing its sound, so the mob capture does not record what the film itself plays. */
    private static volatile boolean playing;

    private ClientSoundBridge()
    {}

    public static void setPlayer(Player value)
    {
        player = value;
    }

    public static void setFollower(Follower value)
    {
        follower = value;
    }

    /** Plays a sound that follows an entity; where the client cannot do that, it plays at the place the entity is at now. */
    public static void follow(World world, Identifier id, SoundCategory category, IEntity entity, float volume, float pitch, long seed, int lifetime)
    {
        Follower current = follower;

        if (current == null)
        {
            play(world, id, category, entity.getX(), entity.getY(), entity.getZ(), volume, pitch, seed);

            return;
        }

        playing = true;

        try
        {
            current.follow(world, SoundEvent.of(id), category, entity, volume, pitch, seed, lifetime);
        }
        finally
        {
            playing = false;
        }
    }

    public static void play(World world, Identifier id, SoundCategory category, double x, double y, double z, float volume, float pitch, long seed)
    {
        Player current = player;

        if (current != null)
        {
            playing = true;

            try
            {
                current.play(world, SoundEvent.of(id), category, x, y, z, volume, pitch, seed);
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
