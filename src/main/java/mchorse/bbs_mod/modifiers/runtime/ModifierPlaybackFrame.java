package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.Map;
import java.util.Set;

/**
 * Ephemeral per-form evaluation request for the current render/update frame.
 * Not a {@code Value} — never serialized. Callers set film/state context before
 * draw; the model renderer applies onto a pose <em>copy</em>.
 *
 * <p>Context-only modifiers are evaluated from {@link #getContextModifiers()}
 * (source stack) and are never written onto the entity form copy.
 */
public final class ModifierPlaybackFrame
{
    private ModifierKeyframeContext context = ModifierKeyframeContext.FORM_DEFAULTS;
    private ModifierKeyframeMaps maps;
    private ModifierStack contextModifiers;
    private float tick;
    private boolean explicit;
    /* The tick of the original when the frame is the one of a Trail copy (NaN otherwise): what a clock that is the wall one is put back from */
    private float realTick = Float.NaN;
    /* Trail copies: modifiers that run at a tick other than {@link #tick}; reset by set / clear. */
    private Map<Modifier, Float> modifierTicks;
    /* Trail copies: the modifiers below the Trail, applied in the frame of the group instead of inside the form; reset by set / clear. */
    private Set<Modifier> resultSide;
    /* The modifiers after the Trail, for the pose path: kept out of the solved pose and applied on top of it, in the original and in every copy; reset by set / clear. */
    private Set<Modifier> poseResultSide;
    /* What the Replay modifiers added to the angles of the entity this frame: a bake records it, a copy corrects its head by the difference. */
    private EntityAngleOffsets replayAngleOffsets = EntityAngleOffsets.NONE;
    /* Trail copies: the instance whose rules apply to the modifiers; ROOT otherwise. */
    private InstanceContext instance = InstanceContext.ROOT;
    /* The fade of the animation state that armed the frame (1 otherwise): its modifiers scale their strength by it; reset by set / clear. */
    private float blend = 1F;
    /* A Trail copy is drawn with the frame it was given: the animation states do not arm it again while it is held. */
    private boolean held;
    /* The replay of a film pass, for what has to look at the film at another tick; reset by set / clear. */
    private Replay replay;
    /* Cached between calls; revalidated against the tree shape, never serialized. */
    private ModifierHostChain hostChain;
    /* Bumped by every change of what the modifiers are evaluated with: what was worked out for one arming is not reused by the next. */
    private int generation;
    /* What this arming already worked out in the current frame (capability tables, the result of the rules); never serialized. */
    private final ModifierFrameCache cache = new ModifierFrameCache();
    /* Of the root of a tree: where the targets of the constraints of its body parts and bones are. Not reset by set / clear, as the film works them out once all its actors are armed. */
    private final ConstraintTargets constraintTargets = new ConstraintTargets();

    public void set(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        this.set(context, maps, tick, null);
    }

    public void set(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        this.context = context == null ? ModifierKeyframeContext.FORM_DEFAULTS : context;
        this.maps = maps;
        this.tick = tick;
        this.contextModifiers = contextModifiers;
        this.explicit = true;
        this.blend = 1F;
        this.realTick = Float.NaN;
        this.replay = null;
        this.modifierTicks = null;
        this.resultSide = null;
        this.poseResultSide = null;
        this.instance = InstanceContext.ROOT;
        this.generation += 1;
    }

    public void clear()
    {
        this.context = ModifierKeyframeContext.FORM_DEFAULTS;
        this.maps = null;
        this.contextModifiers = null;
        this.tick = 0F;
        this.explicit = false;
        this.blend = 1F;
        this.realTick = Float.NaN;
        this.replay = null;
        this.modifierTicks = null;
        this.resultSide = null;
        this.poseResultSide = null;
        this.instance = InstanceContext.ROOT;
        this.generation += 1;
    }

    /** The fade of the animation state that armed the frame, 0 to 1; call it after {@link #set}. */
    public void setBlend(float blend)
    {
        /* A state that is killed with no fade gives a number that is not one */
        this.blend = blend > 0F ? Math.min(1F, blend) : 0F;
        this.generation += 1;
    }

    public float getBlend()
    {
        return this.blend;
    }

    /** The fade a modifier follows: the one of the animation state for the modifiers of that state, 1 for the ones of the form. */
    public float fadeOf(Modifier modifier)
    {
        if (this.blend == 1F || this.contextModifiers == null)
        {
            return 1F;
        }

        for (Modifier each : this.contextModifiers.getAllTyped())
        {
            if (each == modifier)
            {
                return this.blend;
            }
        }

        return 1F;
    }

