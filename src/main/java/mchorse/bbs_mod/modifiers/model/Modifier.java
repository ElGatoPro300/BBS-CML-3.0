package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderMute;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.renderlayers.ValueRenderLayers;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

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
    /**
     * Whether the modifier does nothing on a replay that is an actor (or the player of a first person replay), which is a real entity
     * that may already do what the modifier does. Left out of the stored data while off and not animatable. Only the types that
     * declare it show it.
     */
    public final ValueBoolean disableOnActors = new ValueBoolean("disable_on_actors", false);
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
        this.add(this.disableOnActors);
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

        if (value == this.disableOnActors)
        {
            return this.disableOnActors.get();
        }

        return value != this.renderLayers || !this.renderLayers.isDefault();
    }

    public void regenerateInstanceId()
    {
        this.instanceId.set(UUID.randomUUID().toString());
    }

    /** A keyed float parameter of this modifier at a tick, with the Variables rules in force on the host (the stored value without keys). */
    protected float keyedFloat(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, float stored)
    {
        return ModifierParamResolver.resolveFloatHost(context, maps, this.instanceId.get(), param, tick, stored);
    }

    /** A keyed boolean parameter of this modifier at a tick, with the Variables rules in force on the host. */
    protected boolean keyedFlag(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String param, float tick, boolean stored)
    {
        return ModifierParamResolver.resolveBooleanHost(context, maps, this.instanceId.get(), param, tick, stored);
    }

    /** Whether a parameter that does nothing at 0 may do something at some moment: by its stored value, its keys or a rule. */
    protected boolean mayAct(ModifierKeyframeMaps maps, String param, ValueFloat stored)
    {
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();

        return stored.get() > 0F || maps != null && maps.decides(ModifierKeyframePaths.path(this.instanceId.get(), param)) || overrides != null && overrides.has(this.instanceId.get(), param);
    }

    /** The envelope at a tick (keyed, driven by a rule, or the stored value), between 0 and 1. */
    public float envelopeAt(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        float value = this.keyedFloat(context, maps, "envelope", tick, this.envelope.get());

        return Float.isNaN(value) ? 1F : Math.max(0F, Math.min(1F, value));
    }

    /**
     * How strong the modifier is in an evaluation, 0 to 1: its envelope times the fade of the animation state it belongs to. Every type with an
     * envelope reads it here.
     */
    public float strengthAt(ModifierEnv env)
    {
        return this.envelopeAt(env.keyContext(), env.maps(), env.tick()) * env.fade();
    }

    /** {@link #keyedFloat(ModifierKeyframeContext, ModifierKeyframeMaps, String, float, float)} at the tick of an evaluation. */
    protected float keyedFloat(ModifierEnv env, String param, float stored)
    {
        return this.keyedFloat(env.keyContext(), env.maps(), param, env.tick(), stored);
    }

    /** {@link #keyedFlag(ModifierKeyframeContext, ModifierKeyframeMaps, String, float, boolean)} at the tick of an evaluation. */
    protected boolean keyedFlag(ModifierEnv env, String param, boolean stored)
    {
        return this.keyedFlag(env.keyContext(), env.maps(), param, env.tick(), stored);
    }

    /**
     * A keyed colour of this modifier at a tick (see {@link ModifierColor}): its four channels {@code <prefix>r}, {@code g},
     * {@code b} and {@code a}, each keyed or driven by a rule on its own, packed ARGB.
     */
    protected int keyedColor(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String prefix, float tick, ValueFloat r, ValueFloat g, ValueFloat b, ValueFloat a)
    {
        return ModifierColor.pack(
            this.keyedFloat(context, maps, prefix + "r", tick, r.get()),
            this.keyedFloat(context, maps, prefix + "g", tick, g.get()),
            this.keyedFloat(context, maps, prefix + "b", tick, b.get()),
            this.keyedFloat(context, maps, prefix + "a", tick, a.get()));
    }

    /** The image of a parameter at the tick of an evaluation (the keyed link, or the stored one). */
    protected Link keyedLink(ModifierEnv env, String param, Link stored)
    {
        return ModifierParamResolver.resolveLink(env.keyContext(), env.maps(), this.instanceId.get(), param, env.tick(), stored);
    }

    /** A text parameter at the tick of an evaluation as a change between the keys around it. */
    protected ModifierKeyframeResolver.StringBlend keyedBlend(ModifierEnv env, String param, String stored)
    {
        return ModifierParamResolver.resolveStringBlend(env.keyContext(), env.maps(), this.instanceId.get(), param, env.tick(), stored);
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
     * Sets what a new modifier takes from the editor it is added to.
     *
     * @param family what is being added
     * @param host   every modifier it will run with
     */
    public void configureForHost(ModifierFamily family, List<Modifier> host)
    {
        this.setFamily(family);
    }

    /** The family it was put in, or {@code null} when its type is only of one; {@link ModifierFamily#of(Modifier)} is what says it. */
    protected ModifierFamily getChosenFamily()
    {
        return null;
    }

    /** Puts it in a family. Default: nothing, as its type is only of one. */
    public void setFamily(ModifierFamily family)
    {}

    /** The target ids it keeps besides the ones of its filter, so they go along when it changes the form it is in. Default: none. */
    public List<ValueStringKeys> otherLimbs()
    {
        return List.of();
    }

    /**
     * Writes what, besides its parameters, gives this modifier tracks on the timeline (the variables a Variables modifier declares),
     * so the timeline knows when to build its tracks again. Default: nothing.
     */
    public void appendTrackShape(StringBuilder shape)
    {}
}
