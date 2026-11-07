import mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer;
import mchorse.bbs_mod.effects.color.render.iris.PackEmissionAdapter;

/**
 * Checks, without a graphics context, that the adapter of the emission boost rewrites the entity program of a pack by structure and
 * leaves alone the one it does not recognize.
 */
public class PackEmissionCheck
{
    private static int failures;

    private static final String VERTEX = """
        #version 150
        in vec3 iris_Position;
        uniform mat4 iris_ModelViewMat;
        out vec2 texCoord;
        void main() { texCoord = vec2(0.5); gl_Position = vec4(iris_Position, 1.0); }
        """;

    private static String fragment(String body)
    {
        return """
            #version 150
            uniform sampler2D tex;
            in vec2 texCoord;
            out vec4 fragColor;
            void DoLighting(inout vec4 color, vec3 pos, float smoothness, float emission) { color.rgb += emission; }
            void main() {
                vec4 color = texture(tex, texCoord);
            """ + body + """
                fragColor = color;
            }
            """;
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    public static void main(String[] args) throws Exception
    {
        String patched = ColorMaskShaderTransformer.transform(VERTEX, fragment("float emission = 0.0; DoLighting(color, vec3(0.0), 0.0, emission);")).fragment();

        check(patched.contains("(emission + bbsEmission)") && patched.contains("uniform float bbsEmission"), "Complementary: the emission given to the lighting is raised by the uniform, which is declared");

        String none = ColorMaskShaderTransformer.transform(VERTEX, fragment("float emission = 0.0; color.rgb += emission;")).fragment();

        check(!none.contains("bbsEmission"), "a program with no lighting call of that shape is not touched");

        String twice = ColorMaskShaderTransformer.transform(VERTEX, fragment("float emission = 0.0; DoLighting(color, vec3(0.0), 0.0, emission); DoLighting(color, vec3(1.0), 0.0, emission);")).fragment();

        check(!twice.contains("bbsEmission"), "an ambiguous program (two lighting calls) is not touched");

        String other = ColorMaskShaderTransformer.transform(VERTEX, fragment("float glow = 0.0; DoLighting(color, vec3(0.0), 0.0, glow);")).fragment();

        check(!other.contains("bbsEmission"), "a lighting call whose last argument is not the emission is not touched");
        check(patched.contains("uniform sampler2D bbsBodyMask") && patched.contains("uniform int bbsUseMask") && patched.contains("discard") && patched.indexOf("bbsUseMask != 0") > patched.indexOf("void main"), "the program reads the silhouette of the body: the uniforms are declared and the first thing main does is leave out the fragments it covers");
        check(PackEmissionAdapter.ALL.size() >= 1 && "Complementary".equals(PackEmissionAdapter.ALL.get(0).name()), "the list of adapters starts with Complementary");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("PackEmissionCheck OK");
    }
}
