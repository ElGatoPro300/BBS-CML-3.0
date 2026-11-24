import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.trail.TrailFactors;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks the factor that scales the opacity of every copy of a Trail as a whole: the enabled fade times the envelope. */
public class TrailFactorsCheck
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

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < 1.0E-4D;
    }

    public static void main(String[] args)
    {
        ModifierKeyframeContext context = ModifierKeyframeContext.FILM_REPLAY;
        TrailModifier trail = new TrailModifier();

        check(near(TrailFactors.master(trail, context, null, 3F), 1D), "a Trail with nothing set is at full strength");

        trail.envelope.set(0.5F);
        check(near(TrailFactors.master(trail, context, null, 3F), 0.5D), "the envelope scales the opacity of every copy");

        trail.envelope.set(0F);
        check(near(TrailFactors.master(trail, context, null, 3F), 0D), "an envelope of 0 leaves no copy (the Trail is not active)");

        trail.envelope.set(1F);
        trail.muted.set(true);
        check(near(TrailFactors.master(trail, context, null, 3F), 0D), "the eye button still wins");

        trail.muted.set(false);
        trail.enabled.set(false);
        trail.envelope.set(0.5F);
        check(near(TrailFactors.master(trail, context, null, 3F), 0D), "a disabled Trail stays off whatever the envelope");

        /* Keyed envelope: 1 at tick 0, 0 at tick 10 */
        TrailModifier keyed = new TrailModifier();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        String path = ModifierKeyframePaths.path(keyed.instanceId.get(), maps.getActiveBank(keyed.instanceId.get()), "envelope");
        @SuppressWarnings("unchecked")
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate(path, KeyframeFactories.FLOAT);

        channel.insert(0F, 1F, false);
        channel.insert(10F, 0F, false);

        check(near(TrailFactors.master(keyed, context, maps, 0F), 1D), "a keyed envelope reads its first key");
        check(near(TrailFactors.master(keyed, context, maps, 10F), 0D), "a keyed envelope reads its last key");
        check(TrailFactors.master(keyed, context, maps, 5F) < 1D, "a keyed envelope fades in between");

        if (failures > 0)
        {
            System.out.println("TrailFactorsCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("TrailFactorsCheck OK");
    }
}
