package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.effects.ITimeModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Makes what it covers move on steps (stop-motion): the values are read at a tick snapped to a grid, so they hold and then
 * jump. It covers the groups that are on, the bindings (single channels) and, in the Limb scope, the chosen bones. One step
 * for every target. {@link StepCoverage} says what it covers.
 */
public class StepModifier extends Modifier implements ITimeModifier
{
    /** Ticks between two steps. */
    public final ValueFloat step = new ValueFloat("step", StepClock.DEFAULT_STEP, StepClock.MIN_STEP, StepClock.MAX_STEP);
    /** Ticks the grid is shifted by. */
    public final ValueFloat offset = new ValueFloat("offset", 0F, -StepClock.MAX_OFFSET, StepClock.MAX_OFFSET);
    public final ValueBoolean groupMovement = new ValueBoolean(StepGroups.MOVEMENT, true);
    public final ValueBoolean groupPose = new ValueBoolean(StepGroups.POSE, true);
    public final ValueBoolean groupProcedural = new ValueBoolean(StepGroups.PROCEDURAL, true);
    public final ValueBoolean groupPhysics = new ValueBoolean(StepGroups.PHYSICS, true);
    public final ValueBoolean groupTransform = new ValueBoolean(StepGroups.TRANSFORM, true);
    public final ValueBoolean groupProperties = new ValueBoolean(StepGroups.PROPERTIES, true);
    public final ValueBoolean groupTextures = new ValueBoolean(StepGroups.TEXTURES, true);
    public final ValueBoolean groupClip = new ValueBoolean(StepGroups.CLIP, true);

    public StepModifier()
    {
        super();

        this.add(this.step);
        this.add(this.offset);
        this.add(this.groupMovement);
        this.add(this.groupPose);
        this.add(this.groupProcedural);
        this.add(this.groupPhysics);
        this.add(this.groupTransform);
        this.add(this.groupProperties);
        this.add(this.groupTextures);
        this.add(this.groupClip);
    }

    @Override
    public Link getType()
    {
        return StepModifierType.ID;
    }

    @Override
    public boolean coversTime(TimeTarget target, ModifierEnv env)
    {
        return StepCoverage.covers(this, target, env);
    }

    @Override
    public float applyTime(float time, ModifierEnv env)
    {
        return StepClock.stepped(time, this.keyedFloat(env, "step", this.step.get()), this.keyedFloat(env, "offset", this.offset.get()));
    }

    @Override
    public float timeLag(ModifierEnv env)
    {
        return Math.max(1F, this.keyedFloat(env, "step", this.step.get())) + Math.abs(this.keyedFloat(env, "offset", this.offset.get()));
    }

    @Override
    public boolean coversSingleProperties()
    {
        return StepCoverage.bindsProperties(this);
    }

    /** Whether the modifier takes part: not muted and its keyed {@code enabled} on. */
    boolean isActive(ModifierEnv env)
    {
        return !this.isMuted() && this.keyedFlag(env, "enabled", this.enabled.get());
    }

    /** Whether a group of targets ({@link StepGroups}) is on. */
    boolean covers(String group, ModifierEnv env)
    {
        return this.keyedFlag(env, group, this.group(group).get());
    }

    private ValueBoolean group(String id)
    {
        return switch (id)
        {
            case StepGroups.MOVEMENT -> this.groupMovement;
            case StepGroups.POSE -> this.groupPose;
            case StepGroups.PROCEDURAL -> this.groupProcedural;
            case StepGroups.PHYSICS -> this.groupPhysics;
            case StepGroups.TRANSFORM -> this.groupTransform;
            case StepGroups.PROPERTIES -> this.groupProperties;
            case StepGroups.TEXTURES -> this.groupTextures;
            case StepGroups.CLIP -> this.groupClip;
            default -> throw new IllegalArgumentException("Unknown group of the Step: " + id);
        };
    }
}
