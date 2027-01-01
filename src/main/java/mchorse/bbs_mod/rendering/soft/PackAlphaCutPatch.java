package mchorse.bbs_mod.rendering.soft;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Some shader packs leave out what has less than a tenth of alpha in their own code, apart from the test Iris adds. There the limit is
 * replaced by the one of Iris, which is the same tenth for everything but what fades. Pure Java, works on the source text.
 */
public final class PackAlphaCutPatch
{
    /** The limit of Iris, which it declares in the programs it adds its test to. */
    private static final String LIMIT = "iris_currentAlphaTest";
    private static final Pattern DECLARED = Pattern.compile("uniform\\s+float\\s+" + LIMIT + "\\s*;");
    private static final Pattern CUT = Pattern.compile("(if\\s*\\(\\s*\\w+\\s*\\.\\s*a\\s*<\\s*)0?\\.10*[fF]?(\\s*\\)\\s*\\{?\\s*discard\\b)");
    /** The programs whose limit in Iris is a tenth too. */
    private static final List<String> NAMES = List.of("entities_", "block_entity", "be_translucent", "particles", "textured_color");

    private PackAlphaCutPatch()
    {}

    public static String patch(String program, String fragment)
    {
        if (program == null || fragment == null || NAMES.stream().noneMatch(program::startsWith))
        {
            return fragment;
        }

        Matcher declared = DECLARED.matcher(fragment);

        if (!declared.find())
        {
            return fragment;
        }

        /* What comes before the declaration cannot read it */
        int from = declared.end();
        Matcher cut = CUT.matcher(fragment.substring(from));

        return fragment.substring(0, from) + cut.replaceAll("$1" + LIMIT + "$2");
    }
}
