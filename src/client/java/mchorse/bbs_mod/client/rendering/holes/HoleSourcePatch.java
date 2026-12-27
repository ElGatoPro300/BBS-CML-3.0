package mchorse.bbs_mod.client.rendering.holes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puts the holes of a dissolve into the sources of a program, so it leaves out the pixels that fall on them. It works on the text and recognizes nothing of what the program does, so it serves
 * alike for the ones of the game, of the mod, of other mods and of the shader packs. With no holes ({@link #HOLES} at 0) the program does what it did.
 *
 * <p>A vertex tells where it is on the picture of the noise in the place of something that is the same for a whole draw (the overlay, or the light of a text), in sixteenths of a texel. That goes in
 * {@link #REST} in the meantime.</p>
 */
public final class HoleSourcePatch
{
    /** 1 while there are holes. */
    public static final String HOLES = "bbsHoles";
    /** A block is gone when its noise is less than this. */
    public static final String AMOUNT = "bbsHoleAmount";
    public static final String REST = "bbsHoleRest";
    public static final String SAMPLER = "bbsHoleNoise";
    /** The one of {@link mchorse.bbs_mod.effects.color.render.PackBodyMask}, where the program has it: some packs have hardly a texture left, and nothing asks for both yet. */
    public static final String SHARED_SAMPLER = "bbsBodyMask";
    private static final String SPOT = "bbsHoleSpot";
    private static final String SLOT = "bbsHoleSlot()";
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{");

    private HoleSourcePatch()
    {}

    /**
     * @param slot the attribute that tells the place
     * @return the same source when it cannot be told where it starts, or it has the holes already
     */
    public static String vertex(String source, String slot)
    {
        if (!canBePatched(source))
        {
            return source;
        }

        Matcher declared = Pattern.compile("(layout\\s*\\([^)]*\\)\\s*)?\\bin\\s+(i?)vec2\\s+" + slot + "\\s*;").matcher(source);
        String declaration = "in ivec2 " + slot + "; uniform int " + HOLES + "; uniform ivec2 " + REST + "; out vec2 " + SPOT + "; ivec2 " + SLOT + " { return " + HOLES + " != 0 ? " + REST + " : " + slot + "; } ";
        String start = SPOT + " = vec2(" + slot + ") / 16.0; ";

        if (!declared.find())
        {
            return atMain(source, declaration, start);
        }

        /* All that reads it comes after it is declared. A few programs of the game declare whole numbers as they are not */
        String use = declared.group(2).isEmpty() ? "vec2(" + SLOT + ")" : SLOT;
        String layout = declared.group(1) == null ? "" : declared.group(1);
        String rest = source.substring(declared.end()).replaceAll("\\b" + slot + "\\b", Matcher.quoteReplacement(use));

        return source.substring(0, declared.start()) + layout + declaration + atMain(rest, "", start);
    }

    /** @return the same source when it cannot be told where it starts, or it has the holes already */
    public static String fragment(String source)
    {
        if (!canBePatched(source))
        {
            return source;
        }

        boolean shared = Pattern.compile("\\b" + SHARED_SAMPLER + "\\b").matcher(source).find();
        String sampler = shared ? SHARED_SAMPLER : SAMPLER;
        String declaration = "uniform int " + HOLES + "; uniform float " + AMOUNT + "; " + (shared ? "" : "uniform sampler2D " + sampler + "; ") + "in vec2 " + SPOT + "; ";

        return atMain(source, declaration, "if (" + HOLES + " != 0 && texelFetch(" + sampler + ", ivec2(" + SPOT + "), 0).r < " + AMOUNT + ") { discard; } ");
    }

    private static boolean canBePatched(String source)
    {
        return !source.contains(HOLES) && MAIN.matcher(source).find();
    }

    /** All in the line of the main function, so the lines of the errors of a pack stay the ones of its file. There can be several, for different settings, of which one is compiled. */
    private static String atMain(String source, String before, String first)
    {
        return MAIN.matcher(source).replaceAll(Matcher.quoteReplacement(before + "void main() { " + first));
    }
}
