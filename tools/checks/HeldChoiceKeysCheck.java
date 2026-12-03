import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks the interpolation the new keys of the choices of a Texture Transition are given. */
public final class HeldChoiceKeysCheck
{
    private static int failures;

    @SuppressWarnings("unchecked")
    public static void main(String[] args)
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        KeyframeChannel<Float> mode = (KeyframeChannel<Float>) maps.getOrCreate("instances/a/expanded/mode", KeyframeFactories.FLOAT);
        KeyframeChannel<Float> other = (KeyframeChannel<Float>) maps.getOrCreate("instances/a/expanded/block_size", KeyframeFactories.FLOAT);

        mode.insert(10F, 1F);
        other.insert(10F, 1F);
        check(mode.get(0).getInterpolation().getInterp() == Interpolations.CONST, "the first key of a choice holds");
        check(other.get(0).getInterpolation().getInterp() != Interpolations.CONST, "other tracks are left as they were");

        mode.insert(30F, 2F);
        check(mode.get(1).getInterpolation().getInterp() == Interpolations.CONST, "a later key goes as the one before it");

        mode.get(1).getInterpolation().setInterp(Interpolations.LINEAR);
        mode.insert(40F, 3F);
        mode.insert(20F, 3F);
        check(mode.get(3).getInterpolation().getInterp() == Interpolations.LINEAR, "a blend that was asked for goes on");
        check(mode.get(1).getInterpolation().getInterp() == Interpolations.CONST, "a key between two takes the one before");

        mode.insert(0F, 1F);
        check(mode.get(0).getInterpolation().getInterp() == Interpolations.CONST, "a key before the first goes as the first");

        mode.get(0).getInterpolation().setInterp(Interpolations.LINEAR);
        mode.insert(0F, 2F);
        check(mode.get(0).getInterpolation().getInterp() == Interpolations.LINEAR, "writing over a key leaves its interpolation");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("HeldChoiceKeysCheck ok");
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }
}
