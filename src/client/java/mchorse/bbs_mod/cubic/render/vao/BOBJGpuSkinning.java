package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.graphics.GlState;

import org.joml.Matrix4f;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;

/** Transform feedback adapter. Owns its program and immutable bind-pose input buffers. */
public final class BOBJGpuSkinning
{
    private final int[] inputs = new int[4];
    private final int count;
    private final FloatBuffer matrices;
    private int vao;
    private int program;
    private int boneUniform;

    public static BOBJGpuSkinning create(BOBJLoader.CompiledData data, int bones)
    {
        if (!GlState.isOpenGl())
        {
            return null;
        }

        /* Uniform limits are device-specific. Unsupported meshes keep the CPU path. */
        if (bones == 0 || bones > GL11.glGetInteger(GL20.GL_MAX_VERTEX_UNIFORM_COMPONENTS) / 16)
        {
            return null;
        }

        for (int slot = 0; slot < data.weightData.length; slot++)
        {
            if (data.weightData[slot] > 0F && (data.boneIndexData[slot] < 0 || data.boneIndexData[slot] >= bones))
            {
                return null;
            }
        }

        BOBJGpuSkinning skinning = new BOBJGpuSkinning(data.posData.length / 3, bones);

        try
        {
            skinning.initialize(data, bones);

            return skinning;
        }
        catch (IOException | IllegalStateException exception)
        {
            skinning.delete();
            System.err.println("BOBJ GPU skinning unavailable; using CPU: " + exception.getMessage());

            return null;
        }
    }

    private BOBJGpuSkinning(int count, int bones)
    {
        this.count = count;
        this.matrices = BufferUtils.createFloatBuffer(bones * 16);
    }

    private void initialize(BOBJLoader.CompiledData data, int bones) throws IOException
    {
        String source;

        try (InputStream stream = BOBJGpuSkinning.class.getResourceAsStream("/assets/bbs/shaders/core/bobj_skinning.vsh"))
        {
            if (stream == null)
            {
                throw new IOException("Missing BOBJ deformation shader");
            }

            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("BBS_BONE_COUNT", Integer.toString(bones));
        }

        int shader = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);

        try
        {
            GL20.glShaderSource(shader, source);
            GL20.glCompileShader(shader);

            if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
            {
                throw new IllegalStateException(GL20.glGetShaderInfoLog(shader));
            }

            this.program = GL20.glCreateProgram();
            GL20.glAttachShader(this.program, shader);
            String[] attributes = {"bindPosition", "bindNormal", "weights", "boneIndices"};

            for (int i = 0; i < attributes.length; i++)
            {
                GL20.glBindAttribLocation(this.program, i, attributes[i]);
            }

            GL30.glTransformFeedbackVaryings(this.program, new String[] {"skinnedPosition", "skinnedNormal"}, GL30.GL_SEPARATE_ATTRIBS);
            GL20.glLinkProgram(this.program);

            if (GL20.glGetProgrami(this.program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
            {
                throw new IllegalStateException(GL20.glGetProgramInfoLog(this.program));
            }

            this.boneUniform = GL20.glGetUniformLocation(this.program, "bones[0]");
        }
        finally
        {
            GL20.glDeleteShader(shader);
        }

        int previousVAO = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        try
        {
            this.vao = GL30.glGenVertexArrays();
            GL30.glBindVertexArray(this.vao);
            float[][] floats = {data.posData, data.normData, data.weightData};

            for (int i = 0; i < this.inputs.length; i++)
            {
                this.inputs[i] = GL15.glGenBuffers();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.inputs[i]);

                if (i == 3)
                {
                    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data.boneIndexData, GL15.GL_STATIC_DRAW);
                    GL30.glVertexAttribIPointer(i, 4, GL11.GL_INT, 0, 0L);
                }
                else
                {
                    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, floats[i], GL15.GL_STATIC_DRAW);
                    GL20.glVertexAttribPointer(i, i == 2 ? 4 : 3, GL11.GL_FLOAT, false, 0, 0L);
                }

                GL20.glEnableVertexAttribArray(i);
            }
        }
        finally
        {
            GL30.glBindVertexArray(previousVAO);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
        }
    }

    public void deform(Matrix4f[] bones, int positions, int normals)
    {
        this.matrices.clear();

        for (int bone = 0; bone < bones.length; bone++)
        {
            bones[bone].get(bone * 16, this.matrices);
        }

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int previousVAO = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL11.glGetInteger(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING);
        int first = GL30.glGetIntegeri(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING, 0);
        int second = GL30.glGetIntegeri(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING, 1);
        long firstStart = GL32.glGetInteger64i(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_START, 0);
        long firstSize = GL32.glGetInteger64i(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_SIZE, 0);
        long secondStart = GL32.glGetInteger64i(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_START, 1);
        long secondSize = GL32.glGetInteger64i(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_SIZE, 1);
        boolean discard = GL11.glIsEnabled(GL30.GL_RASTERIZER_DISCARD);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniformMatrix4fv(this.boneUniform, false, this.matrices);
            GL30.glBindVertexArray(this.vao);
            GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, positions);
            GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 1, normals);
            GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
            GL30.glBeginTransformFeedback(GL11.GL_POINTS);
            GL11.glDrawArrays(GL11.GL_POINTS, 0, this.count);
            GL30.glEndTransformFeedback();
        }
        finally
        {
            if (!discard) GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
            this.restoreBinding(0, first, firstStart, firstSize);
            this.restoreBinding(1, second, secondStart, secondSize);
            GL15.glBindBuffer(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, previousBuffer);
            GL30.glBindVertexArray(previousVAO);
            GL20.glUseProgram(previousProgram);
        }
    }

    private void restoreBinding(int index, int buffer, long start, long size)
    {
        if (buffer != 0 && size > 0L)
        {
            GL30.glBindBufferRange(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, index, buffer, start, size);
        }
        else
        {
            GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, index, buffer);
        }
    }

    public void delete()
    {
        for (int buffer : this.inputs)
        {
            GL15.glDeleteBuffers(buffer);
        }

        GL30.glDeleteVertexArrays(this.vao);
        GL20.glDeleteProgram(this.program);
    }
}
