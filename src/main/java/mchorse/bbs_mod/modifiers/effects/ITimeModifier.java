package mchorse.bbs_mod.modifiers.effects;

/**
 * Capability of a modifier that changes the time that what comes after it in the stack is read at. {@code ModifierTimeline} runs it, in
 * stack order: each one takes the time the ones before it left. A modifier only says what it covers and what it does to the time;
 * nobody else has to know its type.
 *
 * <p>As in every capability, the tick of the {@link ModifierEnv} is the one the modifier reads its own keys at: the time that reaches it,
 * unless a Variables rule sets it.</p>
 */
public interface ITimeModifier
{
    /** Whether it changes the time of a target. */
    boolean coversTime(TimeTarget target, ModifierEnv env);

    /**
     * The time after it, asked only when it covers the target.
     *
     * @param time the time the modifiers before it left
     */
    float applyTime(float time, ModifierEnv env);

    /** The most its time can be behind the one it was given, in ticks: how much more of the past the copies of a generator have to keep. */
    float timeLag(ModifierEnv env);

    /**
     * Whether it may cover one property of a form, or one component of it, apart from the rest. The paths of the properties are worked
     * out only when some modifier says so.
     */
    default boolean coversSingleProperties()
    {
        return false;
    }
}
