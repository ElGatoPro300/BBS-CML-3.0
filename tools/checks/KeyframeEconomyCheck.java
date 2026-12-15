import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.LinearRun;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks that a value that goes on at the same step is kept as the keyframes of its start and its end. */
public final class KeyframeEconomyCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        lineTest();
        runs();
        steadyAndChanging();
        notLines();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("KeyframeEconomyCheck passed");
    }

    private static void lineTest()
    {
        expect("a point on the line continues it", LinearRun.continues(0, 0, 1, 2, 2, 4));
        expect("an uneven spacing is a line when the slope is the same", LinearRun.continues(0, 0, 1, 2, 4, 8));
        expect("a point off the line does not", !LinearRun.continues(0, 0, 1, 2, 2, 4.5));
        expect("a line that does not move is not a run", !LinearRun.continues(0, 3, 1, 3, 2, 3));
        expect("the end of a run that stops is not on the line", !LinearRun.continues(0, 0, 1, 2, 2, 2));
        expect("the ticks must grow", !LinearRun.continues(1, 0, 1, 2, 2, 4) && !LinearRun.continues(0, 0, 2, 2, 1, 1));
        expect("floating point noise is a line", LinearRun.continues(0, 0.1, 1, 0.2, 2, 0.30000000000000004));
        expect("a big value uses a relative tolerance", LinearRun.continues(0, 1000, 1, 1001, 2, 1002.0000001));
    }

    private static void runs()
    {
        KeyframeChannel<Double> every = new KeyframeChannel<>("a", KeyframeFactories.DOUBLE);
        KeyframeChannel<Double> economy = new KeyframeChannel<>("b", KeyframeFactories.DOUBLE);
        double[] values = new double[40];

        for (int tick = 0; tick < values.length; tick++)
        {
            values[tick] = tick < 10 ? 5 : tick < 30 ? 5 + (tick - 10) * 0.25 : 10;
        }

        for (int tick = 0; tick < values.length; tick++)
        {
            every.insert(tick, values[tick]);
            economy.insertLinear(tick, values[tick]);
        }

        for (float tick = 0F; tick <= values.length - 1; tick += 0.25F)
        {
            expect("same value at " + tick, Math.abs(every.interpolate(tick) - economy.interpolate(tick)) < 1e-6);
        }

        expect("a straight run is its start and its end (" + economy.getKeyframes().size() + " keyframes)", economy.getKeyframes().size() <= 5);

        KeyframeChannel<Double> running = new KeyframeChannel<>("r", KeyframeFactories.DOUBLE);

        for (int tick = 0; tick < 60; tick++)
        {
            running.insertLinear(tick, tick < 10 ? 2D : 2D + (tick - 10) * 0.5D);
        }

        expect("a value that still changes when the take ends has a keyframe at the last tick", running.getKeyframes().get(running.getKeyframes().size() - 1).getTick() == 59F && running.getKeyframes().size() == 3);
        expect("it is the same line at the end", Math.abs(running.interpolate(59F) - (2D + 49 * 0.5D)) < 1e-6);
    }

    private static void steadyAndChanging()
    {
        KeyframeChannel<Double> channel = new KeyframeChannel<>("c", KeyframeFactories.DOUBLE);

        for (int tick = 0; tick < 50; tick++)
        {
            channel.insertLinear(tick, 3D);
        }

        expect("a value that never changes is one keyframe", channel.getKeyframes().size() == 1);

        for (int tick = 50; tick < 80; tick++)
        {
            channel.insertLinear(tick, 3D + (tick - 49) * 2D);
        }

        expect("a run after a gap has the hold before it and one keyframe at the end", channel.getKeyframes().size() == 3 && channel.interpolate(48F) == 3D && channel.interpolate(49F) == 3D);
        expect("the run reaches its end", channel.interpolate(79F) == 3D + 30 * 2D);

        KeyframeChannel<Double> every = new KeyframeChannel<>("d", KeyframeFactories.DOUBLE);
        KeyframeChannel<Double> economy = new KeyframeChannel<>("e", KeyframeFactories.DOUBLE);
        double[] values = {1, 1, 2, 3, 4, 4, 4, 2, 0, -2, -2, 7, 7, 8, 9, 10, 10};

        for (int tick = 0; tick < values.length; tick++)
        {
            every.insert(tick, values[tick]);
            economy.insertLinear(tick, values[tick]);
        }

        for (float tick = 0F; tick <= values.length - 1; tick += 0.5F)
        {
            expect("same value with several runs at " + tick + ": " + every.interpolate(tick) + " vs " + economy.interpolate(tick), Math.abs(every.interpolate(tick) - economy.interpolate(tick)) < 1e-6);
        }

        expect("fewer keyframes (" + economy.getKeyframes().size() + " of " + every.getKeyframes().size() + ")", economy.getKeyframes().size() < every.getKeyframes().size());
    }

    private static void notLines()
    {
        KeyframeChannel<Double> steps = new KeyframeChannel<>("f", KeyframeFactories.DOUBLE);

        steps.insert(0, 0D);
        steps.insert(1, 1D);
        steps.getKeyframes().get(1).getInterpolation().setInterp(Interpolations.CONST);

        expect("a constant keyframe is not stretched", !steps.canExtendLine(2F, 2D));

        steps.insertLinear(2, 2D);

        expect("it adds a keyframe instead", steps.getKeyframes().size() == 3);

        KeyframeChannel<String> text = new KeyframeChannel<>("g", KeyframeFactories.STRING);

        text.insertLinear(0, "a");
        text.insertLinear(1, "b");
        text.insertLinear(2, "c");

        expect("a string is never a line", text.getKeyframes().size() == 3);

        KeyframeChannel<Integer> ints = new KeyframeChannel<>("h", KeyframeFactories.INTEGER);

        for (int tick = 0; tick < 20; tick++)
        {
            ints.insertLinear(tick, tick * 3);
        }

        expect("an integer is never stretched, so no value is off by one", ints.getKeyframes().size() == 20 && ints.interpolate(7F) == 21);

        KeyframeChannel<Double> wrap = new KeyframeChannel<>("i", KeyframeFactories.DOUBLE);
        double[] yaw = {170, 175, 180, -175, -170};

        for (int tick = 0; tick < yaw.length; tick++)
        {
            wrap.insertLinear(tick, yaw[tick]);
        }

        expect("a yaw that wraps breaks the line", wrap.getKeyframes().size() == 4 && wrap.getKeyframes().get(2).getValue() == -175D);
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures += 1;

            System.err.println("FAILED: " + name);
        }
    }
}
