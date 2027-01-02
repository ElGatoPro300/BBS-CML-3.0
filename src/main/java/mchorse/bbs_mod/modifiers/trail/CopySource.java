package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * A form of an actor whose generators (a Trail, an Array) draw copies: the actor itself, or one of its body parts with a generator in its own stack. The copies of a body part are the
 * whole actor at another moment with only that body part shown, so they have all its motion in the world. Zero-UI.
 *
 * @param form       the one that is copied
 * @param prefix     the body-part chain from the actor to it, empty for the actor itself ({@link LimbTarget#childPrefix})
 * @param ordered    everything that runs before and with its generators, in order: the modifiers of the actor and of what it hangs from, and then its own
 * @param generators the ones of its own that have copies to draw, outermost first; at least one
 */
public record CopySource(Form form, String prefix, List<Modifier> ordered, List<CopyGenerator> generators)
{
    /** @return the ones there are at a tick, the actor first. The stack of the host is {@code null} without one */
    public static List<CopySource> of(Form root, ModifierStack host, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        List<CopySource> sources = new ArrayList<>();
        List<Modifier> ordered = ModifierEvaluationOrder.merge(root.modifiers, host);

        add(root, "", ordered, ordered, context, maps, tick, sources);
        collect(root, "", ordered, context, maps, tick, sources);

        return sources;
    }

    private static void collect(Form form, String prefix, List<Modifier> above, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, List<CopySource> out)
    {
        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child == null || !child.visible.get())
            {
                continue;
            }

            List<Modifier> own = ModifierEvaluationOrder.merge(child.modifiers, null);
            List<Modifier> ordered = above;
            String childPrefix = LimbTarget.childPrefix(prefix, part.getUid());

            if (!own.isEmpty())
            {
                ordered = new ArrayList<>(above);
                ordered.addAll(own);
                add(child, childPrefix, own, ordered, context, maps, tick, out);
            }

            collect(child, childPrefix, ordered, context, maps, tick, out);
        }
    }

    private static void add(
        Form form, String prefix, List<Modifier> own, List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, List<CopySource> out
    )
    {
        List<CopyGenerator> generators = new ArrayList<>();

        if (!prefix.isEmpty() && !CopyTiming.trails(own).isEmpty())
        {
            ModifierRuleHost.prepare(maps, context, tick, ordered);
        }

        for (Modifier modifier : own)
        {
            if (modifier instanceof CopyGenerator generator && generator.drawsCopies(ordered, context, maps, tick))
            {
                generators.add(generator);
            }
        }

        if (!generators.isEmpty())
        {
            out.add(new CopySource(form, prefix, ordered, generators));
        }
    }

    /** @return what stands after the generators of all of them: none of it is in the poses that are kept of the actor */
    public static Set<Modifier> resultSides(List<CopySource> sources)
    {
        Set<Modifier> all = Collections.newSetFromMap(new IdentityHashMap<>());

        for (CopySource source : sources)
        {
            all.addAll(source.resultSide());
        }

        return all;
    }

    /** Leaves the rules ready for what its generators are read with. The ones of the actor are, as they are also in the ones of its body parts. */
    public void prepare(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        if (!this.isRoot())
        {
            ModifierRuleHost.prepare(maps, context, tick, this.ordered);
        }
    }

    /** The outermost one, which says what of the form is copied. */
    public CopyGenerator generator()
    {
        return this.generators.get(0);
    }

    /** Whether it is the actor itself. */
    public boolean isRoot()
    {
        return this.prefix.isEmpty();
    }

    /** @return the modifiers after the generator, which act on its copies as a group */
    public Set<Modifier> resultSide()
    {
        return CopyPhases.resultSide(this.ordered, this.generator().modifier());
    }
}
