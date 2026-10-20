package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.modifiers.runtime.ModifierContext;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.UUID;

/**
 * One slot of a form's modifier stack. The value id is the stack index (it
 * changes on reorder); keyframe channels and timeline tracks must bind to
 * {@link #instanceId} instead.
 */
public abstract class Modifier extends ValueGroup
{
    public final ValueString instanceId = new ValueString("instance_id", UUID.randomUUID().toString());
    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    public final ValueFloat envelope = new ValueFloat("envelope", 1F, 0F, 1F);
    /**
     * Master switch (the eye button): a muted modifier does nothing, whatever
     * the keys of {@link #enabled} say. Not animatable.
     */
    public final ValueBoolean muted = new ValueBoolean("muted", false);
    /**
     * Lock (the padlock button): a locked modifier cannot be dragged, and no
     * modifier can be moved between two locked ones. Not animatable.
     * See {@link ModifierLockRules}.
     */
    public final ValueBoolean locked = new ValueBoolean("locked", false);
    /**
     * Order anchor, read only for context-owned modifiers: instance id of the
     * form modifier this one runs right before (empty = none). See
     * {@link mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder}.
     */
    public final ValueString runsBefore = new ValueString("runs_before", "");
    /** Fallback anchor: the form modifier this one runs right after, used when {@link #runsBefore} no longer resolves. */
    public final ValueString runsAfter = new ValueString("runs_after", "");
    public final ModifierTargetFilter targetFilter = new ModifierTargetFilter("target");
    /**
     * Transform-channel mask for DATA-style modifiers. Always persisted; UI is
     * shown only when {@link mchorse.bbs_mod.modifiers.registry.IModifierType#getComponentMaskOptions}
     * is non-empty for the active scope.
     */
    public final ModifierComponentMask componentMask = new ModifierComponentMask("components");
    /**
     * Ordered Replay/Properties bindings. Used when
     * {@link ModifierTargetFilter#getScope()} is {@link ModifierScope#REPLAY};
     * empty for Form/Limb-only instances.
     */
    public final ModifierReplayBindings replayBindings = new ModifierReplayBindings("replay_bindings");

    public Modifier()
    {
        super("");

        this.add(this.instanceId);
        this.add(this.enabled);
        this.add(this.envelope);
        this.add(this.muted);
        this.add(this.locked);
        this.add(this.runsBefore);
        this.add(this.runsAfter);
        this.add(this.targetFilter);
        this.add(this.componentMask);
        this.add(this.replayBindings);
    }

    public abstract Link getType();

    /**
     * Must stay free of engine calls; DATA modifiers write through
     * {@link ModifierContext#addDelta(int, float)}.
     */
    public abstract void evaluate(ModifierContext context);

    public void regenerateInstanceId()
    {
        this.instanceId.set(UUID.randomUUID().toString());
    }
}
