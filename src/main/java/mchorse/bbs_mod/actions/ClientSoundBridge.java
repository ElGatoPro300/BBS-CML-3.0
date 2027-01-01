package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

import java.util.function.BooleanSupplier;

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

    /** A sound that was started, to be stopped or asked if it still sounds. */
    public interface Handle
    {
        /**
         * Not named {@code stop}: with the Mojang names (Sinytra Connector) the sound instance of the game has a final {@code stop()}, and a
         * handle that is a sound instance would override it and crash as its class loads.
         */
        void stopPlaying();

        /** Holds the sound where it is, to go on from there with {@link #resume()}. */
        void pause();

        void resume();

        boolean isActive();
    }

    /** The volume of a sound while it plays: what the sound is told each tick, from the ticks it has sounded for. */
    public interface VolumeCurve
    {
        float at(int age);
    }

    /** Plays a sound that is cut after some ticks, and that goes where an entity of the film goes while it sounds or stays at a place. */
    public interface Follower
    {
        Handle follow(Level world, SoundEvent event, SoundSource category, IEntity entity, boolean moves, boolean loop, double x, double y, double z, float volume, VolumeCurve curve, float pitch, long seed, int lifetime, int phase, BooleanSupplier alive);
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

    /** Plays a sound that is cut after {@code lifetime} ticks (0 lets it end with its file) and starts again when its file ends if it loops, following an entity or at a place; where the client cannot do that, it plays as a plain sound. */
    public static Handle follow(Level world, ResourceLocation id, SoundSource category, IEntity entity, boolean moves, boolean loop, double x, double y, double z, float volume, VolumeCurve curve, float pitch, long seed, int lifetime)
    {
        return follow(world, id, category, entity, moves, loop, x, y, z, volume, curve, pitch, seed, lifetime, 0, null);
    }

    /**
     * @param x the place of the sound, or its offset from the entity when it {@code moves} (the same for y and z)
     * @param phase the ticks of its file the sound has already played, for a loop that starts in the middle
     * @param alive asked every tick: the sound is cut when it says no, so a sound nobody asks for any more does not go on
     * @return the sound that started, or null when the client cannot start one
     */
    public static Handle follow(Level world, ResourceLocation id, SoundSource category, IEntity entity, boolean moves, boolean loop, double x, double y, double z, float volume, VolumeCurve curve, float pitch, long seed, int lifetime, int phase, BooleanSupplier alive)
    {
        Follower current = follower;

        if (current == null)
        {
            play(world, id, category, moves ? entity.getX() + x : x, moves ? entity.getY() + y : y, moves ? entity.getZ() + z : z, curve == null ? volume : curve.at(0), pitch, seed);

            return null;
        }

        playing = true;

        try
        {
            return current.follow(world, SoundEvent.createVariableRangeEvent(id), category, entity, moves, loop, x, y, z, volume, curve, pitch, seed, lifetime, phase, alive);
        }
        finally
        {
            playing = false;
        }
    }

    public static void play(Level world, ResourceLocation id, SoundSource category, double x, double y, double z, float volume, float pitch, long seed)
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