    /** While held, an animation state leaves the frame as it is (a Trail copy is drawn at a time of its own). Not reset by set / clear. */
    public void hold(boolean held)
    {
        this.held = held;
    }

    public boolean isHeld()
    {
        return this.held;
    }

    /** Per-modifier ticks for the draw of a Trail copy (identity keys); {@code null} for none. */
    public void setModifierTicks(Map<Modifier, Float> modifierTicks)
    {
        this.modifierTicks = modifierTicks == null || modifierTicks.isEmpty() ? null : modifierTicks;
        this.generation += 1;
    }

    /** The modifiers below the Trail of the copy being drawn (identity keys); {@code null} for none. */
    public void setResultSide(Set<Modifier> resultSide)
    {
        this.resultSide = resultSide == null || resultSide.isEmpty() ? null : resultSide;
        this.generation += 1;
    }

    public Set<Modifier> getResultSide()
    {
        return this.resultSide;
    }

    /** The modifiers after the Trail as the pose path reads them (the original included); {@code null} for none. */
    public void setPoseResultSide(Set<Modifier> poseResultSide)
    {
        this.poseResultSide = poseResultSide == null || poseResultSide.isEmpty() ? null : poseResultSide;
        this.generation += 1;
    }

    public Set<Modifier> getPoseResultSide()
    {
        return this.poseResultSide;
    }

    /** What the Replay modifiers added to the angles of the entity this frame. Not reset by {@link #set}: the original's survives the re-arming that follows the copies. */
    public void setReplayAngleOffsets(EntityAngleOffsets offsets)
    {
        this.replayAngleOffsets = offsets == null ? EntityAngleOffsets.NONE : offsets;
    }

    public EntityAngleOffsets getReplayAngleOffsets()
    {
        return this.replayAngleOffsets;
    }

    public void setInstance(InstanceContext instance)
    {
        this.instance = instance == null ? InstanceContext.ROOT : instance;
        this.generation += 1;
    }

    /** Instance the Variables rules are evaluated for. */
    public InstanceContext getInstance()
    {
        return this.instance;
    }

    public Map<Modifier, Float> getModifierTicks()
    {
        return this.modifierTicks;
    }

    /**
     * Ancestor chain of {@code host}, reused while the tree keeps its shape.
     */
    public ModifierHostChain hostChain(Form host)
    {
        ModifierHostChain chain = this.hostChain;

        if (chain == null || !chain.matches(host))
        {
            chain = ModifierHostChain.of(host);
            this.hostChain = chain;
        }

        return chain;
    }

    /** The replay the frame is of; call it after {@link #set}. */
    public void setReplay(Replay replay)
    {
        this.replay = replay;
        this.generation += 1;
    }

    public Replay getReplay()
    {
        return this.replay;
    }

    public void setRealTick(float realTick)
    {
        this.realTick = realTick;
        this.generation += 1;
    }

    public float getRealTick()
    {
        return this.realTick;
    }

    /** The arming this frame is at: it changes with every change of what the modifiers are evaluated with. */
    public int getGeneration()
    {
        return this.generation;
    }

    /** What this arming already worked out in the current frame of the client. */
    public ModifierFrameCache getCache()
    {
        return this.cache;
    }

    public ConstraintTargets getConstraintTargets()
    {
        return this.constraintTargets;
    }

    public boolean isExplicit()
    {
        return this.explicit;
    }

    public ModifierKeyframeContext getContext()
    {
        return this.context;
    }

    public ModifierKeyframeMaps getMaps()
    {
        return this.maps;
    }

    public ModifierStack getContextModifiers()
    {
        return this.contextModifiers;
    }

    public float getTick()
    {
        return this.tick;
    }

    /**
     * Whether render paths should run modifier apply (form stack, an ancestor's
     * stack and/or armed context stack). Context-only film/state modifiers must not be skipped
     * when {@code form.modifiers} is empty after a promote.
     */
    public boolean shouldApply(Form form)
    {
        if (form != null && form.modifiers.size() > 0)
        {
            return true;
        }

        /* A nested form is also moved by Limb targets of its ancestors' modifiers. */
        if (ModifierHostChain.anyAncestorHasModifiers(form))
        {
            return true;
        }

        return this.explicit
            && this.contextModifiers != null
            && this.contextModifiers.size() > 0;
    }
}
