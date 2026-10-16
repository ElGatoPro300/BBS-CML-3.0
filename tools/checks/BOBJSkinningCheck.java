import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/** Reproducible parity checks and CPU microbenchmark; does not measure game FPS. */
public class BOBJSkinningCheck
{
    private static volatile float checksum;

    public static void main(String[] args) throws Exception
    {
        for (int influences = 0; influences <= 4; influences++)
        {
            check(synthetic(3000, influences), poses(32));
        }

        Path models = Path.of("src/client/resources/assets/bbs/assets/models/emoticons");

        for (String model : new String[] {"steve/default.bobj", "alex/slim.bobj", "steve_simple/default_simple_plus.bobj", "alex_simple/slim_simple_plus.bobj"})
        {
            try (InputStream stream = Files.newInputStream(models.resolve(model)))
            {
                BOBJLoader.BOBJData data = BOBJLoader.readData(stream);

                for (BOBJLoader.BOBJMesh mesh : data.meshes)
                {
                    BOBJLoader.CompiledData compiled = BOBJLoader.compileMesh(data, mesh);
                    check(compiled, poses(mesh.armature.bones.size()));
                    System.out.println("Parity: " + model + " / " + mesh.name + " (" + compiled.posData.length / 3 + " vertices)");
                }
            }
        }

        for (int influences : new int[] {1, 4})
        {
            benchmark(synthetic(24000, influences), poses(64), influences);
        }

        System.out.println("PASS: positions, normals, dominant bones, pose reuse, actor switching, projective matrices, palette resizing");
    }

    private static BOBJLoader.CompiledData synthetic(int vertices, int influences)
    {
        Random random = new Random(7123);
        float[] positions = new float[vertices * 3];
        float[] normals = new float[vertices * 3];
        int[] indices = new int[vertices * 4];
        float[] weights = new float[vertices * 4];
        Arrays.fill(indices, -1);

        for (int i = 0; i < positions.length; i++)
        {
            positions[i] = random.nextFloat() * 10F - 5F;
            normals[i] = random.nextFloat() * 2F - 1F;
        }

        for (int vertex = 0; vertex < vertices; vertex++)
        {
            for (int slot = 0; slot < influences; slot++)
            {
                indices[vertex * 4 + slot] = random.nextInt(32);
                weights[vertex * 4 + slot] = vertex % 7 == 0 ? 0.25F : random.nextFloat() + 0.01F;
            }
        }

        return new BOBJLoader.CompiledData(positions, new float[vertices * 2], normals, weights, indices, new int[0], null);
    }

    private static Matrix4f[][] poses(int bones)
    {
        Matrix4f[][] poses = new Matrix4f[8][bones];

        for (int pose = 0; pose < poses.length; pose++)
        {
            for (int bone = 0; bone < bones; bone++)
            {
                poses[pose][bone] = new Matrix4f().translation(pose * 0.3F, bone * 0.02F, -0.5F)
                    .rotateXYZ(pose * 0.1F, bone * 0.01F, 0.2F).scale(1.1F, 0.7F, 1.3F);
            }
        }

        return poses;
    }

    private static void check(BOBJLoader.CompiledData data, Matrix4f[][] poses)
    {
        BOBJSkinning skinning = new BOBJSkinning(data.posData, data.normData, data.boneIndexData, data.weightData);
        float[] expectedPositions = new float[data.posData.length];
        float[] expectedNormals = new float[data.normData.length];
        float[] actualPositions = new float[data.posData.length];
        float[] actualNormals = new float[data.normData.length];
        int[] picking = skinning.createPickingData();

        for (int vertex = 0; vertex < picking.length / 2; vertex++)
        {
            float maximum = -1F;
            int bone = 0;

            for (int slot = vertex * 4; slot < vertex * 4 + 4; slot++)
            {
                if (data.weightData[slot] > 0F && data.weightData[slot] > maximum)
                {
                    maximum = data.weightData[slot];
                    bone = Math.max(0, data.boneIndexData[slot]);
                }
            }

            if (picking[vertex * 2] != bone || picking[vertex * 2 + 1] != 0) throw new AssertionError("Picking ID");
        }

        /* A -> B -> A, and repeated passes, must use the resident pose rather than a frame cache. */
        for (int pose : new int[] {0, 1, 0, 2, 3, 4, 5, 6, 7})
        {
            if (!skinning.updatePose(poses[pose])) throw new AssertionError("Missed pose change");
            skinning.deform(actualPositions, actualNormals);
            baseline(data, poses[pose], expectedPositions, expectedNormals);
            assertClose(expectedPositions, actualPositions);
            assertClose(expectedNormals, actualNormals);
            Matrix4f[] copy = Arrays.stream(poses[pose]).map(Matrix4f::new).toArray(Matrix4f[]::new);
            if (skinning.updatePose(copy)) throw new AssertionError("Identical pose invalidated");
        }

        poses[0][0].m03(0.001F).m13(-0.002F).m23(0.003F);
        skinning.updatePose(poses[0]);
        skinning.deform(actualPositions, actualNormals);
        baseline(data, poses[0], expectedPositions, expectedNormals);
        assertClose(expectedPositions, actualPositions);
        assertClose(expectedNormals, actualNormals);
        Matrix4f[] larger = Arrays.copyOf(poses[0], poses[0].length + 1);
        larger[larger.length - 1] = new Matrix4f();
        if (!skinning.updatePose(larger)) throw new AssertionError("Palette resize");
        picking[0] = -100;
        if (skinning.createPickingData()[0] == -100) throw new AssertionError("Leaked picking storage");
    }

