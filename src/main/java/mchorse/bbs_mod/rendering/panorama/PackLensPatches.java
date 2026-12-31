package mchorse.bbs_mod.rendering.panorama;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lets the dark corners of a shader pack be taken away without another load of it. In a 360° video each of the six views would have its own, and they would be seen as a cube. The packs write
 * it in the same way: a color that is multiplied by something inside a condition with the name of the option. Zero-UI.
 */
public final class PackLensPatches
{
    /** 1 when the pack darkens the corners as it is set, 0 when it does not. */
    public static final String UNIFORM = "bbs_lens";

    private static final String OPTION = "VIGNETTE";
    private static final Pattern DIRECTIVE = Pattern.compile("^\\s*#\\s*(if|ifdef|ifndef|endif)\\b(.*)$");
    private static final Pattern MULTIPLIED = Pattern.compile("(?<![\\w.])([A-Za-z_]\\w*(?:\\.\\w+)?\\s*\\*=\\s*)([^;{}#]+);");

    private PackLensPatches()
    {}

    public static String process(String source)
    {
        int version = source.indexOf("#version");

        if (version < 0 || !source.contains(OPTION) || source.contains(UNIFORM))
        {
            return source;
        }

        StringBuilder out = new StringBuilder(source.length() + 256);
        StringBuilder block = new StringBuilder();
        int depth = 0;
        boolean changed = false;

        for (String line : source.split("(?<=\n)"))
        {
            Matcher directive = DIRECTIVE.matcher(line.stripTrailing());

            if (directive.matches())
            {
                boolean end = directive.group(1).equals("endif");

                if (depth > 0)
                {
                    depth += end ? -1 : 1;
                }
                else if (!end && withoutComment(directive.group(2)).contains(OPTION))
                {
                    depth = 1;
                    out.append(line);

                    continue;
                }

                if (depth == 0 && block.length() > 0)
                {
                    String patched = patch(block.toString());

                    changed |= !patched.contentEquals(block);
                    out.append(patched);
                    block.setLength(0);
                }
            }

            (depth > 0 ? block : out).append(line);
        }

        out.append(block);

        if (!changed)
        {
            return source;
        }

        int line = out.indexOf("\n", out.indexOf("#version"));

        return out.insert(line + 1, "uniform float " + UNIFORM + ";\n").toString();
    }

    private static String withoutComment(String line)
    {
        int comment = line.indexOf("//");

        return comment < 0 ? line : line.substring(0, comment);
    }

    private static String patch(String block)
    {
        return MULTIPLIED.matcher(block).replaceAll((match) -> Matcher.quoteReplacement(match.group(1) + "(1.0 + ((" + match.group(2) + ") - 1.0) * " + UNIFORM + ");"));
    }
}
