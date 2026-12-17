import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.capture.nbt.NbtSampleTicks;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.LinearRun;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.NumericCut;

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
        counters();
        snapping();
        trackValues();
        trackLines();
        sampleTicks();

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

        expect("an integer at a step of three is not stretched, so no value is off by one", ints.getKeyframes().size() == 20 && ints.interpolate(7F) == 21);

        KeyframeChannel<Double> wrap = new KeyframeChannel<>("i", KeyframeFactories.DOUBLE);
        double[] yaw = {170, 175, 180, -175, -170};

        for (int tick = 0; tick < yaw.length; tick++)
        {
            wrap.insertLinear(tick, yaw[tick]);
        }

        expect("a yaw that wraps breaks the line", wrap.getKeyframes().size() == 4 && wrap.getKeyframes().get(2).getValue() == -175D);
    }

    /** The writer of the NBT tracks: a step, unless the value goes on as a counter. */
    private static void step(KeyframeChannel<Integer> channel, int tick, int value)
    {
        if (channel.canExtendLine(tick, value))
        {
            channel.extendLine(tick, value);

            return;
        }

        int index = channel.insert(tick, value);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }

    private static NbtTrackValue on(NbtValueKind kind, Object payload)
    {
        return new NbtTrackValue(true, kind, payload);
    }

    private static void trackValues()
    {
        NbtTrackValue[] values = {on(NbtValueKind.BYTE, 1), on(NbtValueKind.SHORT, 300), on(NbtValueKind.INT, -7), on(NbtValueKind.LONG, 9_000_000_000L), on(NbtValueKind.FLOAT, 1.5F), on(NbtValueKind.DOUBLE, 2.25D), on(NbtValueKind.STRING, "hi"), on(NbtValueKind.COMPLEX, "{a:1}"), new NbtTrackValue(false, NbtValueKind.FLOAT, 0.5F)};

        for (NbtTrackValue value : values)
        {
            BaseType data = KeyframeFactories.NBT_VALUE.toData(value);
            NbtTrackValue back = KeyframeFactories.NBT_VALUE.fromData(data);

            expect("a value of the track of a key is saved and read back: " + value, back.equals(value) && back.kind() == value.kind() && back.enabled() == value.enabled());
        }

        expect("the factory compares and copies", KeyframeFactories.NBT_VALUE.compare(values[0], on(NbtValueKind.BYTE, 1)) && !KeyframeFactories.NBT_VALUE.compare(values[0], on(NbtValueKind.INT, 1)) && KeyframeFactories.NBT_VALUE.copy(values[2]).equals(values[2]));
        expect("a value that is not data gives the empty one", KeyframeFactories.NBT_VALUE.fromData(new mchorse.bbs_mod.data.types.StringType("x")).enabled());
        expect("a payload converts back to its NBT value", values[0].toType() instanceof mchorse.bbs_mod.data.types.ByteType && values[8].toType() == null && NbtTrackValue.of(values[3].toType()).equals(values[3]));

        KeyframeChannel<NbtTrackValue> channel = new KeyframeChannel<>("v", KeyframeFactories.NBT_VALUE);

        channel.insert(0, on(NbtValueKind.FLOAT, 0F), false);
        channel.insert(10, on(NbtValueKind.FLOAT, 10F), false);
        channel.insert(20, new NbtTrackValue(false, NbtValueKind.FLOAT, 10F), false);

        expect("between two present numbers the value is a line", channel.interpolate(5F).payload().equals(5F) && channel.interpolate(5F).enabled());
        expect("a disabled keyframe holds the one before it", !channel.interpolate(25F).enabled() && channel.interpolate(15F).payload().equals(10F));
        expect("a value that goes absent does not blend with the next one", !channel.interpolate(20F).enabled());

        KeyframeChannel<NbtTrackValue> strings = new KeyframeChannel<>("s", KeyframeFactories.NBT_VALUE);

        strings.insert(0, on(NbtValueKind.STRING, "a"), false);
        strings.insert(10, on(NbtValueKind.STRING, "b"), false);

        expect("a string holds until the next keyframe", strings.interpolate(7F).payload().equals("a"));

        KeyframeChannel<NbtTrackValue> kinds = new KeyframeChannel<>("k", KeyframeFactories.NBT_VALUE);

        kinds.insert(0, on(NbtValueKind.INT, 3), false);
        kinds.insert(10, on(NbtValueKind.FLOAT, 8F), false);

        expect("two kinds are not blended", kinds.interpolate(5F).payload().equals(3));
    }

    private static void trackLines()
    {
        KeyframeChannel<NbtTrackValue> reals = new KeyframeChannel<>("r", KeyframeFactories.NBT_VALUE);

        for (int tick = 0; tick < 100; tick++)
        {
            reals.insertLinear(tick, on(NbtValueKind.FLOAT, 2F + tick * 0.5F));
        }

        expect("a float of a track that goes on at the same step is two keyframes (" + reals.getKeyframes().size() + ")", reals.getKeyframes().size() == 2 && Math.abs((Float) reals.interpolate(57F).payload() - (2F + 57 * 0.5F)) < 1e-4);

        KeyframeChannel<NbtTrackValue> up = new KeyframeChannel<>("u", KeyframeFactories.NBT_VALUE);
        KeyframeChannel<NbtTrackValue> down = new KeyframeChannel<>("d", KeyframeFactories.NBT_VALUE);

        for (int tick = 0; tick < 200; tick++)
        {
            counter(up, tick, 100 + tick);
            counter(down, tick, 500 - tick);
        }

        boolean exact = true;

        for (int tick = 0; tick < 200; tick++)
        {
            exact &= up.interpolate(tick).payload().equals(100 + tick) && down.interpolate(tick).payload().equals(500 - tick);
        }

        expect("a counter of a track is two keyframes per run (" + up.getKeyframes().size() + ", " + down.getKeyframes().size() + ") and exact", up.getKeyframes().size() <= 3 && down.getKeyframes().size() <= 3 && exact);

        KeyframeChannel<NbtTrackValue> cut = new KeyframeChannel<>("c", KeyframeFactories.NBT_VALUE);

        for (int tick = 0; tick < 5; tick++)
        {
            cut.insertLinear(tick, on(NbtValueKind.FLOAT, tick * 2F));
        }

        cut.insertLinear(5, new NbtTrackValue(false, NbtValueKind.FLOAT, 8F));
        cut.insertLinear(6, on(NbtValueKind.FLOAT, 12F));
        cut.insertLinear(7, on(NbtValueKind.FLOAT, 14F));

        expect("a keyframe that says the key is absent cuts the line", !cut.interpolate(5F).enabled() && cut.interpolate(4F).payload().equals(8F) && cut.interpolate(7F).payload().equals(14F) && cut.interpolate(6F).enabled());

        KeyframeChannel<NbtTrackValue> appears = new KeyframeChannel<>("a", KeyframeFactories.NBT_VALUE);

        appears.insert(49, new NbtTrackValue(false, NbtValueKind.BYTE, 1), false);
        appears.insert(50, on(NbtValueKind.BYTE, 1), false);

        expect("a key that shows up later is absent before", !appears.interpolate(0F).enabled() && !appears.interpolate(49F).enabled() && appears.interpolate(50F).enabled());
    }

    private static void sampleTicks()
    {
        KeyframeChannel<NbtTrackValue> line = new KeyframeChannel<>("l", KeyframeFactories.NBT_VALUE);
        KeyframeChannel<NbtTrackValue> steps = new KeyframeChannel<>("s", KeyframeFactories.NBT_VALUE);

        line.insert(10, on(NbtValueKind.FLOAT, 0F), false);
        line.insert(14, on(NbtValueKind.FLOAT, 4F), false);
        steps.insert(20, on(NbtValueKind.STRING, "a"), false);
        steps.insert(30, on(NbtValueKind.STRING, "b"), false);

        java.util.SortedSet<Float> ticks = NbtSampleTicks.of(java.util.List.of(line, steps));

        expect("a line gives every tick inside it, a step only its keyframes: " + ticks, ticks.equals(new java.util.TreeSet<>(java.util.List.of(10F, 11F, 12F, 13F, 14F, 20F, 30F))));
    }

    private static void counter(KeyframeChannel<NbtTrackValue> channel, int tick, int value)
    {
        NbtTrackValue wrapped = on(NbtValueKind.INT, value);

        if (channel.canExtendLine(tick, wrapped))
        {
            channel.extendLine(tick, wrapped);

            return;
        }

        int index = channel.insert(tick, wrapped);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }

    private static void snapping()
    {
        expect("a value within float noise of a whole number is that number", NumericCut.toInt(20.999999D) == 21 && NumericCut.toInt(7.0000001D) == 7 && NumericCut.toLong(8_999_999_999.99999D) == 9_000_000_000L);
        expect("any other value is cut as before", NumericCut.toInt(20.5D) == 20 && NumericCut.toInt(-2.5D) == -2 && NumericCut.toInt(20.9D) == 20 && NumericCut.toInt(-0.9D) == 0);
        expect("a whole number stays", NumericCut.toInt(5D) == 5 && NumericCut.toInt(-5D) == -5);

        KeyframeChannel<Integer> line = new KeyframeChannel<>("s", KeyframeFactories.INTEGER);

        line.insert(0, 0, false);
        line.insert(19, 19, false);

        boolean exact = true;

        for (int tick = 0; tick <= 19; tick++)
        {
            exact &= line.interpolate(tick) == tick;
        }

        expect("a line of integers gives back every whole tick", exact);
        expect("a value between two ticks is still cut", line.interpolate(10.5F) == 10);
    }

    private static void counters()
    {
        KeyframeChannel<Integer> up = new KeyframeChannel<>("u", KeyframeFactories.INTEGER);
        KeyframeChannel<Integer> down = new KeyframeChannel<>("d", KeyframeFactories.INTEGER);

        for (int tick = 0; tick < 200; tick++)
        {
            up.insertLinear(tick, 100 + tick);
            down.insertLinear(tick, 500 - tick);
        }

        expect("a counter that goes up is two keyframes (" + up.getKeyframes().size() + " of 200)", up.getKeyframes().size() == 2);
        expect("a counter that goes down is two keyframes (" + down.getKeyframes().size() + " of 200)", down.getKeyframes().size() == 2);

        boolean exact = true;

        for (int tick = 0; tick < 200; tick++)
        {
            exact &= up.interpolate(tick) == 100 + tick && down.interpolate(tick) == 500 - tick;
        }

        expect("the counters give back every whole tick", exact);

        KeyframeChannel<Integer> long1000 = new KeyframeChannel<>("l", KeyframeFactories.INTEGER);

        for (int tick = 0; tick < 1000; tick++)
        {
            long1000.insertLinear(tick, 7 + tick);
        }

        boolean allExact = true;

        for (int tick = 0; tick < 1000; tick++)
        {
            allExact &= long1000.interpolate(tick) == 7 + tick;
        }

        expect("a run of 1000 ticks is cut every 256 ticks (" + long1000.getKeyframes().size() + " of 1000)", long1000.getKeyframes().size() >= 5 && long1000.getKeyframes().size() <= 8);
        expect("the cut run is still exact at every tick", allExact);

        KeyframeChannel<Long> longs = new KeyframeChannel<>("m", KeyframeFactories.LONG);

        for (int tick = 0; tick < 100; tick++)
        {
            longs.insertLinear(tick, 9_000_000_000L + tick);
        }

        boolean longsExact = true;

        for (int tick = 0; tick < 100; tick++)
        {
            longsExact &= longs.interpolate(tick) == 9_000_000_000L + tick;
        }

        expect("a long counter is two keyframes and exact (" + longs.getKeyframes().size() + " of 100)", longs.getKeyframes().size() == 2 && longsExact);

        KeyframeChannel<Integer> gap = new KeyframeChannel<>("g", KeyframeFactories.INTEGER);

        gap.insertLinear(0, 0);
        gap.insertLinear(1, 1);
        gap.insertLinear(5, 5);

        expect("a gap between ticks at the same step is still a line only when exact", gap.getKeyframes().size() <= 3);

        KeyframeChannel<Integer> two = new KeyframeChannel<>("t", KeyframeFactories.INTEGER);

        for (int tick = 0; tick < 10; tick++)
        {
            two.insertLinear(tick, tick * 2);
        }

        expect("a step of two is not stretched", two.getKeyframes().size() == 10);

        KeyframeChannel<Boolean> flag = new KeyframeChannel<>("b", KeyframeFactories.BOOLEAN);

        for (int tick = 0; tick < 10; tick++)
        {
            flag.insertLinear(tick, tick % 2 == 0);
        }

        expect("a boolean is never a line", flag.getKeyframes().size() == 10 && !flag.canExtendLine(10F, true));

        KeyframeChannel<Integer> id = new KeyframeChannel<>("i", KeyframeFactories.INTEGER);

        step(id, 0, 3);
        step(id, 60, 7);
        step(id, 200, 3);

        expect("an id that jumps stays a step", id.getKeyframes().size() == 3 && id.interpolate(59F) == 3 && id.interpolate(60F) == 7 && id.interpolate(199F) == 7);

        KeyframeChannel<Integer> timer = new KeyframeChannel<>("w", KeyframeFactories.INTEGER);

        step(timer, 9, 40);
        step(timer, 10, 41);

        for (int tick = 11; tick < 60; tick++)
        {
            step(timer, tick, 31 + tick);
        }

        step(timer, 80, 5);

        boolean timerExact = true;

        for (int tick = 10; tick < 60; tick++)
        {
            timerExact &= timer.interpolate(tick) == 31 + tick;
        }

        expect("a counter written as steps becomes lines (" + timer.getKeyframes().size() + " keyframes for 52 ticks)", timer.getKeyframes().size() <= 5);
        expect("it is exact at every whole tick", timerExact);
        expect("it holds the last value after the run, as a step", timer.interpolate(70F) == 90 && timer.interpolate(80F) == 5);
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