    private static void assertClose(float[] expected, float[] actual)
    {
        for (int i = 0; i < expected.length; i++)
        {
            if (!Float.isFinite(actual[i]) || Math.abs(expected[i] - actual[i]) > 0.00001F * Math.max(1F, Math.abs(expected[i])))
            {
                throw new AssertionError("Component " + i + ": " + expected[i] + " != " + actual[i]);
            }
        }
    }

    /** Original 3.0 CPU algorithm, retained only as an independent numerical baseline. */
    private static void baseline(BOBJLoader.CompiledData data, Matrix4f[] matrices, float[] positions, float[] normals)
    {
        Vector4f sum = new Vector4f();
        Vector4f result = new Vector4f(0F);
        Vector3f sumNormal = new Vector3f();
        Vector3f resultNormal = new Vector3f();
        Matrix3f normal = new Matrix3f();

        for (int vertex = 0; vertex < positions.length / 3; vertex++)
        {
            int offset = vertex * 3;
            int count = 0;

            for (int slot = vertex * 4; slot < vertex * 4 + 4; slot++)
            {
                float weight = data.weightData[slot];

                if (weight > 0F)
                {
                    Matrix4f matrix = matrices[data.boneIndexData[slot]];
                    sum.set(data.posData[offset], data.posData[offset + 1], data.posData[offset + 2], 1F);
                    result.add(matrix.transform(sum).mul(weight));
                    sumNormal.set(data.normData[offset], data.normData[offset + 1], data.normData[offset + 2]);
                    resultNormal.add(normal.set(matrix).transform(sumNormal).mul(weight));
                    count++;
                }
            }

            if (count == 0)
            {
                result.set(data.posData[offset], data.posData[offset + 1], data.posData[offset + 2], 1F);
                resultNormal.set(data.normData[offset], data.normData[offset + 1], data.normData[offset + 2]);
            }

            positions[offset] = result.x / result.w;
            positions[offset + 1] = result.y / result.w;
            positions[offset + 2] = result.z / result.w;
            normals[offset] = resultNormal.x;
            normals[offset + 1] = resultNormal.y;
            normals[offset + 2] = resultNormal.z;
            result.zero();
            resultNormal.zero();
        }
    }

    private static void benchmark(BOBJLoader.CompiledData data, Matrix4f[][] poses, int influences)
    {
        BOBJSkinning skinning = new BOBJSkinning(data.posData, data.normData, data.boneIndexData, data.weightData);
        float[] positions = new float[data.posData.length];
        float[] normals = new float[data.normData.length];
        double[][] times = new double[3][7];

        for (int round = -5; round < 7; round++)
        {
            for (int mode = 0; mode < 3; mode++)
            {
                long start = System.nanoTime();

                for (int actor = 0; actor < 128; actor++)
                {
                    Matrix4f[] pose = poses[mode == 2 ? 0 : actor % poses.length];

                    if (mode == 0) baseline(data, pose, positions, normals);
                    else if (skinning.updatePose(pose)) skinning.deform(positions, normals);
                    checksum = positions[actor % positions.length] + normals[actor % normals.length];
                }

                if (round >= 0) times[mode][round] = (System.nanoTime() - start) / 1000000D;
            }
        }

        for (double[] series : times) Arrays.sort(series);
        System.out.printf(Locale.ROOT, "CPU, 128 actors x 24,000 vertices, %d influences: old %.2f ms, animated %.2f ms (%.2fx), identical-pose passes %.2f ms%n",
            influences, times[0][3], times[1][3], times[0][3] / times[1][3], times[2][3]);
    }
}
