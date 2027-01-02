package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puts the holes of a dissolve into the sources of a program, so it leaves out the pixels that fall on them. It works on the text and recognizes nothing of what the program does, so it serves
 * alike for the ones of the game, of the mod, of other mods and of the shader packs. With no holes ({@link #HOLES} at 0) the program does what it did.
 *
 * <p>A vertex tells where it is on the picture of the noise in the place of something that is the same for a whole draw (the overlay, or the light of a text), in sixteenths of a texel. That goes in
 * {@link #REST} in the meantime. A draw can have several groups, each one with its own, and then the two highest bits of each half say which one a vertex is of ({@link HoleBatch}).</p>
 */
public final class HoleSourcePatch
{
    /** What all the names start with. */
    public static final String HOLE = "bbsHole";
    /** 1 while there are holes, and 2 when the vertices say which group they are of too. */
    public static final String HOLES = "bbsHoles";
    /** For each group: a block is gone when its noise is less than the first number. The other ones are the most of {@link #ENDS} that counts, the least there is in them, and how much further they go. */
    public static final String AMOUNTS = "bbsHoleAmounts";
    /** How many blocks are gone in each place of the box of each group, one in each byte ({@link HoleAmounts#grid}). */
    public static final String ENDS = "bbsHoleEnds";
    /** The whole numbers each group takes of them. */
    public static final int ENDS_WORDS = (HoleAmounts.COUNT + 3) / 4;
    public static final String REST = "bbsHoleRest";
    public static final String SAMPLER = "bbsHoleNoise";
    /**
     * The one of {@link mchorse.bbs_mod.effects.color.render.PackBodyMask}. A graphics card with few textures ({@link #limitTextures}) has only one for both, as some packs have hardly any left: there
     * what needs the two at once has no holes.
     */
    public static final String SHARED_SAMPLER = "bbsBodyMask";
    /** An attribute only for the place, for the programs whose vertices have nothing that can give it theirs: who draws with them has to give it. */
    public static final String PLACE = "bbsHolePlace";
    /** The last one every graphics card has: the game, Iris and the mod use the ones before. */
    public static final int PLACE_LOCATION = 15;
    private static final int ENOUGH_TEXTURES = 32;
    private static final Pattern VERSION = Pattern.compile("(?m)^\\s*#version\\s+(\\d+).*$");
    private static final String SPOT = "bbsHoleSpot";
    private static final String GROUP = "bbsHoleGroup";
    private static final String GROUP_OF = "bbsHoleGroupOf";
    private static final int ENDS_SIZE = ENDS_WORDS * HolePicture.MOST_GROUPS / 4;
    private static final String END = "bbsHoleEnd";
    private static final String IS_HOLE = "bbsIsHole";
    private static final String SLOT = "bbsHoleSlot()";
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{");

    private static boolean few;

    /** @param textures how many textures a program can read at once */
    static void limitTextures(int textures)
    {
        few = textures < ENOUGH_TEXTURES;
    }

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
        String declaration = "in ivec2 " + slot + "; uniform int " + HOLES + "; uniform ivec2 " + REST + "[" + HolePicture.MOST_GROUPS + "]; out vec2 " + SPOT + "; flat out int " + GROUP + "; "
            + "int " + GROUP_OF + "() { return " + HOLES + " > 1 ? (" + slot + ".x >> 14 & 3) | (" + slot + ".y >> 14 & 3) << 2 : 0; } "
            + "ivec2 " + SLOT + " { bool own = " + HOLES + " == 0 || " + HOLES + " > 1 && all(lessThan(" + slot + " & 16383, ivec2(" + HolePicture.SOLID * HolePicture.PARTS + "))); return own ? " + slot + " : " + REST + "[" + GROUP_OF + "()]; } ";
        String start = GROUP + " = " + GROUP_OF + "(); " + SPOT + " = vec2(" + HOLES + " > 1 ? " + slot + " & 16383 : " + slot + ") / 16.0; ";

        if (slot.equals(PLACE))
        {
            return atMain(placed(source), "layout(location = " + PLACE_LOCATION + ") " + declaration, start);
        }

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

    /** An old version of the language has to be told that an attribute says where it is. */
    private static String placed(String source)
    {
        Matcher version = VERSION.matcher(source);

        return version.find() && Integer.parseInt(version.group(1)) < 330 ? source.substring(0, version.end()) + "\n#extension GL_ARB_explicit_attrib_location : enable" + source.substring(version.end()) : source;
    }

    /** @return the same source when it cannot be told where it starts, or it has the holes already */
    public static String fragment(String source)
    {
        if (!canBePatched(source))
        {
            return source;
        }

        boolean shared = few && Pattern.compile("\\b" + SHARED_SAMPLER + "\\b").matcher(source).find();
        String sampler = shared ? SHARED_SAMPLER : SAMPLER;
        String declaration = "uniform int " + HOLES + "; uniform vec4 " + AMOUNTS + "[" + HolePicture.MOST_GROUPS + "]; " + (shared ? "" : "uniform sampler2D " + sampler + "; ")
            + "uniform uvec4 " + ENDS + "[" + ENDS_SIZE + "]; in vec2 " + SPOT + "; flat in int " + GROUP + "; " + test(sampler);

        return atMain(source, declaration, "if (" + HOLES + " != 0 && " + IS_HOLE + "()) { discard; } ");
    }

    /** The functions that say whether the pixel is on a hole. */
    private static String test(String sampler)
    {
        String far = "ivec3(low.x + %d, low.y + %d, low.z + %d)";
        String[] rows = new String[4];

        for (int i = 0; i < rows.length; i++)
        {
            rows[i] = "mix(" + END + "(" + far.formatted(0, i & 1, i >> 1) + "), " + END + "(" + far.formatted(1, i & 1, i >> 1) + "), part.x)";
        }

        int side = HoleAmounts.SIDE;

        return "float " + END + "(ivec3 at) { int i = at.x + at.y * " + side + " + at.z * " + side * side + "; int word = " + GROUP + " * " + ENDS_WORDS + " + i / 4; "
            + "return float(" + ENDS + "[word / 4][word % 4] >> uint(i % 4 * 8) & 255u) / 255.0; } "
            + "bool " + IS_HOLE + "() { vec4 block = texelFetch(" + sampler + ", ivec2(" + SPOT + "), 0); vec4 amounts = " + AMOUNTS + "[" + GROUP + "]; float gone = amounts.x; "
            + "if (amounts.y > 0.0) { vec3 at = block.yzw * " + (side - 1) + ".0; ivec3 low = min(ivec3(at), ivec3(" + (side - 2) + ")); vec3 part = at - vec3(low); "
            + "gone = max(gone, min(amounts.y, amounts.z + amounts.w * mix(mix(" + rows[0] + ", " + rows[1] + ", part.y), mix(" + rows[2] + ", " + rows[3] + ", part.y), part.z))); } "
            + "return block.x < gone; } ";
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
