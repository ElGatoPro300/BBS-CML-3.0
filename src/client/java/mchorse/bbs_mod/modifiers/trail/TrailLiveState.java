package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;

/**
 * Per-form state of a Trail on a live entity (a morphed player, a selector
 * entity): the recorded poses by game tick and when the history began. Owned by
 * the form's renderer, so it lives and dies with the form instance.
 */
public final class TrailLiveState
{
    /** Position and body yaw of the entity at one game tick: x, y, z, yaw (degrees). */
    public static final IStateBlend<double[]> BLEND = (a, b, t) ->
    {
        double diff = ((b[3] - a[3]) % 360D + 540D) % 360D - 180D;

        return new double[] {
            a[0] + (b[0] - a[0]) * t,
            a[1] + (b[1] - a[1]) * t,
            a[2] + (b[2] - a[2]) * t,
            a[3] + diff * t
        };
    };

    /** What the entity held and wore at one game tick, and its animation state (use, swing, pose). */
    public record Held(Map<EquipmentSlot, ItemStack> stacks, PlayerAnimationState animation)
    {
        /** The state of an entity now (the stacks are copied: using an item changes the one it holds). */
        public static Held capture(IEntity entity, Held previous)
        {
            Map<EquipmentSlot, ItemStack> stacks = new EnumMap<>(EquipmentSlot.class);

            for (EquipmentSlot slot : EquipmentSlot.values())
            {
                ItemStack now = entity.getEquipmentStack(slot);
                ItemStack before = previous == null ? null : previous.stacks.get(slot);

                /* The same item keeps the same stack: what is drawn for a stack (an animated model block) is kept per stack, so a new one
                 * every tick would start it over every tick */
                stacks.put(slot, before != null && ItemStack.matches(before, now) ? before : now.copy());
            }

            return new Held(stacks, entity.getPlayerAnimationState());
        }
    }

    /** A held state does not blend: the one of the earlier tick holds until the next tick is reached. */
    public static final IStateBlend<Held> HELD_BLEND = (a, b, t) -> a;

    private final TrailHistory<double[]> history = new TrailHistory<>(0);
    private final TrailHistory<Held> held = new TrailHistory<>(0);
    private Held lastHeld;
    private int lastAge = Integer.MIN_VALUE;
    private int firstAge;
    private TrailAxisTable path;
    private int pathStart;
    private int lastPathAge;
    private double[] lastPoint;

    public TrailHistory<double[]> history()
    {
        return this.history;
    }

    /** Held items and animation by game tick, recorded alongside the poses. */
    public TrailHistory<Held> held()
    {
        return this.held;
    }

    /** First game tick of the current continuous history: copies reaching before it stay hidden. */
    public int firstAge()
    {
        return this.firstAge;
    }

    /**
     * Records the entity's pose of game tick {@code age}; a gap (teleport,
     * pause, reload) restarts the history so copies do not reach across it.
     */
    public void record(int age, double x, double y, double z, double yaw, int window)
    {
        this.history.ensureWindow(window);
        this.held.ensureWindow(window);

        if (this.history.isEmpty() || (age != this.lastAge && age != this.lastAge + 1))
        {
            this.firstAge = age;
        }

        this.history.record(age, new double[] {x, y, z, yaw});
        this.lastAge = age;
    }

    /** Records what the entity holds at game tick {@code age} (call after {@link #record}). */
    public void recordHeld(int age, IEntity entity)
    {
        Held state = Held.capture(entity, this.lastHeld);

        this.lastHeld = state;
        this.held.record(age, state);
    }

    /**
     * Adds the entity's position of game tick {@code age} to the path length
     * (call after {@link #record}); a step longer than {@code breakDistance} is a cut.
     */
    public void recordPath(int age, double x, double y, double z, double breakDistance)
    {
        if (this.path == null || this.pathStart != this.firstAge)
        {
            this.path = new TrailAxisTable(this.firstAge, 1D);
            this.pathStart = this.firstAge;
            this.lastPathAge = age;
            this.lastPoint = new double[] {x, y, z};

            return;
        }

        if (age == this.lastPathAge + 1)
        {
            this.path.append(TrailPath.increment(x - this.lastPoint[0], y - this.lastPoint[1], z - this.lastPoint[2], breakDistance));
            this.lastPathAge = age;
            this.lastPoint = new double[] {x, y, z};
        }
    }

    /** Path length by game tick, or {@code null} before the first record. */
    public TrailAxis pathAxis()
    {
        return this.path;
    }

    /** Forgets everything (the form lost its Trail). */
    public void reset()
    {
        this.history.clear();
        this.held.clear();
        this.lastAge = Integer.MIN_VALUE;
        this.path = null;
    }
}
