package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.mixin.client.GlProgramAccessor;

import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.Uniform;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryStack;

import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;

import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uniform block bindings and sampler units of a linked program, by declared name.
 *
 * <p>Since 26.3 pipeline programs are decompiled from SPIR-V, which renames every
 * uniform to {@code _uniform_set_binding} and assigns block bindings and sampler
 * units in reflection order, so names cannot be queried from OpenGL and
 * {@code SamplerN} is not unit N. Such programs resolve through their pipeline, and
 * their sampler units are normalized to {@code SamplerN} = unit N once, because BBS
 * binds textures to fixed units everywhere. Programs that keep their source names
 * (shader pack programs from Iris) resolve through OpenGL.</p>
 */
public final class ProgramBindings
{
    private static final String BBS_BLOCK_PREFIX = "BBS";
    private static final String IRIS_BLOCK_PREFIX = "iris_";
    private static final String DECOMPILED_PREFIX = "_";
    private static final Pattern SAMPLER_N = Pattern.compile("Sampler(\\d+)");

    /* Keyed by program identity; entries are dropped once reloaded programs are collected. */
    private static final Map<GlProgram, ProgramBindings> CACHE = new WeakHashMap<>();

    /** Vulkan and other non-OpenGL backends resolve uniforms through RenderPearl passes, not GL reflection. */
    private static final ProgramBindings NON_OPEN_GL = new ProgramBindings();

    private final int programId;
    private final Map<String, Integer> blocks = new HashMap<>();
    private final Map<String, Integer> samplers = new HashMap<>();
    private final boolean sourceNames;
    private final boolean resolved;

    public static void register(GlProgram program, FrontendRenderPipeline pipeline)
    {
        if (!GlState.isOpenGl())
        {
            if (program != null)
            {
                CACHE.put(program, NON_OPEN_GL);
            }

            return;
        }

        ProgramBindings bindings = CACHE.get(program);

        if (bindings == null || !bindings.resolved)
        {
            CACHE.put(program, new ProgramBindings(program, pipeline));
        }
    }

    public static ProgramBindings get(GlProgram program)
    {
        if (!GlState.isOpenGl())
        {
            return NON_OPEN_GL;
        }

        return CACHE.computeIfAbsent(program, (key) -> new ProgramBindings(key, null));
    }

    private ProgramBindings()
    {
        this.programId = 0;
        this.sourceNames = false;
        this.resolved = false;
    }

    private ProgramBindings(GlProgram program, FrontendRenderPipeline pipeline)
    {
        this.programId = program.getProgramId();

        if (!GlState.isOpenGl())
        {
            this.sourceNames = false;
            this.resolved = false;

            return;
        }

        this.sourceNames = hasSourceNames(this.programId);
        this.resolved = pipeline != null && !this.sourceNames;

        if (!this.resolved)
        {
            return;
        }

        normalizeSamplerUnits(program, pipeline);

        Int2ReferenceMap<Uniform> programUniforms = ((GlProgramAccessor) program).bbs$getUniforms();

        for (Map.Entry<String, Integer> entry : pipeline.uniformIndices().entrySet())
        {
            String name = entry.getKey();
            int index = entry.getValue();
            Uniform uniform = programUniforms.get(index);

            if (uniform instanceof Uniform.Ubo ubo)
            {
                this.blocks.put(name, ubo.blockBinding());
            }
            else if (uniform instanceof Uniform.Sampler sampler)
            {
                this.samplers.put(name, sampler.samplerIndex());
            }
        }
    }

    /** Decompiled programs only have {@code _uniform_*} and {@code _push_constants} names. */
    private static boolean hasSourceNames(int program)
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            int blocks = GL20.glGetProgrami(program, GL31.GL_ACTIVE_UNIFORM_BLOCKS);

            for (int i = 0; i < blocks; i++)
            {
                if (!GL31.glGetActiveUniformBlockName(program, i).startsWith(DECOMPILED_PREFIX))
                {
                    return true;
                }
            }

