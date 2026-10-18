package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.Uniform;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Uniform block bindings and sampler units of a linked program, by declared name.
 *
 * <p>Since 26.3 pipeline programs are decompiled from SPIR-V, which renames every
 * uniform to {@code _uniform_set_binding} and assigns block bindings and sampler
 * units sequentially over the resources the shader uses, so names cannot be queried
 * from OpenGL and {@code SamplerN} is not necessarily unit N. Programs registered with
 * their pipeline resolve through it; any other program (e.g. a shader pack's) keeps
 * its source names and resolves through OpenGL.</p>
 */
public final class ProgramBindings
{
    private static final String BBS_BLOCK_PREFIX = "BBS";

    /* Keyed by program identity; entries are dropped once reloaded programs are collected. */
    private static final Map<GlProgram, ProgramBindings> CACHE = new WeakHashMap<>();
    /* BBS block name to a binding point from the top of the range, away from engine and Iris blocks. */
    private static final Map<String, Integer> RESERVED = new HashMap<>();

    private final int programId;
    private final Map<String, Integer> blocks = new HashMap<>();
    private final Map<String, Integer> samplers = new HashMap<>();
    private final boolean resolved;

    public static void register(GlProgram program, FrontendRenderPipeline pipeline)
    {
        ProgramBindings bindings = CACHE.get(program);

        if (bindings == null || !bindings.resolved)
        {
            CACHE.put(program, new ProgramBindings(program, pipeline));
        }
    }

    public static ProgramBindings get(GlProgram program)
    {
        return CACHE.computeIfAbsent(program, (key) -> new ProgramBindings(key, null));
    }

    private ProgramBindings(GlProgram program, FrontendRenderPipeline pipeline)
    {
        this.programId = program.getProgramId();
        this.resolved = pipeline != null;

        if (pipeline == null)
        {
            return;
        }

        for (BindGroupLayout.UniformDescription description : pipeline.uniforms())
        {
            int index = pipeline.uniformIndices().getOrDefault(description.name(), -1);
            Uniform uniform = index < 0 || index >= program.uniformCount() ? null : program.getUniform(index);

            if (uniform instanceof Uniform.Ubo ubo)
            {
                this.blocks.put(description.name(), ubo.blockBinding());
            }
            else if (uniform instanceof Uniform.Sampler sampler)
            {
                this.samplers.put(description.name(), sampler.samplerIndex());
            }
        }
    }

    private static int reservedBinding(String block)
    {
        return RESERVED.computeIfAbsent(block, (key) -> GL11.glGetInteger(GL31.GL_MAX_UNIFORM_BUFFER_BINDINGS) - 1 - RESERVED.size());
    }

    /** Binding point of a uniform block, or -1 when the program doesn't use it. */
    public int block(String name)
    {
        if (this.resolved)
        {
            return this.blocks.getOrDefault(name, -1);
        }

        return this.blocks.computeIfAbsent(name, (key) ->
        {
            int index = GL31.glGetUniformBlockIndex(this.programId, key);

            if (index == GL31.GL_INVALID_INDEX)
            {
                return -1;
            }

            /* Blocks BBS injects into shader pack programs default to binding 0; give them reserved ones. */
            if (key.startsWith(BBS_BLOCK_PREFIX))
            {
                int binding = reservedBinding(key);

                GL31.glUniformBlockBinding(this.programId, index, binding);

                return binding;
            }

            return GL31.glGetActiveUniformBlocki(this.programId, index, GL31.GL_UNIFORM_BLOCK_BINDING);
        });
    }

    /**
     * Texture unit the program samples {@code SamplerN} from, or -1 when it doesn't use it.
     * Programs with source names get {@code SamplerN} pointed at unit N by {@link ShaderDrawScope}.
     */
    public int sampler(int index)
    {
        if (this.resolved)
        {
            return this.samplers.getOrDefault("Sampler" + index, -1);
        }

        return GL20.glGetUniformLocation(this.programId, "Sampler" + index) < 0 ? -1 : index;
    }

    /** Whether the program's uniforms keep their source names, so they can be set directly. */
    public boolean hasSourceNames()
    {
        return !this.resolved;
    }
}
