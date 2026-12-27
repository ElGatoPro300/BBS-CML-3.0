package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;

import java.util.List;

/** The tracks the modifiers that follow the motion share, and which of them their stored options leave in use. Zero-UI. */
public final class MotionTracks
{
    public static final String WINDOW = "window";

    private static final List<String> SPEED = List.of("min_speed", "speed_fade");
    private static final List<String> TURN = List.of("min_turn", "turn_fade");
    private static final List<String> MANUAL = List.of("manual_x", "manual_y", "manual_z");

    /** One group for each section of the panel. */
    public static final List<DopeParamGroup> GROUPS = List.of(
        new DopeParamGroup("tolerance", List.of("min_speed", "speed_fade", "min_turn", "turn_fade")),
        new DopeParamGroup("direction", MANUAL)
    );

    private MotionTracks()
    {}

    /** Whether a track does something with the options of a modifier. One that does not keeps its keys. */
    public static boolean isUsed(Modifier modifier, String param)
    {
        if (!(modifier instanceof MotionModifier motion))
        {
            return true;
        }

        boolean manual = motion.manual.get();
        MotionTolerance.By by = MotionTolerance.By.fromId(motion.toleranceBy.get());

        if (MANUAL.contains(param))
        {
            return manual;
        }

        if (param.equals(WINDOW))
        {
            return !manual;
        }

        if (SPEED.contains(param))
        {
            return !manual && by != MotionTolerance.By.ROTATION;
        }

        return !TURN.contains(param) || !manual && by != MotionTolerance.By.SPEED;
    }

    /** Changes whenever {@link #isUsed} does. */
    public static String layoutKey(Modifier modifier)
    {
        return modifier instanceof MotionModifier motion ? motion.manual.get() + "/" + motion.toleranceBy.get() : "";
    }
}
