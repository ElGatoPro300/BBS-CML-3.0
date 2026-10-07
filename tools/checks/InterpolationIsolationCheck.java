import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;

/** A nested legacy caller must not corrupt a numeric sample owned by another caller. */
public final class InterpolationIsolationCheck
{
    public static void main(String[] args)
    {
        IInterp probe = new Probe();

        check(probe.interpolate(10D, 30D, 0.25D) == 15D, "double sample owns its context");
        check(probe.interpolate(10F, 30F, 0.25F) == 15F, "float sample owns its context");
        check(probe.interpolate(-10D, 10D, 30D, 50D, 0.25D) == 15D, "keyframe sample owns its context");

        System.out.println("PASS: 3 interpolation isolation checks");
    }

    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            throw new AssertionError(description);
        }
    }

    private static final class Probe implements IInterp
    {
        @Override
        public double interpolate(InterpContext sample)
        {
            /* Deterministically reproduce an unrelated caller overwriting the legacy scratch context. */
            IInterp.context.set(1000D, -1000D, 0.9D);

            return sample.a + (sample.b - sample.a) * sample.x;
        }

        @Override
        public String getKey()
        {
            return "isolation_probe";
        }

        @Override
        public int getKeyCode()
        {
            return 0;
        }
    }
}
