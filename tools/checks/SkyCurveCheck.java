import mchorse.bbs_mod.utils.iris.SolarShaderTransformer;

/** Tests the pack solar constructors, not arbitrary shader vectors. */
public class SkyCurveCheck
{
    public static void main(String[] args)
    {
        String[] vectors = {
            "vec3(-sin(ang), cos(ang) * sunRotationData) * 2000.0",
            "vec3(0.0, sunRotationData * 2000.0)"
        };

        for (String vector : vectors)
        {
            String source = "#version 330 core\nuniform mat4 gbufferModelView; out vec4 result;"
                + "void main(){ vec2 sunRotationData=vec2(1.0,0.0); float ang=0.2;"
                + "result=gbufferModelView*vec4(" + vector + ",1.0); }";
            String patched = SolarShaderTransformer.transform(source);

            if (!patched.contains("bbsRotateCelestial(vec4")) throw new AssertionError(patched);
            if (!patched.equals(SolarShaderTransformer.transform(patched))) throw new AssertionError("Repeated rotation");

            String unrelated = source.replace("sunRotationData", "otherDirection");

            if (!unrelated.equals(SolarShaderTransformer.transform(unrelated))) throw new AssertionError("Unrelated shader changed");
        }

        String noSolarConstructor = "#version 330 core\nvoid main(){ vec2 sunRotationData=vec2(1.0); gl_Position=vec4(0.0); }";

        if (!noSolarConstructor.equals(SolarShaderTransformer.transform(noSolarConstructor))) throw new AssertionError("Unrecognized contract changed");

        System.out.println("PASS Overworld/End celestial constructors, idempotence and unrelated shader preservation");
    }
}
