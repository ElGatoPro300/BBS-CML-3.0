import mchorse.bbs_mod.effects.color.render.iris.GlintAlphaMaskAdapter;

/**
 * Checks the patch of the glint program of a shader pack with the program of Complementary 5.8.1 as Iris hands it over: the vertex shader carries the texel of the model, the fragment
 * shader discards by a mask only while it is on, the patch is not applied twice, and a program that is not the expected one is not touched.
 */
public class GlintAlphaMaskCheck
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

    private static final String VERTEX = "#version 330 core\nuniform mat4 iris_TextureMat;\nin vec3 iris_Position;\nin vec2 iris_UV0;\nout float iris_FogFragCoord;\nout vec2 texCoord;\nout vec4 glColor;\nvoid main() {\niris_FogFragCoord = 0.0f;\ngl_Position = ftransform();\ntexCoord = (iris_TextureMat * vec4(iris_UV0, 0.0f, 1.0f)).xy;\nglColor = vec4(1.0);\n}\n";
    private static final String FRAGMENT = "#version 330 core\nuniform sampler2D tex;\nin vec2 texCoord;\nin vec4 glColor;\nlayout(location = 0) out vec4 iris_FragData0;\nvoid main() {\nvec4 color = texture(tex, texCoord);\ncolor *= glColor;\niris_FragData0 = color;\nif (!(iris_FragData0.a > 0.0)) {\ndiscard;\n}\n}\n";

    public static void main(String[] args)
    {
        String vertex = GlintAlphaMaskAdapter.vertex(VERTEX);
        String fragment = GlintAlphaMaskAdapter.fragment(FRAGMENT);

        check(vertex != null && fragment != null, "the program of the pack is recognized");

        if (vertex == null || fragment == null)
        {
            System.out.println("FAIL (stopped)");
            System.exit(1);
        }

        check(vertex.contains("out vec2 bbsTexel;"), "the vertex shader declares the texel");
        check(vertex.indexOf("out vec2 bbsTexel;") < vertex.indexOf("void main"), "the texel is declared before main");
        check(vertex.indexOf("bbsTexel = iris_UV0;") > vertex.indexOf("texCoord = (iris_TextureMat"), "the texel is set after texCoord");
        check(vertex.indexOf("bbsTexel = iris_UV0;") < vertex.indexOf("glColor = vec4(1.0);"), "the texel is set inside main, before the rest");
        check(fragment.contains("uniform sampler2D bbsMask;") && fragment.contains("uniform int bbsMaskOn;") && fragment.contains("in vec2 bbsTexel;"), "the fragment shader declares the mask");
        check(fragment.indexOf("uniform int bbsMaskOn;") < fragment.indexOf("void main"), "the mask is declared before main");
        check(fragment.indexOf("bbsMaskOn != 0") > fragment.indexOf("void main") && fragment.indexOf("bbsMaskOn != 0") < fragment.indexOf("vec4 color = texture(tex, bbsCoord);"), "the discard comes before the sample of the glint image");
        check(fragment.indexOf("vec2 bbsCoord = bbsGlintCoord(texCoord);") > fragment.indexOf("void main") && fragment.indexOf("vec2 bbsCoord = bbsGlintCoord(texCoord);") < fragment.indexOf("bbsMaskOn != 0"), "the derivatives are taken before the discard");
        check(!fragment.contains("texture(tex, texCoord)") && fragment.contains("texture(tex, bbsCoord)"), "the glint image is read at the coordinate of the Form mapping when it is on");
        check(fragment.contains("uniform mat4 iris_TextureMat;") && fragment.contains("dFdx(bbsFormPos)") && fragment.contains("plane * 2.0"), "the Form mapping is made in the fragment shader, two units for a block");
        check(vertex.contains("out vec3 bbsFormPos;") && vertex.contains("uniform mat4 bbsToForm;") && vertex.contains("bbsFormPos = (bbsToForm * vec4(iris_Position, 1.0)).xyz;"), "the vertex shader carries the position in the space of the form");
        check(GlintAlphaMaskAdapter.fragment(FRAGMENT.replace("texture(tex, texCoord)", "texture(tex, texCoord) + texture(tex, texCoord)")) == null, "two samples of the glint image are not recognized");
        check(fragment.contains("texture(bbsMask, bbsTexel).a < 0.1"), "the discard reads the alpha of the texel");
        check(GlintAlphaMaskAdapter.vertex(vertex) == null && GlintAlphaMaskAdapter.fragment(fragment) == null, "a patched program is not patched again");
        check(GlintAlphaMaskAdapter.vertex("void main() { gl_Position = vec4(0.0); }") == null, "another vertex shader is not recognized");
        check(GlintAlphaMaskAdapter.fragment("uniform sampler2D tex;\nvoid main() { }") == null, "a fragment shader that does not use texCoord is not recognized");
        check(GlintAlphaMaskAdapter.vertex("texCoord = (iris_TextureMat * vec4(iris_UV0, 0.0f, 1.0f)).xy;\nvoid main() { }") == null, "the line must be inside main");

        String transforms = "layout(std140) uniform iris_DynamicTransforms { mat4 TextureMat; } iris_transforms;\n";
        String modernVertex = VERTEX.replace("uniform mat4 iris_TextureMat;", transforms).replace("iris_TextureMat *", "iris_transforms.TextureMat *");
        String modernFragment = FRAGMENT.replace("uniform sampler2D tex;", transforms + "uniform sampler2D tex;");
        String patchedModernVertex = GlintAlphaMaskAdapter.vertex(modernVertex);
        String patchedModernFragment = GlintAlphaMaskAdapter.fragment(modernFragment);

        check(patchedModernVertex != null && patchedModernFragment != null, "the Iris 1.21.11 transform block is recognized");
        check(patchedModernFragment != null && patchedModernFragment.contains("return (iris_transforms.TextureMat *")
            && !patchedModernFragment.contains("uniform mat4 iris_TextureMat;"), "Form mapping uses the live transform block");

        if (failures > 0)
        {
            System.out.println(failures + " failures");
            System.exit(1);
        }

        System.out.println("GlintAlphaMaskCheck OK");
    }
}
