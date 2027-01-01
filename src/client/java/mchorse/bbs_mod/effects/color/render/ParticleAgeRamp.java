package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityCollect;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityTables;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;

/**
 * The colour plan the modifiers give a particle of a given age. The Variables rules read the age as {@code var.particle.age} (the life
 * of an instance), so the stack is evaluated once for each age as it is for a copy of a Trail with that life, and the result is the
 * plan the particles of that age are coloured with: a rule that moves the time of a colour modifier by the age makes each particle
 * run its own animation. Only a host with keyed values has rules (a film or a state, not a preview), and a form with none needs no
 * ramp at all, since the plan is the same for every age.
 */
public final class ParticleAgeRamp
{
    private ParticleAgeRamp()
    {}

    /** @return whether rules are in force on the form now, so the plan can depend on the age */
    public static boolean applies(Form form)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;
        ModifierKeyframeMaps maps = frame.getMaps();

        return frame.isExplicit() && maps != null && maps.getEvaluationOverrides() != null && !maps.getEvaluationOverrides().isEmpty();
    }

    /**
     * Evaluates the colour modifiers of the form for a particle of this age. The frame of the form is given the instance for the
     * length of the call and its own back after, which makes the next reader of the frame evaluate its rules again.
     */
    public static ColorPassPlan planAt(Form form, int age)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;
        InstanceContext original = frame.getInstance();

        frame.setInstance(InstanceContext.builder(InstanceContext.ROOT, 0, 1).life(age).build());

        try
        {
            ModifierCapabilityTables tables = ModifierCapabilityCollect.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(),
                frame.getContextModifiers(), BBSPrograms.getColorLimits(), frame.getRealTick());

            return tables.color();
        }
        finally
        {
            frame.setInstance(original);
        }
    }
}
