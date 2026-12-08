package mchorse.bbs_mod.film.capture;

/**
 * What a captured entity does while it is recorded and what happens when it dies, as a small
 * state machine driven by plain values read from the world. A dying entity is recorded for
 * {@link #DEATH_TICKS} ticks, then it disappears (a mob is removed, a player waits to respawn).
 */
public final class DeathTimeline
{
    public static final int DEATH_TICKS = 20;

    public enum Phase
    {
        ALIVE, DYING, WAITING_RESPAWN, DONE
    }

    public enum Action
    {
        /** Record the entity as usual. */
        RECORD,
        /** Record a frame of the death (see {@link Step#deathTime()}). */
        DEATH_FRAME,
        /** A thing that is not a living entity vanished: hide its replay and drop the session. */
        REMOVE_HIDDEN,
        /** A mob vanished without dying (conversion or despawn): hide it quietly, look for a successor. */
        SILENT_REMOVAL,
        /** A player vanished: hide the replay and wait for the respawn. */
        PLAYER_GONE,
        /** Nothing to record this tick. */
        NONE
    }

    /** What the world shows about the entity this tick. */
    public record Observation(boolean present, boolean living, boolean alive, int deathTime)
    {
        public static Observation missing()
        {
            return new Observation(false, false, false, 0);
        }

        public static Observation of(boolean living, boolean alive, int deathTime)
        {
            return new Observation(true, living, alive, deathTime);
        }
    }

    /**
     * The decision of a tick. {@code beginsDeath} is true on the first death frame (the moment
     * to apply the death effects and the drops), {@code finishesDeath} on the last one.
     */
    public record Step(Action action, int deathTime, boolean beginsDeath, boolean finishesDeath)
    {
        static Step of(Action action)
        {
            return new Step(action, 0, false, false);
        }
    }

    private final boolean livingEntity;
    private final boolean playerEntity;

    private Phase phase = Phase.ALIVE;
    private boolean deathHandled;
    private int deathIndex;

    public DeathTimeline(boolean livingEntity, boolean playerEntity)
    {
        this.livingEntity = livingEntity;
        this.playerEntity = playerEntity;
    }

    public Phase phase()
    {
        return this.phase;
    }

    public boolean isDeathHandled()
    {
        return this.deathHandled;
    }

    /** The frame of the death reached so far (0 while alive). */
    public int deathIndex()
    {
        return this.deathIndex;
    }

    public boolean isWaitingForRespawn()
    {
        return this.phase == Phase.WAITING_RESPAWN;
    }

    public Step step(Observation observation)
    {
        if (this.phase == Phase.WAITING_RESPAWN || this.phase == Phase.DONE)
        {
            return Step.of(Action.NONE);
        }

        if (this.phase == Phase.DYING)
        {
            boolean live = observation.present() && observation.living();

            this.deathIndex = live && observation.deathTime() > 0 ? observation.deathTime() : this.deathIndex + 1;

            return this.deathFrame(false);
        }

        if (!observation.present())
        {
            return this.missing();
        }

        if (!this.livingEntity)
        {
            return Step.of(Action.RECORD);
        }

        if (!observation.living())
        {
            return this.missing();
        }

        if (observation.alive() && observation.deathTime() <= 0)
        {
            return Step.of(Action.RECORD);
        }

        boolean begins = !this.deathHandled;

        if (begins)
        {
            this.deathHandled = true;
            this.deathIndex = observation.deathTime() > 0 ? observation.deathTime() : 1;
        }

        this.phase = Phase.DYING;

        return this.deathFrame(begins);
    }

    /** The death frames are over: a player waits for the respawn, anything else is finished. */
    public void finishDeath()
    {
        this.phase = this.playerEntity ? Phase.WAITING_RESPAWN : Phase.DONE;
    }

    /** The player is back: record it again from the start. */
    public void respawned()
    {
        this.phase = Phase.ALIVE;
        this.deathHandled = false;
        this.deathIndex = 0;
    }

    private Step missing()
    {
        if (!this.livingEntity)
        {
            return Step.of(Action.REMOVE_HIDDEN);
        }

        if (this.deathHandled)
        {
            this.phase = Phase.DYING;
            this.deathIndex = 1;

            return new Step(Action.DEATH_FRAME, 1, false, false);
        }

        if (this.playerEntity)
        {
            this.phase = Phase.WAITING_RESPAWN;

            return Step.of(Action.PLAYER_GONE);
        }

        return Step.of(Action.SILENT_REMOVAL);
    }

    private Step deathFrame(boolean begins)
    {
        return new Step(Action.DEATH_FRAME, Math.min(this.deathIndex, DEATH_TICKS), begins, this.deathIndex >= DEATH_TICKS);
    }
}
