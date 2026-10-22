import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.modifiers.trail.MobStateBake;

/** Checks the animation states a Trail copy of a mob form reads back. */
public class MobTrailStateCheck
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

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.0001F;
    }

    private static MobAnimationState state(float pos, float swing, float yaw, boolean sneaking, int pose)
    {
        return new MobAnimationState(pos, 1F, swing, pos * 10F, yaw, 0F, sneaking, pose, EntityAngleOffsets.NONE);
    }

    public static void main(String[] args)
    {
        MobAnimationState a = state(0F, 0.2F, 350F, false, 0);
        MobAnimationState b = state(4F, 0.4F, 10F, true, 3);

        check(MobAnimationState.blend(a, b, 0D) == a && MobAnimationState.blend(a, b, 1D) == b, "the ends are the states themselves");

        MobAnimationState half = MobAnimationState.blend(a, b, 0.5D);

        check(near(half.limbPos(), 2F) && near(half.age(), 20F) && near(half.handSwing(), 0.3F), "numbers interpolate");
        check(near(half.headYaw() % 360F, 0F) || near(half.headYaw(), 360F), "an angle goes the short way round");
        check(MobAnimationState.blend(a, b, 0.4D).pose() == 0 && !MobAnimationState.blend(a, b, 0.4D).sneaking() && MobAnimationState.blend(a, b, 0.6D).pose() == 3 && MobAnimationState.blend(a, b, 0.6D).sneaking(), "the pose and sneaking come from the nearer state");

        MobAnimationState turned = new MobAnimationState(1F, 1F, 0F, 5F, 10F, 2F, false, 0, EntityAngleOffsets.NONE).withOffsets(new EntityAngleOffsets(4F, 1F, 3F));

        check(turned.headYaw() == 7F && turned.pitch() == 5F && turned.offsets().bodyYaw() == 4F, "a state baked with other angle offsets turns its relative head yaw against the body yaw and with the head yaw, and its pitch with its own");

        MobAnimationState aged = new MobAnimationState(1F, 1F, 0F, 12.75F, 0F, 0F, false, 0, EntityAngleOffsets.NONE);

        check(aged.wholeAge() == 12 && near(aged.delta(), 0.75F) && near(aged.wholeAge() + aged.delta(), aged.age()), "the age splits into the whole ticks the entity holds and the partial tick to draw with");

        MobAnimationState end = state(0F, 0.95F, 0F, false, 0);
        MobAnimationState start = state(1F, 0.05F, 0F, false, 0);

        check(near(MobAnimationState.blend(end, start, 0.25D).handSwing(), 0.95F) && near(MobAnimationState.blend(end, start, 0.75D).handSwing(), 0.05F), "a swing that starts over is not interpolated");

        MobStateBake bake = new MobStateBake();

        check(bake.isEmpty() && !bake.isArmed() && bake.at(0D) == null, "nothing is baked at first");

        bake.record(a);

        check(bake.isEmpty(), "nothing is recorded unless armed");

        bake.arm(10D, 20D);
        bake.record(a);
        bake.record(b);

        check(bake.isEmpty() == false && !bake.isArmed(), "one state is recorded per arming");

        bake.arm(12D, 20D);
        bake.record(b);

        check(near(bake.at(11D).limbPos(), 2F), "a time between two frames is interpolated");
        check(bake.at(9D) == null && bake.at(13D) == null, "a time the history does not reach is not covered");

        bake.clear();

        check(bake.isEmpty() && bake.at(11D) == null, "clearing forgets everything");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("MobTrailStateCheck OK");
    }
}
