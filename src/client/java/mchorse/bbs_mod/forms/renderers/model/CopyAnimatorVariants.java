package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.modifiers.trail.CopyVariantRoster;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The animators of the copies of a Trail or an Array that have a config of actions of their own (an Action Overlay whose rules read the
 * instance of the copy). The copies replay the baked pose of the original, which has one config; a copy that needs another gets an
 * {@link Animator} here, keyed by the path of its indices through the generators. It is created cold when the copy first differs,
 * reconfigured (as the animator of the original is) when its config changes, ticked every game tick with the entity of the form, and
 * dropped when the copy stops differing or is not drawn for a while. At most {@link #CAP} copies have one; the others keep the baked
 * pose. A variant solves the present pose, so its copy shows the animation live and has no history of its own.
 */
public final class CopyAnimatorVariants
{
    /** The most variants at once: each one is a pose solved per frame. */
    public static final int CAP = 8;
    /** Ticks a copy may go undrawn before its variant is dropped. */
    public static final int GRACE = 20;

    private static final class Variant
    {
        private final Animator animator;
        private final ActionsConfig config = new ActionsConfig();

        private Variant(Animator animator, ActionsConfig config)
        {
            this.animator = animator;
            this.config.copy(config);
        }
    }

    private final CopyVariantRoster<List<Integer>> roster = new CopyVariantRoster<>(CAP, GRACE);
    private final Map<List<Integer>, Variant> variants = new HashMap<>();
    private long clock;

    /**
     * The animator of the copy {@code key} with {@code config}, created or reconfigured as needed; {@code null} when the cap is reached
     * and the copy keeps the baked pose of the original.
     */
    public Animator select(List<Integer> key, ModelInstance model, ActionsConfig config)
    {
        if (!this.roster.admit(key, this.clock))
        {
            return null;
        }

        Variant variant = this.variants.get(key);

        if (variant == null)
        {
            Animator animator = new Animator();

            animator.setup(model, config, false);
            variant = new Variant(animator, config);
            this.variants.put(key, variant);
        }
        else if (!config.equals(variant.config))
        {
            variant.animator.setup(model, config, true);
            variant.config.copy(config);
        }

        return variant.animator;
    }

    /** The copy no longer differs: it goes back to the baked pose of the original. */
    public void release(List<Integer> key)
    {
        if (this.roster.release(key))
        {
            this.variants.remove(key);
        }
    }

    /** One game tick: every variant runs its clock with the entity, and the ones not drawn for a while are dropped. */
    public void tick(IEntity entity)
    {
        this.clock += 1L;

        for (Variant variant : this.variants.values())
        {
            variant.animator.update(entity);
        }

        for (List<Integer> key : this.roster.expire(this.clock))
        {
            this.variants.remove(key);
        }
    }

    public boolean isEmpty()
    {
        return this.variants.isEmpty();
    }

    public void clear()
    {
        this.roster.clear();
        this.variants.clear();
    }
}