            int uniforms = GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORMS);
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);

            for (int i = 0; i < uniforms; i++)
            {
                if (!GL20.glGetActiveUniform(program, i, size, type).startsWith(DECOMPILED_PREFIX))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Moves every {@code SamplerN} to texture unit N (and any other sampler past them), both in
     * the program and in the engine's record of it, so engine and BBS draws agree on the units.
     */
    private static void normalizeSamplerUnits(GlProgram program, FrontendRenderPipeline pipeline)
    {
        Int2ReferenceMap<Uniform> uniforms = ((GlProgramAccessor) program).bbs$getUniforms();
        int maxBinding = 0;

        for (int key : uniforms.keySet())
        {
            if (key >= maxBinding)
            {
                maxBinding = key + 1;
            }
        }

        String[] names = new String[maxBinding];
        int[] targets = new int[maxBinding];
        int next = 0;
        boolean changed = false;

        for (Map.Entry<String, Integer> entry : pipeline.uniformIndices().entrySet())
        {
            int index = entry.getValue();

            if (index >= 0 && index < names.length)
            {
                names[index] = entry.getKey();
            }
        }

        for (int i = 0; i < names.length; i++)
        {
            Matcher matcher = names[i] == null ? null : SAMPLER_N.matcher(names[i]);

            targets[i] = -1;

            if (matcher != null && matcher.matches() && uniforms.get(i) instanceof Uniform.Sampler)
            {
                targets[i] = Integer.parseInt(matcher.group(1));
                next = Math.max(next, targets[i] + 1);
            }
        }

        for (int i = 0; i < names.length; i++)
        {
            if (targets[i] < 0 && (uniforms.get(i) instanceof Uniform.Sampler || uniforms.get(i) instanceof Uniform.Utb))
            {
                targets[i] = next++;
            }

            changed |= targets[i] >= 0 && targets[i] != unitOf(uniforms.get(i));
        }

        if (!changed)
        {
            return;
        }

        Map<Integer, Integer> locations = samplerLocations(program.getProgramId());
        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        GL20.glUseProgram(program.getProgramId());

        for (int i = 0; i < names.length; i++)
        {
            Uniform uniform = uniforms.get(i);
            Integer location = targets[i] < 0 ? null : locations.get(unitOf(uniform));

            if (location == null)
            {
                continue;
            }

            GL20.glUniform1i(location, targets[i]);
            GlStateManager stateManager = uniform instanceof Uniform.Utb utb ? utb.stateManager() : GlState.current();
            uniforms.put(i, uniform instanceof Uniform.Utb utb ? new Uniform.Utb(stateManager, targets[i], utb.format(), utb.texture()) : new Uniform.Sampler(targets[i]));
        }

        GL20.glUseProgram(previous);
    }

    private static int unitOf(Uniform uniform)
    {
        if (uniform instanceof Uniform.Sampler sampler)
        {
            return sampler.samplerIndex();
        }

        return uniform instanceof Uniform.Utb utb ? utb.samplerIndex() : -1;
    }

    /** Texture unit currently assigned to each sampler uniform, mapped to its location. */
    private static Map<Integer, Integer> samplerLocations(int program)
    {
        Map<Integer, Integer> locations = new HashMap<>();

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            int uniforms = GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORMS);
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);

            for (int i = 0; i < uniforms; i++)
            {
                int location = GL20.glGetUniformLocation(program, GL20.glGetActiveUniform(program, i, size, type));

                if (location >= 0 && isSampler(type.get(0)))
                {
                    locations.put(GL20.glGetUniformi(program, location), location);
                }
            }
        }

        return locations;
    }

    private static boolean isSampler(int type)
    {
        /* GL_SAMPLER_1D .. GL_SAMPLER_2D_SHADOW, and the GL 3.x sampler/integer sampler range */
        return (type >= 0x8B5D && type <= 0x8B64) || (type >= 0x8DC0 && type <= 0x8DD8) || (type >= 0x900C && type <= 0x900F)
            || (type >= 0x9108 && type <= 0x910D);
    }

    /** Binding point of a uniform block, or -1 when the program doesn't use it. */
    public int block(String name)
    {
        if (!GlState.isOpenGl())
        {
            return -1;
        }

        if (this.resolved)
        {
            return this.blocks.getOrDefault(name, -1);
        }

        return this.blocks.computeIfAbsent(name, (key) ->
        {
            int index = GL31.glGetUniformBlockIndex(this.programId, key);

            /* Iris renames the engine blocks it injects into shader pack programs (iris_DynamicTransforms...) */
            if (index == GL31.GL_INVALID_INDEX && !key.startsWith(BBS_BLOCK_PREFIX))
            {
                index = GL31.glGetUniformBlockIndex(this.programId, IRIS_BLOCK_PREFIX + key);
            }

            if (index == GL31.GL_INVALID_INDEX)
            {
                return -1;
            }

            /* Iris 1.12 assigns unique UBO binding points in GlShaderBindings.assignBindings(); preserve them. */
            return GL31.glGetActiveUniformBlocki(this.programId, index, GL31.GL_UNIFORM_BLOCK_BINDING);
        });
    }

    /**
     * Texture unit the program samples {@code SamplerN} from, or -1 when it doesn't use it.
     * Programs with source names (Iris renames samplers) keep the fixed unit N, with
     * {@code SamplerN} pointed at it by {@link ShaderDrawScope} when it exists.
     */
    public int sampler(int index)
    {
        if (!GlState.isOpenGl())
        {
            return -1;
        }

        if (this.resolved)
        {
            return this.samplers.getOrDefault("Sampler" + index, -1);
        }

        return index;
    }

    /** Texture unit the program samples a named sampler from, or -1 when unknown or unused. */
    public int sampler(String name)
    {
        if (!GlState.isOpenGl())
        {
            return -1;
        }

        return this.resolved ? this.samplers.getOrDefault(name, -1) : -1;
    }

    /** Whether the program's uniforms keep their source names, so they can be set directly. */
    public boolean hasSourceNames()
    {
        return !this.resolved;
    }
}
