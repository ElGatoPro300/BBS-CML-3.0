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

        String expandedRotation = "vec2(cos(sunPathRotation * 0.01745329251994), -sin(sunPathRotation * 0.01745329251994))";
        String[] expandedVectors = {
            "vec3(-sin(ang), cos(ang) * " + expandedRotation + ") * 2000.0",
            "vec3(0.0, " + expandedRotation + " * 2000.0)"
        };

        for (String vector : expandedVectors)
        {
            String source = "#version 330 core\nuniform mat4 gbufferModelView; out vec4 result;"
                + "const float sunPathRotation=30.0; void main(){ float ang=0.2;"
                + "result=gbufferModelView*vec4(" + vector + ",1.0); }";
            String patched = SolarShaderTransformer.transform(source);

            if (!patched.contains("bbsRotateCelestial(vec4")) throw new AssertionError("Expanded solar constructor was missed");
            if (!patched.equals(SolarShaderTransformer.transform(patched))) throw new AssertionError("Expanded vector rotated twice");

            String[] unrelated = {
                source.replace("sunPathRotation", "otherRotation"),
                source.replace("gbufferModelView*", "otherMatrix*").replace("uniform mat4 gbufferModelView;", "uniform mat4 otherMatrix;"),
                source.replace("gbufferModelView*", ""),
                source.replace("cos(sunPathRotation", "sin(sunPathRotation")
            };

            for (String other : unrelated)
            {
                if (!other.equals(SolarShaderTransformer.transform(other))) throw new AssertionError("Unrelated expanded vector changed");
            }
        }

        System.out.println("PASS legacy and expanded Overworld/End celestial constructors, idempotence and unrelated shader preservation");
    }
}
