package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The axes of the Trails of a draw, with the way of the limbs of the generators that measure it ({@link CopyGenerator#measuresLimbs()}). That way is known from the poses
 * of the past, and which ones are needed is only known once the copies are planned: they are planned as if every limb had gone far, and again once it is known.
 */
public final class CopyTravels implements TrailAxisProvider
{
    private final TrailAxisProvider axes;
    private final List<CopyGenerator> measuring = new ArrayList<>();
    private final Map<CopyGenerator, TrailAxis> travels = new HashMap<>();

    /** Gives the way of some bones. */
    @FunctionalInterface
    public interface Source
    {
        /**
         * @param bones by form, with {@link PieceReach#FORM} for the base transform of one
         * @return {@code null} when it is not known
         */
        TrailAxis of(Map<Form, Set<String>> bones, MotionFrame frame, double cutDistance);
    }

    /** @return the bones that were chosen by themselves; what is only brought along goes with them. All the ones of the form when there is no choice to make */
    private static Map<Form, Set<String>> bonesOf(Form form, CopyReach reach, boolean bodyParts)
    {
        Map<Form, Set<String>> bones = new IdentityHashMap<>();

        if (reach == null)
        {
            collectBones(form, bodyParts, bones);

            return bones;
        }

        reach.forms().forEach((each, shown) ->
        {
            Set<String> limbs = shown.limbs();

            if (shown.self())
            {
                limbs.addAll(FormUtilsClient.getBones(each));
                limbs.add(PieceReach.FORM);
            }

            if (!limbs.isEmpty())
            {
                bones.put(each, limbs);
            }
        });

        return bones;
    }

    /** A form without bones goes as its base transform does. */
    private static void collectBones(Form form, boolean bodyParts, Map<Form, Set<String>> out)
    {
        List<String> bones = FormUtilsClient.getBones(form);

        out.put(form, bones.isEmpty() ? Set.of(PieceReach.FORM) : new HashSet<>(bones));

        for (BodyPart part : bodyParts ? form.parts.getAllTyped() : List.<BodyPart>of())
        {
            if (part.getForm() != null)
            {
                collectBones(part.getForm(), true, out);
            }
        }
    }

    public CopyTravels(TrailAxisProvider axes, List<CopyGenerator> generators, ModifierKeyframeMaps maps)
    {
        this.axes = axes;

        for (CopyGenerator generator : generators)
        {
            if (generator.measuresLimbs(maps))
            {
                this.measuring.add(generator);
            }
        }
    }

    /** Whether no generator measures its limbs: there is nothing to plan twice. */
    public boolean isEmpty()
    {
        return this.measuring.isEmpty();
    }

    /** From now on every limb went far. */
    public void open()
    {
        this.measuring.forEach((generator) -> this.travels.put(generator, TrailLimbTravel.FAR));
    }

    /** From now on they went as far as they did; one that is not known goes as the form. */
    public void measure(CopySource from, Form form, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, Source source)
    {
        for (CopyGenerator generator : this.measuring)
        {
            this.travels.put(generator, source.of(bonesOf(form, CopyLimbFilter.reach(from, generator, form, context, maps, tick), generator.copiesBodyParts(context, maps, tick)), generator.measuredFrame(), generator.cutDistance()));
        }
    }

    @Override
    public TrailAxis of(TrailModifier trail, boolean distance)
    {
        return this.axes.of(trail, distance);
    }

    @Override
    public TrailAxis travel(CopyGenerator generator)
    {
        return this.travels.get(generator);
    }
}
