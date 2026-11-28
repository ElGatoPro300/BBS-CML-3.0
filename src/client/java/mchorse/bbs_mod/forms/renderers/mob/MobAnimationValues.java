package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;

/**
 * The visual animation properties of a mob form, read once. A deferred draw (the soft queue) runs after the form states
 * of its moment are undone, so what it needs from the form has to be kept when it is queued.
 */
public record MobAnimationValues(
    boolean animationEnabled,
    float walkPosition,
    float walkStrength,
    float attackProgress,
    boolean baby,
    boolean sitting,
    boolean sheared,
    float eatingProgress,
    float swelling,
    boolean inWater,
    MobVisualStateApplier.Snapshot visual
)
{
    public MobAnimationValues(
        boolean animationEnabled,
        float walkPosition,
        float walkStrength,
        float attackProgress,
        boolean baby,
        boolean sitting,
        boolean sheared,
        float eatingProgress,
        float swelling,
        boolean inWater
    )
    {
        this(animationEnabled, walkPosition, walkStrength, attackProgress, baby, sitting, sheared, eatingProgress, swelling, inWater, null);
    }

    public static MobAnimationValues of(MobForm form)
    {
        return new MobAnimationValues(
            form.mobAnimationEnabled.get(),
            form.mobWalkPosition.get(),
            form.mobWalkStrength.get(),
            form.mobAttackProgress.get(),
            form.mobBaby.get(),
            form.mobSitting.get(),
            form.mobSheared.get(),
            form.mobEatingProgress.get(),
            form.mobSwelling.get(),
            form.mobInWater.get(),
            MobVisualStateApplier.Snapshot.of(form)
        );
    }
}
