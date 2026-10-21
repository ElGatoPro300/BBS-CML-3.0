import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPhases;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Checks which side of a Trail a modifier stands on, and that the filter of the pose playback applies only that side. */
public class TrailPhasesCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static ShakeModifier shake(float amount)
    {
        ShakeModifier shake = new ShakeModifier();

        shake.amount.set(amount);

        return shake;
    }

    private static double offset(Form form, Predicate<Modifier> accept)
    {
        Transform transform = new Transform();

        ModifierPosePlayback.applyToFormTransform(transform, form, ModifierKeyframeContext.FORM_DEFAULTS, null, 3.3F, null, accept);

        return Math.abs(transform.translate.x) + Math.abs(transform.translate.y) + Math.abs(transform.translate.z)
            + Math.abs(transform.rotate.x) + Math.abs(transform.rotate.y) + Math.abs(transform.rotate.z);
    }

    public static void main(String[] args)
    {
        TrailModifier trail = new TrailModifier();
        TrailModifier other = new TrailModifier();
        ShakeModifier above = shake(1F);
        ShakeModifier below = shake(2F);
        ShakeModifier last = shake(3F);

        /* Sides */
        Set<Modifier> none = TrailPhases.resultSide(List.of(above, trail), trail);
        Set<Modifier> one = TrailPhases.resultSide(List.of(above, trail, below), trail);
        Set<Modifier> two = TrailPhases.resultSide(List.of(trail, below, last), trail);

        check(none.isEmpty(), "a Trail at the end of the stack has nothing on its result side");
        check(one.size() == 1 && one.contains(below) && !one.contains(above), "only what comes after the Trail is on its result side");
        check(two.size() == 2 && two.contains(below) && two.contains(last), "every modifier after the Trail is on its result side");
        check(TrailPhases.resultSide(List.of(above, below), trail).isEmpty(), "a Trail that is not in the list has no result side");

        List<Modifier> nested = List.of(trail, below, other, last);

        check(TrailPhases.resultSide(nested, trail).size() == 3 && TrailPhases.resultSide(nested, other).size() == 1, "each Trail of a nesting has its own result side");
        check(TrailPhases.sourceOnly(one).test(above) && !TrailPhases.sourceOnly(one).test(below), "the source filter lets the modifiers above the Trail through");
        check(!TrailPhases.resultOnly(one).test(above) && TrailPhases.resultOnly(one).test(below), "the result filter lets the modifiers below the Trail through");

        /* The filter of the playback: each side applies only its own modifiers */
        /* A form reads the global settings when it is built */
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "trail-phases-check.json")));

        BBSSettings.modifiersEnabled.set(true);

        Form form = new LabelForm();

        form.modifiers.add(above);
        form.modifiers.add(trail);
        form.modifiers.add(below);

        double all = offset(form, null);
        double source = offset(form, TrailPhases.sourceOnly(one));
        double result = offset(form, TrailPhases.resultOnly(one));
        double nothing = offset(form, modifier -> false);

        check(all > 0D && nothing == 0D, "the shakes move the form and an empty filter moves nothing");
        check(source > 0D && result > 0D, "each side moves the form on its own");
        check(source != all && result != all && source != result, "neither side applies the other's shake");

        /* The frame: an offset below the Trail keeps the direction of the group, one above it turns with the copy */
        Matrix4f copy = new Matrix4f().rotateY((float) Math.toRadians(90D));
        Matrix4f offsetMatrix = new Matrix4f().translation(1F, 0F, 0F);
        Vector3f local = copy.mul(offsetMatrix, new Matrix4f()).getTranslation(new Vector3f());
        Vector3f group = offsetMatrix.mul(copy, new Matrix4f()).getTranslation(new Vector3f());

        check(Math.abs(group.x - 1F) < 1.0E-5F && Math.abs(group.z) < 1.0E-5F, "an offset applied outside the copy rotation keeps the direction of the group");
        check(Math.abs(local.x) < 1.0E-5F && Math.abs(local.z + 1F) < 1.0E-5F, "an offset applied inside the copy rotation turns with the copy");

        if (failures > 0)
        {
            System.out.println("TrailPhasesCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("TrailPhasesCheck OK");
    }
}
