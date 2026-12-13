import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks that writing only the changes gives the same line as writing every tick, with fewer keyframes. */
public final class InsertIfChangedCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        double[] values = {0, 0, 0, 5, 5, 5, 5, 7, 7, 7, 7, 7, 7, 2, 2, 2.5, 2.5};
        KeyframeChannel<Double> every = new KeyframeChannel<>("a", KeyframeFactories.DOUBLE);
        KeyframeChannel<Double> changed = new KeyframeChannel<>("b", KeyframeFactories.DOUBLE);

        for (int tick = 0; tick < values.length; tick++)
        {
            every.insert(tick, values[tick]);
            changed.insertIfChanged(tick, values[tick]);
        }

        for (float tick = 0F; tick <= values.length - 1; tick += 0.25F)
        {
            double a = every.interpolate(tick);
            double b = changed.interpolate(tick);

            expect("same value at " + tick + ": " + a + " vs " + b, Math.abs(a - b) < 1e-9);
        }

        expect("fewer keyframes (" + changed.getKeyframes().size() + " of " + every.getKeyframes().size() + ")", changed.getKeyframes().size() < every.getKeyframes().size());

        KeyframeChannel<Double> still = new KeyframeChannel<>("c", KeyframeFactories.DOUBLE);

        for (int tick = 0; tick < 100; tick++)
        {
            still.insertIfChanged(tick, 3D);
        }

        expect("a value that never changes is one keyframe", still.getKeyframes().size() == 1);

        still.insertIfChanged(100, 4D);

        expect("the change after a gap has a hold before it", still.getKeyframes().size() == 3 && still.getKeyframes().get(1).getTick() == 99F);
        expect("the hold keeps the old value", still.interpolate(98.5F) == 3D);

        still.insertIfChanged(100, 6D);

        expect("the same tick written again takes the new value", still.getKeyframes().size() == 3 && still.interpolate(100F) == 6D);

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("InsertIfChangedCheck passed");
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
