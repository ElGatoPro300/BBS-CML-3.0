package mchorse.bbs_mod.rendering.shadow;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The registry of shadow patches. The first patch that recognizes the source
 * wins. To support another pack, add a {@link PackShadowPatch} here and a
 * sample of its shadow program to {@code tools/checks/ShadowDitherCheck}.
 */
public final class PackShadowPatches
{
    private static final List<PackShadowPatch> PATCHES = List.of(
        new Complementary(),
        new Bsl(),
        new PhotonVertex(),
        new PhotonFragment(),
        new Bliss()
    );

    private PackShadowPatches()
    {}

    /** Adds the dither to a shadow program of a known pack; any other source is returned as it is. */
    public static String process(String source)
    {
        if (source == null || source.isEmpty() || ShadowDitherSource.isPatched(source))
        {
            return source;
        }

        for (PackShadowPatch patch : PATCHES)
        {
            String patched = patch.patch(source);

            if (!patched.equals(source))
            {
                return patched;
            }
        }

        return source;
    }

    /** Complementary: the shadow program that ends with the natural shadow calculation. */
    private static final class Complementary implements PackShadowPatch
    {
        private static final Pattern SATURATED_OUTPUT = Pattern.compile(
            "gl_FragData\\[0\\]\\s*=\\s*vec4\\(\\s*saturateColors\\(\\s*color1\\.rgb\\s*,\\s*\\w*SHADOW_SATURATION\\s*\\)\\s*,\\s*color1\\.a\\s*\\)\\s*;"
        );

        @Override
        public String pack()
        {
            return "Complementary";
        }

        @Override
        public String patch(String source)
        {
            if (!source.contains("DoNaturalShadowCalculation"))
            {
                return source;
            }

            String dither = ShadowDitherSource.block("glColor.a", "    ");
            String patched = ShadowDitherSource.withUniform(source);

            if (patched.contains("gl_FragData[0] = color1;"))
            {
                return patched.replace("gl_FragData[0] = color1;", dither + "    gl_FragData[0] = color1;");
            }

            if (patched.contains("shadowColor = color1;"))
            {
                return patched.replace("shadowColor = color1;", dither + "    shadowColor = color1;");
            }

            /* The Euphoria Patches build: the color goes out saturated, in one expression. By the time the patch runs the shader curves of BBS may have prefixed the option (bbs_SHADOW_SATURATION) */
            Matcher saturated = SATURATED_OUTPUT.matcher(patched);

            if (saturated.find())
            {
                return saturated.replaceFirst(Matcher.quoteReplacement(dither + "    " + saturated.group()));
            }

            return source;
        }
    }

    /** BSL: the shadow program with the premultiplied material test and the albedo output. */
    private static final class Bsl implements PackShadowPatch
    {
        @Override
        public String pack()
        {
            return "BSL";
        }

        @Override
        public String patch(String source)
        {
            if (!source.contains("float premult = float(mat > 0.98") || !source.contains("gl_FragData[0] = albedo;"))
            {
                return source;
            }

            String dither = ShadowDitherSource.block("color.a", "\t");

            return ShadowDitherSource.withUniform(source).replace("\tgl_FragData[0] = albedo;", dither + "\tgl_FragData[0] = albedo;");
        }
    }

    /** Photon, vertex stage: only the tint colour reaches the fragment stage, so the vertex alpha is forwarded. */
    private static final class PhotonVertex implements PackShadowPatch
    {
        @Override
        public String pack()
        {
            return "Photon (vertex)";
        }

        @Override
        public String patch(String source)
        {
            boolean photon = source.contains("flat out vec3 tint")
                && source.contains("tint = gl_Color.rgb")
                && (source.contains("distort_shadow_space") || source.contains("shadow_clip_pos") || source.contains("material_mask"));

            if (!photon || !source.contains("flat out vec3 tint;") || !source.contains("tint = gl_Color.rgb;"))
            {
                return source;
            }

            return source
                .replace("flat out vec3 tint;", "flat out vec3 tint;\nflat out float " + ShadowDitherSource.VARYING + ";")
                .replace("tint = gl_Color.rgb;", "tint = gl_Color.rgb;\n\t" + ShadowDitherSource.VARYING + " = gl_Color.a;");
        }
    }

