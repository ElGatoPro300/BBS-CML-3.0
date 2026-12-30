package mchorse.bbs_mod.cubic.ik;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the name of a bone says about it: its side, and whether it is an arm or a leg. */
public final class ControlNames
{
    public enum Side
    {
        LEFT, RIGHT, CENTER
    }

    private static final Pattern CAMEL = Pattern.compile("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])");
    /** A name that has an arm or a leg as a word of its own, also with its side in front ("leftarm"). */
    private static final Pattern LIMB = Pattern.compile("(^|[^a-z])(left|right|l|r)?(arm|leg|brazo|pierna)([^a-z]|$)");
    private static final Pattern LEG = Pattern.compile("(^|[^a-z])(left|right|l|r)?(leg|foot|pierna|pie)([^a-z]|$)");
    private static final Pattern LEFT = Pattern.compile("(^|[^a-z])(left[a-z]*|l|larm|lleg|izquierd[ao]|izq)([^a-z]|$)");
    private static final Pattern RIGHT = Pattern.compile("(^|[^a-z])(right[a-z]*|r|rarm|rleg|derech[ao]|der)([^a-z]|$)");

    private ControlNames()
    {}

    public static boolean isArmOrLeg(String name)
    {
        return LIMB.matcher(split(name)).find();
    }

    public static boolean isLeg(String name)
    {
        return LEG.matcher(split(name)).find();
    }

    public static Side getSide(String name)
    {
        String words = split(name);
        Matcher left = LEFT.matcher(words);
        Matcher right = RIGHT.matcher(words);

        return left.find() == right.find() ? Side.CENTER : left.reset().find() ? Side.LEFT : Side.RIGHT;
    }

    private static String split(String name)
    {
        return name == null ? "" : CAMEL.matcher(name).replaceAll(" ").toLowerCase(Locale.ROOT);
    }
}
