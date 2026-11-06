import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineShellBuilder;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

/**
 * Checks the geometry of the shell of a cube without a graphics context: where its vertices stand compared with the ones the
 * body draws, which way its triangles face, how far it stands from the cube, and which side each face belongs to.
 */
public class OutlineShellCheck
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

    private static String key(Vector3f v)
    {
        return String.format("%.4f,%.4f,%.4f", v.x + 0F, v.y + 0F, v.z + 0F).replace("-0.0000", "0.0000");
    }

    private static Matrix4f bodyMatrix(ModelCube cube)
    {
        /* What CubicCubeRenderer does with a cube */
        return new Matrix4f()
            .translate(cube.pivot.x / 16F, cube.pivot.y / 16F, cube.pivot.z / 16F)
            .rotateZ((float) Math.toRadians(cube.rotate.z))
            .rotateY((float) Math.toRadians(cube.rotate.y))
            .rotateX((float) Math.toRadians(cube.rotate.x))
            .translate(-cube.pivot.x / 16F, -cube.pivot.y / 16F, -cube.pivot.z / 16F);
    }

    private static float[][] emit(Method emit, ModelCube cube, float inflate) throws Exception
    {
        float[] vertices = new float[108];
        float[] normals = new float[108];
        float[] texCoords = new float[72];
        Object next = emit.invoke(null, cube, inflate, vertices, normals, texCoords, 0);

        check(((Integer) next) == 36, "a cube makes 36 vertices (6 faces, 2 triangles each)");

        return new float[][] {vertices, normals, texCoords};
    }

    private static void checkCube(Method emit, ModelCube cube, String label) throws Exception
    {
        cube.setupBoxUV(new Vector2f(0F, 0F), false);
        cube.generateQuads(64, 64);

        Matrix4f matrix = bodyMatrix(cube);

        /* The corners of the body, as the body draws them */
        Set<String> body = new HashSet<>();

        for (ModelQuad quad : cube.quads)
        {
            for (ModelVertex vertex : quad.vertices)
            {
                body.add(key(matrix.transformPosition(new Vector3f(vertex.vertex))));
            }
        }

        float[][] shell = emit(emit, cube, 0F);
        Set<String> corners = new HashSet<>();

        for (int i = 0; i < 36; i++)
        {
            corners.add(key(new Vector3f(shell[0][i * 3], shell[0][i * 3 + 1], shell[0][i * 3 + 2])));
        }

        check(body.size() == 8 && corners.equals(body), label + ": with no inflate the shell has the corners of the body, with the same transform");

        /* Every triangle faces into the box: its normal points to the center, and it is the normal that is stored */
        Vector3f center = matrix.transformPosition(new Vector3f(
            (cube.origin.x + cube.size.x / 2F) / 16F, (cube.origin.y + cube.size.y / 2F) / 16F, (cube.origin.z + cube.size.z / 2F) / 16F
        ));
        boolean inward = true;
        boolean stored = true;

        for (int t = 0; t < 12; t++)
        {
            Vector3f p0 = new Vector3f(shell[0][t * 9], shell[0][t * 9 + 1], shell[0][t * 9 + 2]);
            Vector3f p1 = new Vector3f(shell[0][t * 9 + 3], shell[0][t * 9 + 4], shell[0][t * 9 + 5]);
            Vector3f p2 = new Vector3f(shell[0][t * 9 + 6], shell[0][t * 9 + 7], shell[0][t * 9 + 8]);
            Vector3f normal = new Vector3f(p1).sub(p0).cross(new Vector3f(p2).sub(p0)).normalize();

            inward &= normal.dot(new Vector3f(center).sub(p0)) > 0F;
            stored &= normal.distance(new Vector3f(shell[1][t * 9], shell[1][t * 9 + 1], shell[1][t * 9 + 2])) < 0.001F;
        }

        check(inward, label + ": every triangle of the shell faces into the box, so culling the back faces keeps the far side");
        check(stored, label + ": the stored normal is the one of the triangle");

        /* Inflate: in the space of the cube the box stands that far from the cube on every side */
        float width = 2F;
        float[][] wide = emit(emit, cube, width);
        Matrix4f inverse = new Matrix4f(matrix).invert();
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (int i = 0; i < 36; i++)
        {
            Vector3f local = inverse.transformPosition(new Vector3f(wide[0][i * 3], wide[0][i * 3 + 1], wide[0][i * 3 + 2]));

            min.min(local);
            max.max(local);
        }

        float grow = (cube.inflate + width) / 16F;
        boolean exact = Math.abs(min.x - (cube.origin.x / 16F - grow)) < 0.0001F
            && Math.abs(min.y - (cube.origin.y / 16F - grow)) < 0.0001F
            && Math.abs(min.z - (cube.origin.z / 16F - grow)) < 0.0001F
            && Math.abs(max.x - ((cube.origin.x + cube.size.x) / 16F + grow)) < 0.0001F
            && Math.abs(max.y - ((cube.origin.y + cube.size.y) / 16F + grow)) < 0.0001F
            && Math.abs(max.z - ((cube.origin.z + cube.size.z) / 16F + grow)) < 0.0001F;

        check(exact, label + ": the shell stands the width plus the inflate of the cube away from it on every side");

        /* Each face of the cube has its own index, in the order of the sides */
        boolean sides = true;

        for (int face = 0; face < 6; face++)
        {
            for (int v = 0; v < 6; v++)
            {
                sides &= shell[2][(face * 6 + v) * 2] == face;
            }
        }

        check(sides, label + ": the six vertices of each face carry the index of that side");
    }

    public static void main(String[] args) throws Exception
    {
        Method emit = OutlineShellBuilder.class.getDeclaredMethod("emit", ModelCube.class, float.class, float[].class, float[].class, float[].class, int.class);

        emit.setAccessible(true);

        ModelCube plain = new ModelCube();

        plain.origin.set(-2F, 0F, -2F);
        plain.size.set(4F, 8F, 4F);
        checkCube(emit, plain, "a cube without rotation");

        ModelCube turned = new ModelCube();

        turned.origin.set(-1F, 2F, 3F);
        turned.size.set(3F, 5F, 2F);
        turned.pivot.set(0.5F, 4F, 4F);
        turned.rotate.set(15F, 30F, -20F);
        turned.inflate = 0.25F;
        checkCube(emit, turned, "a cube with pivot, rotation and its own inflate");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("OutlineShellCheck OK");
    }
}
