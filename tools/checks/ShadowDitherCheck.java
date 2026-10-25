import mchorse.bbs_mod.rendering.shadow.PackShadowPatches;
import mchorse.bbs_mod.rendering.shadow.ShadowDitherSource;

/** Checks the shadow dither patches against small samples shaped like each pack's shadow program. */
public class ShadowDitherCheck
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

    private static void patched(String name, String source)
    {
        String out = PackShadowPatches.process(source);

        check(!out.equals(source), name + " is patched");
        check(out.contains(ShadowDitherSource.MARKER), name + " has the dither");
        check(out.contains("uniform float " + ShadowDitherSource.UNIFORM + ";") || out.contains("flat in float bbs_gl_color_a;"), name + " declares what it reads");
        check(PackShadowPatches.process(out).equals(out), name + " patching twice changes nothing");
    }

    public static void main(String[] args)
    {
        patched("Complementary", "#version 330 compatibility\nvoid DoNaturalShadowCalculation(){}\nvoid main() {\n    gl_FragData[0] = color1;\n}\n");
        patched("Complementary (shadowColor)", "#version 330 compatibility\nvoid DoNaturalShadowCalculation(){}\nvoid main() {\n    shadowColor = color1;\n}\n");
        patched("BSL", "#version 120\nvoid main() {\n\tfloat premult = float(mat > 0.98 && mat < 1.02);\n\tgl_FragData[0] = albedo;\n}\n");
        patched("Bliss", "#version 330\nvoid main() {\n\tif (Stochastic_Transparent_Shadows) { blueNoise(); }\n\tgl_FragData[0] = vec4(texture2D(tex, texcoord.xy).rgb * color.rgb, texture2DLod(tex, texcoord.xy, 0).a);\n}\n");

        String vertex = "#version 330\nflat out vec3 tint;\nvoid main() {\n\tshadow_clip_pos = vec3(0);\n\ttint = gl_Color.rgb;\n}\n";
        String vertexOut = PackShadowPatches.process(vertex);

        check(vertexOut.contains("flat out float bbs_gl_color_a;") && vertexOut.contains("bbs_gl_color_a = gl_Color.a;"), "Photon vertex forwards the alpha");
        check(PackShadowPatches.process(vertexOut).equals(vertexOut), "Photon vertex twice");

        String fragment = "#version 330\nflat in vec3 tint;\nlayout(location = 0) out vec4 shadowcolor0_out;\nvoid main() {\n\tvec4 base_color = texture(tex, uv);\n\tif (base_color.a < 0.1) { discard; }\n}\n";

        patched("Photon fragment", fragment);

        check(PackShadowPatches.process(fragment).contains("flat in float bbs_gl_color_a;"), "Photon fragment reads the forwarded alpha");

        /* A pack that is not recognized, or a recognized one missing an anchor, is returned as it is. */
        String other = "#version 330\nvoid main() { gl_FragData[0] = vec4(1.0); }\n";

        check(PackShadowPatches.process(other).equals(other), "unknown pack unchanged");

        String missing = "#version 330\nvoid DoNaturalShadowCalculation(){}\nvoid main() { }\n";

        check(PackShadowPatches.process(missing).equals(missing), "known pack with a missing anchor unchanged");
        check(PackShadowPatches.process("").equals(""), "empty source");
        check(ShadowDitherSource.block("a", "").contains("a < 0.999"), "threshold is the soft limit");

        System.out.println(failures == 0 ? "ALL OK" : failures + " failures");
    }
}
