package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/**
 * Makes what it covers move on steps (stop-motion): the values are read at a tick snapped to a grid, so they hold and then
 * jump. It covers the groups that are on, the bindings (single channels) and, in the Limb scope, the chosen bones. One step
 * for every target. Reading the time for the walks and the renderers belongs to later phases; this class is the data.
 */
public class StepModifier extends Modifier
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

    /** The settings at a tick: the keyed values (with the Variables rules in force on the host), the stored ones for the rest. */
    public StepSettings settings(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();

        return new StepSettings(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "step", tick, this.step.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "offset", tick, this.offset.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.MOVEMENT, tick, this.groupMovement.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.POSE, tick, this.groupPose.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.PROCEDURAL, tick, this.groupProcedural.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.PHYSICS, tick, this.groupPhysics.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.TRANSFORM, tick, this.groupTransform.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.PROPERTIES, tick, this.groupProperties.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.TEXTURES, tick, this.groupTextures.get()),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, StepGroups.CLIP, tick, this.groupClip.get())
        );
    }

    /** Whether the modifier takes part at a tick: not muted and its keyed {@code enabled} on. */
    public boolean isActive(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        return !this.muted.get() && ModifierParamResolver.resolveBooleanHost(
            keyContext, maps, this.instanceId.get(), "enabled", tick, this.enabled.get()
        );
    }
}
