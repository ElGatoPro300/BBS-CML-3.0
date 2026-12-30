import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.FocusMigration;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks that the depth of field of old effects clips becomes the focus of the camera, with old data as fixtures. */
public class FocusMigrationCheck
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
        return Math.abs(a - b) < 0.001D;
    }

    private static void key(ValueChannels channels, String id, double... ticksAndValues)
    {
        KeyframeChannel<Double> channel = channels.addChannel(id);

        for (int i = 0; i < ticksAndValues.length; i += 2)
        {
            channel.insert((float) ticksAndValues[i], ticksAndValues[i + 1]);
        }
    }

    private static double at(ValueChannels channels, String id, float tick)
    {
        return channels.get(id) instanceof KeyframeChannel<?> channel ? (Double) channel.interpolate(tick) : Double.NaN;
    }

    private static EffectsClip read(EffectsClip clip, boolean enabled)
    {
        MapType data = clip.toData().asMap();
        MapType groups = data.getMap("groups");

        groups.putBool("dof", enabled);
        data.put("groups", groups);

        EffectsClip read = new EffectsClip();

        read.fromData(data);

        return read;
    }

    private static boolean isOn(EffectsClip clip)
    {
        return ((ValueBoolean) ((ValueGroup) clip.groups).get("focus")).get();
    }

    private static boolean hasOld(ValueChannels channels)
    {
        return channels.getAllKeyframeChannels().stream().anyMatch((channel) -> channel.getId().startsWith("dof."));
    }

    public static void main(String[] args)
    {
        KeyframeFactories.setup();

        /* Keyframes: the times stay and the units change */
        EffectsClip clip = new EffectsClip();

        clip.animated.set(true);
        key(clip.channels, "dof.strength", 0D, 0D, 20D, 1D);
        key(clip.channels, "dof.focus_distance", 0D, 0.1D, 10D, 0.3D);
        key(clip.channels, "dof.focus_range", 5D, 0.05D, 10D, 0.2D);
        key(clip.channels, "grain.strength", 0D, 0.5D);

        EffectsClip read = read(clip, true);

        check(!hasOld(read.channels), "the old tracks are gone");
        check(near(at(read.channels, EffectsClip.FOCUS_STRENGTH, 20F), 22D / 1080D / 0.04D), "strength");
        check(near(at(read.channels, EffectsClip.FOCUS_DISTANCE, 0F), 160D / (9D + 160D / 768D)), "distance in blocks");
        check(near(at(read.channels, EffectsClip.FOCUS_DISTANCE, 10F), FocusMigration.getBlocks(0.3D)), "distance at the second keyframe");
        check(((KeyframeChannel<?>) read.channels.get(EffectsClip.FOCUS_SHARP)).getKeyframes().size() == 3, "the lens has the keyframes of both");
        check(near(at(read.channels, EffectsClip.FOCUS_SHARP, 10F), FocusMigration.getBlocks(0.4D) - FocusMigration.getBlocks(0.3D)), "sharp zone");
        check(near(at(read.channels, "grain.strength", 0F), 0.5D), "other effects stay");
        check(isOn(read), "it stays on");

        /* Saved and read again it does not change */
        EffectsClip again = new EffectsClip();

        again.fromData(read.toData());
        check(again.toData().toString().equals(read.toData().toString()), "reading it twice");

        check(!isOn(read(clip, false)), "it stays off");

        /* Without keyframes, and with nothing but the strength */
        EffectsClip still = new EffectsClip();

        key(still.staticValues, "dof.strength", 0D, 0.5D);

        EffectsClip readStill = read(still, true);

        check(near(at(readStill.staticValues, EffectsClip.FOCUS_DISTANCE, 0F), FocusMigration.getBlocks(0.15D)), "the old distance by default");
        check(at(readStill.staticValues, EffectsClip.FOCUS_FSTOP, 0F) > 0D, "aperture by default");

        /* With both, the one of the camera wins */
        EffectsClip both = new EffectsClip();

        key(both.staticValues, "dof.strength", 0D, 1D);
        key(both.staticValues, "focus.strength", 0D, 0.7D);
        key(both.staticValues, "focus.distance", 0D, 12D);

        EffectsClip readBoth = read(both, false);

        check(near(at(readBoth.staticValues, "focus.strength", 0F), 0.7D) && near(at(readBoth.staticValues, "focus.distance", 0F), 12D), "the focus of the camera wins");
        check(isOn(readBoth) && !hasOld(readBoth.staticValues), "and keeps its own switch");

        System.out.println(failures == 0 ? "Focus migration: OK" : failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
