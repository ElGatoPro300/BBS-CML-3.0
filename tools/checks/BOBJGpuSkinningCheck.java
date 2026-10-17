import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.cubic.render.vao.BOBJGpuSkinning;

import org.joml.Matrix4f;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/** Reads actual transform-feedback buffers back and compares them with CPU deformation. */
public class BOBJGpuSkinningCheck
{
    public static void main(String[] args)
    {
        require(GLFW.glfwInit(), "GLFW");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long window = GLFW.glfwCreateWindow(8, 8, "BOBJ checks", 0L, 0L);
        require(window != 0L, "Hidden OpenGL context");
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();

        try
        {
            check(32);
            int maximumBones = GL11.glGetInteger(GL20.GL_MAX_VERTEX_UNIFORM_COMPONENTS) / 16;
            check(Math.min(300, maximumBones));
            System.out.println("Device vertex-uniform limit: " + maximumBones + " bones; larger armatures use CPU");
        }
        finally
        {
            GLFW.glfwDestroyWindow(window);
            GLFW.glfwTerminate();
        }

        System.out.println("PASS: GPU/CPU position and normal parity, unweighted vertices, pose switching, GL state, resource deletion");
    }

    private static void check(int boneCount)
    {
        int vertices = 24000;
        Random random = new Random(392);
        float[] positions = new float[vertices * 3];
        float[] normals = new float[vertices * 3];
        float[] weights = new float[vertices * 4];
        int[] indices = new int[vertices * 4];

        for (int i = 0; i < positions.length; i++)
        {
            positions[i] = random.nextFloat() * 4F - 2F;
            normals[i] = random.nextFloat() * 2F - 1F;
        }

        for (int vertex = 0; vertex < vertices; vertex++)
        {
            for (int slot = 0; slot < 4; slot++)
            {
                int i = vertex * 4 + slot;
                boolean active = slot < vertex % 5;
                weights[i] = active ? random.nextFloat() : -1F;
                indices[i] = active ? random.nextInt(boneCount) : -1;
            }
        }

        BOBJLoader.CompiledData data = new BOBJLoader.CompiledData(positions, new float[vertices * 2], normals, weights, indices, new int[0], null);
        int previousVAO = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(previousVAO);
        int previousBuffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
        BOBJGpuSkinning gpu = BOBJGpuSkinning.create(data, boneCount);
        require(gpu != null, "GPU initialization for " + boneCount + " bones");
        require(GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING) == previousVAO, "VAO initialization leak");
        require(GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING) == previousBuffer, "Buffer initialization leak");
        int outputPositions = allocate(positions.length);
        int outputNormals = allocate(normals.length);
        BOBJSkinning cpu = new BOBJSkinning(positions, normals, indices, weights);
        float[] expectedPositions = new float[positions.length];
        float[] expectedNormals = new float[normals.length];
        Matrix4f[] matrices = new Matrix4f[boneCount];

        for (int pose : new int[] {0, 1, 0, 3})
        {
            for (int bone = 0; bone < boneCount; bone++)
            {
                matrices[bone] = new Matrix4f().translation(pose * 0.3F, bone * 0.02F, 0F)
                    .rotateXYZ(pose * 0.1F, bone * 0.01F, 0.2F).scale(0.7F, 1.2F, 2F);
                matrices[bone].m03(0.001F);
            }

            cpu.updatePose(matrices);
            cpu.deform(expectedPositions, expectedNormals);
            GL30.glBindVertexArray(previousVAO);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
            GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
            gpu.deform(matrices, outputPositions, outputNormals);
            require(GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING) == previousVAO, "VAO update leak");
            require(GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING) == previousBuffer, "Array buffer update leak");
            require(GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == 0, "Program update leak");
            require(GL11.glIsEnabled(GL30.GL_RASTERIZER_DISCARD), "Discard update leak");
            require(GL30.glGetIntegeri(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING, 0) == 0, "Feedback binding leak");
            GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
            compare(outputPositions, expectedPositions);
            compare(outputNormals, expectedNormals);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");
        }

        if (boneCount == 32)
        {
            double[] cpuTimes = new double[5];
            double[] gpuTimes = new double[5];

            for (int round = -3; round < 5; round++)
            {
                long start = System.nanoTime();
                for (int actor = 0; actor < 128; actor++)
                {
                    matrices[0].m30(actor * 0.01F);
                    cpu.updatePose(matrices);
                    cpu.deform(expectedPositions, expectedNormals);
                }
                double cpuMillis = (System.nanoTime() - start) / 1000000D;
                GL11.glFinish();
                start = System.nanoTime();
                for (int actor = 0; actor < 128; actor++)
                {
                    matrices[0].m30(actor * 0.01F);
                    gpu.deform(matrices, outputPositions, outputNormals);
                }
                GL11.glFinish();
                if (round >= 0)
                {
                    cpuTimes[round] = cpuMillis;
                    gpuTimes[round] = (System.nanoTime() - start) / 1000000D;
                }
            }

            Arrays.sort(cpuTimes);
            Arrays.sort(gpuTimes);
            System.out.printf(Locale.ROOT, "Deformation only, 128 x 24,000 mixed-weight vertices: CPU %.2f ms, GPU submission + completion %.2f ms (%.2fx). Excludes drawing and game FPS.%n", cpuTimes[2], gpuTimes[2], cpuTimes[2] / gpuTimes[2]);
        }

        gpu.delete();
        GL15.glDeleteBuffers(outputPositions);
        GL15.glDeleteBuffers(outputNormals);
        GL15.glDeleteBuffers(previousBuffer);
        GL30.glDeleteVertexArrays(previousVAO);
        require(BOBJGpuSkinning.create(data, 0) == null, "Empty armature must use CPU");
        require(BOBJGpuSkinning.create(data, Integer.MAX_VALUE) == null, "Device limit fallback");
    }

    private static int allocate(int floats)
    {
        int buffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) floats * Float.BYTES, GL15.GL_DYNAMIC_DRAW);

        return buffer;
    }

    private static void compare(int buffer, float[] expected)
    {
        float[] actual = new float[expected.length];
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glGetBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, actual);

        for (int i = 0; i < expected.length; i++)
        {
            require(Float.isFinite(actual[i]) && Math.abs(actual[i] - expected[i]) <= 0.00002F * Math.max(1F, Math.abs(expected[i])), "GPU mismatch at " + i);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