    /** Photon, fragment stage: the dither goes after every texture-alpha discard, on the forwarded alpha. */
    private static final class PhotonFragment implements PackShadowPatch
    {
        private static final Pattern TEXTURE_ALPHA_DISCARD = Pattern.compile(
            "if\\s*\\(\\s*base_color\\.a\\s*<\\s*0\\.1\\s*\\)\\s*\\{\\s*discard\\s*;\\s*\\}"
        );

        @Override
        public String pack()
        {
            return "Photon (fragment)";
        }

        @Override
        public String patch(String source)
        {
            boolean photon = source.contains("shadowcolor0_out") && source.contains("flat in vec3 tint") && source.contains("base_color.a");

            if (!photon || !source.contains("flat in vec3 tint;"))
            {
                return source;
            }

            String patched = ShadowDitherSource.withUniform(source).replace("flat in vec3 tint;", "flat in vec3 tint;\nflat in float " + ShadowDitherSource.VARYING + ";");
            String dither = ShadowDitherSource.block(ShadowDitherSource.VARYING, "\t");
            Matcher matcher = TEXTURE_ALPHA_DISCARD.matcher(patched);

            if (!matcher.find())
            {
                return source;
            }

            StringBuilder out = new StringBuilder();

            matcher.reset();

            while (matcher.find())
            {
                matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group() + "\n" + dither));
            }

            matcher.appendTail(out);

            return out.toString();
        }
    }

    /**
     * Bliss: its own stochastic transparency reads the texture alpha. For a BBS caster the dither uses the
     * vertex alpha (the form opacity), the native one is turned off so leaves do not fade twice, and a hard
     * texture-alpha cutout keeps the holes of leaves empty.
     */
    private static final class Bliss implements PackShadowPatch
    {
        private static final Pattern FRAG_DATA = Pattern.compile(
            "gl_FragData\\[0]\\s*=\\s*vec4\\(\\s*texture2D\\(\\s*tex\\s*,\\s*texcoord\\.xy\\s*\\)\\.rgb\\s*\\*\\s*color\\.rgb\\s*,\\s*texture2DLod\\(\\s*tex\\s*,\\s*texcoord\\.xy\\s*,\\s*0\\s*\\)\\.a\\s*\\)\\s*;"
        );

        @Override
        public String pack()
        {
            return "Bliss";
        }

        @Override
        public String patch(String source)
        {
            boolean bliss = source.contains("Stochastic_Transparent_Shadows")
                && source.contains("blueNoise")
                && source.contains("texture2DLod")
                && source.contains("gl_FragData[0]");

            if (!bliss || !FRAG_DATA.matcher(source).find())
            {
                return source;
            }

            String cutout = "\tif (" + ShadowDitherSource.UNIFORM + " > 0.5 && texture2DLod(tex, texcoord.xy, 0).a < 0.1) discard;\n";
            String dither = cutout + ShadowDitherSource.block("color.a", "\t");
            String patched = ShadowDitherSource.withUniform(source)
                .replace("if (Stochastic_Transparent_Shadows)", "if (Stochastic_Transparent_Shadows && " + ShadowDitherSource.UNIFORM + " < 0.5)")
                .replace("if(Stochastic_Transparent_Shadows)", "if(Stochastic_Transparent_Shadows && " + ShadowDitherSource.UNIFORM + " < 0.5)");
            Matcher matcher = FRAG_DATA.matcher(patched);

            if (!matcher.find())
            {
                return source;
            }

            return patched.substring(0, matcher.start()) + dither + matcher.group() + patched.substring(matcher.end());
        }
    }
}
