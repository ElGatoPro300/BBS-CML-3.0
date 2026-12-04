package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderMute;
import mchorse.bbs_mod.modifiers.renderlayers.ValueRenderLayers;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.List;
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
    /**
     * The folder of the modifiers timeline this modifier is in (empty = none). The folders of a side are kept in
     * {@link mchorse.bbs_mod.modifiers.folders.ModifierFolders}; left out of the stored data while empty. Not animatable.
     */
    public final ValueString group = new ValueString("group", "");
    /**
     * The names the user gave the modifier, one per language (see {@link ModifierNames}); left out of the stored data while empty. Not animatable.
     */
    public final ValueString names = new ValueString("names", "");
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
    /**
     * The render layers the modifier is included in and the ones it excludes. Left out of the stored data while it is the
     * default, and not animatable. Only the types with a render layer role show it.
     */
    public final ValueRenderLayers renderLayers = new ValueRenderLayers("render_layers");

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
        this.add(this.group);
        this.add(this.names);
        this.add(this.targetFilter);
        this.add(this.componentMask);
        this.add(this.replayBindings);
        this.add(this.renderLayers);
    }

    public abstract Link getType();

    /**
     * Whether the modifier does nothing: its own eye is off ({@link #muted}) or the eye of its folder is. The playback reads this, not
     * {@code muted}; the eye of the modifier is kept while its folder is off.
     */
    public boolean isMuted()
    {
        return this.muted.get() || ModifierFolderMute.inMutedFolder(this);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        if (value == this.group)
        {
            return !this.group.get().isEmpty();
        }

        if (value == this.names)
        {
            return !this.names.get().isEmpty();
        }

        return value != this.renderLayers || !this.renderLayers.isDefault();
    }

    public void regenerateInstanceId()
    {
        this.instanceId.set(UUID.randomUUID().toString());
    }

    /**
     * Reads what the modifier needs from the other modifiers of the host before an evaluation (the Math and Replace modifiers take
     * the variables the Variables modifiers publish). Called once per walk with the ordered modifiers of the host. Default: nothing.
     */
    public void sync(List<Modifier> ordered)
    {}

    /**
     * Sets the defaults that suit the form a new modifier of this type is added to by the editor (a Glint on a flat label maps
     * on the UV of its text). Default: nothing.
     */
    public void configureForForm(Form form)
    {}

    /**
     * Writes what, besides its parameters, gives this modifier tracks on the timeline (the variables a Variables modifier declares),
     * so the timeline knows when to build its tracks again. Default: nothing.
     */
    public void appendTrackShape(StringBuilder shape)
    {}
}
