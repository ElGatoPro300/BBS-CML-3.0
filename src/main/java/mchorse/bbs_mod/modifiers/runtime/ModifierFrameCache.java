package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;

/**
 * What one arming of a form's {@link ModifierPlaybackFrame} has already worked out in the current frame of the client: the
 * tables of the capabilities and the result of the Variables rules. An entry is reused only for the same frame of
 * {@link ModifierFrameClock}, the same arming (the generation of the playback frame) and the same inputs; anything else misses
 * and is worked out again. Never serialized.
 */
public final class ModifierFrameCache
{
    private long tablesFrame = -1L;
    private int tablesGeneration;
    private float tablesTick;
    private ColorLimits tablesLimits;
    private ModifierCapabilityTables tables;

    private long rulesFrame = -1L;
    private int rulesGeneration;
    private ModifierKeyframeMaps rulesMaps;
    private ModifierKeyframeContext rulesContext;
    private float rulesTick;
    private ModifierStack rulesOwner;
    private ModifierStack rulesContextStack;
    private ModifierOverrides rulesOverrides;

    private long constraintsFrame = -1L;
    private int constraintsGeneration;
    private float constraintsTick;
    private LimbConstraints constraints;

    /** Whether a host renders frames: before the client advances the clock nothing is reused. */
    public static boolean enabled()
    {
        return ModifierFrameClock.frame() > 0L;
    }

    /** @return the tables stored for these inputs in this frame, or {@code null} */
    public ModifierCapabilityTables tables(long frame, int generation, float tick, ColorLimits limits)
    {
        if (this.tables == null || this.tablesFrame != frame || this.tablesGeneration != generation)
        {
            return null;
        }

        return Float.compare(this.tablesTick, tick) == 0 && this.tablesLimits.equals(limits) ? this.tables : null;
    }

    public void storeTables(long frame, int generation, float tick, ColorLimits limits, ModifierCapabilityTables tables)
    {
        this.tablesFrame = frame;
        this.tablesGeneration = generation;
        this.tablesTick = tick;
        this.tablesLimits = limits;
        this.tables = tables;
    }

    /** @return what the constraints ask for on the body part and its bones, stored for this arming in this frame, or {@code null} */
    public LimbConstraints constraints(long frame, int generation, float tick)
    {
        return this.constraintsFrame == frame && this.constraintsGeneration == generation && Float.compare(this.constraintsTick, tick) == 0 ? this.constraints : null;
    }

    public void storeConstraints(long frame, int generation, float tick, LimbConstraints constraints)
    {
        this.constraintsFrame = frame;
        this.constraintsGeneration = generation;
        this.constraintsTick = tick;
        this.constraints = constraints;
    }

    /** Whether the rules were prepared for these inputs in this frame (their result is {@link #rulesOverrides()}). */
    public boolean hasRules(long frame, int generation, ModifierKeyframeMaps maps, ModifierKeyframeContext context, float tick, ModifierStack owner, ModifierStack contextStack)
    {
        return this.rulesFrame == frame
            && this.rulesGeneration == generation
            && this.rulesMaps == maps
            && this.rulesContext == context
            && Float.compare(this.rulesTick, tick) == 0
            && this.rulesOwner == owner
            && this.rulesContextStack == contextStack;
    }

    public ModifierOverrides rulesOverrides()
    {
        return this.rulesOverrides;
    }

    public void storeRules(long frame, int generation, ModifierKeyframeMaps maps, ModifierKeyframeContext context, float tick, ModifierStack owner, ModifierStack contextStack, ModifierOverrides overrides)
    {
        this.rulesFrame = frame;
        this.rulesGeneration = generation;
        this.rulesMaps = maps;
        this.rulesContext = context;
        this.rulesTick = tick;
        this.rulesOwner = owner;
        this.rulesContextStack = contextStack;
        this.rulesOverrides = overrides;
    }
}
