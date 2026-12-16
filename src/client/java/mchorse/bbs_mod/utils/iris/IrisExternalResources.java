package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.irisshaders.iris.gl.buffer.ShaderStorageBuffer;
import net.irisshaders.iris.pipeline.GraphicsBackend;
import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.samplers.PackSamplers;
import net.irisshaders.iris.samplers.ProgramSamplers;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryStack;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OpenGL compatibility filter for Iris 1.12's strict resource layout validation.
 * Allows shader packs containing external addon declarations (such as IRL CAL's
 * {@code IrliteVlGlobals} UBO, {@code IrliteLights}/{@code IrliteCluster} SSBOs, and
 * {@code sampler2DArray}/{@code samplerCubeArray} uniforms) to load cleanly under OpenGL
 * without disturbing their explicit GLSL {@code layout(binding = N)} qualifiers.
 */
public final class IrisExternalResources
{
    private static final int ZERO_BUFFER_BYTES = 256;
    private static final int[] EMPTY_SLOTS = new int[0];
    private static final Set<String> ENGINE_SAMPLERS = Set.of(
        "tex", "texture", "gtexture", "u_MainSampler", "Sampler0", "u_BlockTex",
        "iris_overlay", "Sampler1",
        "lightmap", "Sampler2", "u_LightTex",
        "CloudFaces", "u_SectionTimeInfo"
    );
    private static final Set<Integer> RESERVED_UBO_SLOTS = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> RESERVED_SSBO_SLOTS = ConcurrentHashMap.newKeySet();

    private static int zeroBufferId;

    /** Tracks unmanaged external UBO/SSBO binding slots declared by a shader program. */
    public record UnmanagedBuffers(int[] uboSlots, int[] ssboSlots)
    {
        public static final UnmanagedBuffers EMPTY = new UnmanagedBuffers(EMPTY_SLOTS, EMPTY_SLOTS);
    }

    private IrisExternalResources()
    {}

    /** Clears per-pack reserved external UBO/SSBO slots on shader pack reload. */
    public static void reset()
    {
        RESERVED_UBO_SLOTS.clear();
        RESERVED_SSBO_SLOTS.clear();
    }

    /** Strips unmanaged external UBO descriptors after {@code VulkanShaderPatcher.discover}. */
    public static PatchedShader filterDiscovered(PatchedShader shader)
    {
        if (shader == null || !GraphicsBackend.isOpenGL())
        {
            return shader;
        }

        ShaderResourceLayout layout = shader.layout();
        List<ShaderResourceLayout.Descriptor> original = layout.descriptors();
        List<ShaderResourceLayout.Descriptor> filtered = null;

        for (int i = 0; i < original.size(); i++)
        {
            ShaderResourceLayout.Descriptor descriptor = original.get(i);

            if (isExternalUniformBlock(descriptor))
            {
                if (descriptor.originalBinding() != null)
                {
                    RESERVED_UBO_SLOTS.add(descriptor.originalBinding());
                }

                if (filtered == null)
                {
                    filtered = new ArrayList<>(original.subList(0, i));
                }
            }
            else if (filtered != null)
            {
                filtered.add(descriptor);
            }
        }

        return filtered == null ? shader : rebuild(shader, layout, filtered);
    }

    /** Strips unmanaged external UBO, SSBO, sampler, and image descriptors after {@code TransformPatcher.patchProgram}. */
    public static PatchedShader filterPatched(PatchedShader shader, ProgramSamplers samplers)
    {
        if (shader == null || samplers == null || !GraphicsBackend.isOpenGL())
        {
            return shader;
        }

        ShaderResourceLayout layout = shader.layout();
        List<ShaderResourceLayout.Descriptor> original = layout.descriptors();
        List<ShaderResourceLayout.Descriptor> filtered = null;
        PackSamplers pack = samplers.getPackSamplers();
        Map<String, ?> boundSamplers = samplers.getSamplers();
        Map<String, ?> boundImages = samplers.getImages();

        for (int i = 0; i < original.size(); i++)
        {
            ShaderResourceLayout.Descriptor descriptor = original.get(i);
            boolean keep = switch (descriptor.kind())
            {
                case UNIFORM_BUFFER -> !isExternalUniformBlock(descriptor);
                case SAMPLER -> boundSamplers.containsKey(descriptor.name());
                case IMAGE -> boundImages.containsKey(descriptor.name());
                case STORAGE_BUFFER -> hasAllStorageBuffers(pack, descriptor);
            };

            if (!keep)
            {
                recordReservedExternalSlot(descriptor);

                if (filtered == null)
                {
                    filtered = new ArrayList<>(original.subList(0, i));
                }
            }
            else if (filtered != null)
            {
                filtered.add(descriptor);
            }
        }

        return filtered == null ? shader : rebuild(shader, layout, filtered);
    }

    /** Removes unmanaged external samplers and images from {@code ProgramSamplers.declarations} before {@code finish()}. */
    public static void pruneExternalDeclarations(
        Map<String, ShaderResourceLayout.Descriptor> declarations,
        Map<String, ?> boundSamplers,
        Map<String, ?> boundImages,
        boolean hasFallback)
    {
        if (declarations == null || !GraphicsBackend.isOpenGL())
        {
            return;
        }

        Iterator<Map.Entry<String, ShaderResourceLayout.Descriptor>> iterator = declarations.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<String, ShaderResourceLayout.Descriptor> entry = iterator.next();
            String name = entry.getKey();
            ShaderResourceLayout.Descriptor descriptor = entry.getValue();

            if (descriptor.kind() == ShaderResourceLayout.Kind.IMAGE && !boundImages.containsKey(name))
            {
                iterator.remove();
            }
            else if (descriptor.kind() == ShaderResourceLayout.Kind.SAMPLER
                && !boundSamplers.containsKey(name)
                && (!hasFallback || !"SAMPLER2D".equals(descriptor.type())))
            {
                iterator.remove();
            }
        }
    }

    /** Collects Iris-managed SSBO slices while skipping external addon SSBOs not registered in {@code shaders.properties}. */
    public static Map<String, List<GpuBufferSlice>> getKnownBufferBindings(PackSamplers pack, ShaderResourceLayout layout)
    {
        Map<String, List<GpuBufferSlice>> bindings = new LinkedHashMap<>();

        for (ShaderResourceLayout.Descriptor descriptor : layout.descriptors())
        {
            if (descriptor.kind() != ShaderResourceLayout.Kind.STORAGE_BUFFER)
            {
                continue;
            }

            int base = descriptor.originalBinding() == null ? 0 : descriptor.originalBinding();
            List<GpuBufferSlice> slices = new ArrayList<>(descriptor.count());
            boolean complete = true;

            for (int i = 0; i < descriptor.count(); i++)
            {
                ShaderStorageBuffer buffer = tryGetStorageBuffer(pack, base + i);

                if (buffer == null)
                {
                    complete = false;
                    break;
                }

                slices.add(buffer.slice());
            }

            if (complete)
            {
                bindings.put(descriptor.name(), slices);
            }
        }

        return bindings;
    }

    /**
     * Parks unmanaged external sampler uniforms on distinct unused high texture units, shifts
     * any managed UBO/SSBO off slots reserved by unmanaged external blocks, and returns the
     * unmanaged UBO/SSBO binding slots so unbound slots can be backed by a zeroed buffer at draw time.
     */
    public static UnmanagedBuffers configureUnmanagedResources(int program, Object2IntMap<String> bindings)
    {
        if (program <= 0 || bindings == null || !GraphicsBackend.isOpenGL())
        {
            return UnmanagedBuffers.EMPTY;
        }

        parkUnmanagedSamplers(program, bindings);

        int[] uboSlots = discoverAndIsolateUbos(program, bindings);
        int[] ssboSlots = discoverAndIsolateSsbos(program, bindings);

        if (uboSlots.length == 0 && ssboSlots.length == 0)
        {
            return UnmanagedBuffers.EMPTY;
        }

        return new UnmanagedBuffers(uboSlots, ssboSlots);
    }

    /**
     * Backs any currently unbound unmanaged external UBO/SSBO slot with a shared 256-byte zero
     * buffer so OpenGL shaders never perform undefined reads from buffer 0, while leaving any
     * real buffer bound by an external addon (such as IRL CAL) untouched.
     */
    public static void bindZeroFallbacks(UnmanagedBuffers buffers)
    {
        if (buffers == null || !GraphicsBackend.isOpenGL())
        {
            return;
        }

        int[] uboSlots = buffers.uboSlots();
        int[] ssboSlots = buffers.ssboSlots();

        if (uboSlots.length == 0 && ssboSlots.length == 0)
        {
            return;
        }

        int zeroBuffer = getOrCreateZeroBuffer();

        for (int slot : uboSlots)
        {
            if (GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, slot) == 0)
            {
                GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, slot, zeroBuffer, 0L, ZERO_BUFFER_BYTES);
            }
        }

        for (int slot : ssboSlots)
        {
            if (GL30.glGetIntegeri(GL43.GL_SHADER_STORAGE_BUFFER_BINDING, slot) == 0)
            {
                GL30.glBindBufferRange(GL43.GL_SHADER_STORAGE_BUFFER, slot, zeroBuffer, 0L, ZERO_BUFFER_BYTES);
            }
        }
    }

    private static int getOrCreateZeroBuffer()
    {
        if (zeroBufferId <= 0)
        {
            int previous = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
            ByteBuffer zeros = BufferUtils.createByteBuffer(ZERO_BUFFER_BYTES);

            zeroBufferId = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, zeroBufferId);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, zeros, GL15.GL_STATIC_DRAW);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previous);
        }

        return zeroBufferId;
    }

    private static int[] discoverAndIsolateUbos(int program, Object2IntMap<String> bindings)
    {
        int count = GL20.glGetProgrami(program, GL31.GL_ACTIVE_UNIFORM_BLOCKS);

        if (count <= 0)
        {
            return EMPTY_SLOTS;
        }

        int maxBindings = Math.max(16, GL11.glGetInteger(GL31.GL_MAX_UNIFORM_BUFFER_BINDINGS));
        BitSet used = new BitSet(maxBindings);
        List<Integer> unmanaged = new ArrayList<>();
        List<String> collidingManaged = new ArrayList<>();
        List<Integer> collidingIndices = new ArrayList<>();

        for (int slot : RESERVED_UBO_SLOTS)
        {
            if (slot >= 0 && slot < maxBindings)
            {
                used.set(slot);
            }
        }

        for (int i = 0; i < count; i++)
        {
            String name = GL31.glGetActiveUniformBlockName(program, i);
            String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;
            int currentSlot = GL31.glGetActiveUniformBlocki(program, i, GL31.GL_UNIFORM_BLOCK_BINDING);

            if (!bindings.containsKey(name) && !bindings.containsKey(base))
            {
                if (currentSlot >= 0 && currentSlot < maxBindings)
                {
                    unmanaged.add(currentSlot);
                    RESERVED_UBO_SLOTS.add(currentSlot);
                    used.set(currentSlot);
                }
            }
            else if (currentSlot >= 0 && currentSlot < maxBindings)
            {
                used.set(currentSlot);
            }
        }

        for (int i = 0; i < count; i++)
        {
            String name = GL31.glGetActiveUniformBlockName(program, i);
            String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;
            String key = bindings.containsKey(name) ? name : (bindings.containsKey(base) ? base : null);

            if (key == null)
            {
                continue;
            }

            int currentSlot = GL31.glGetActiveUniformBlocki(program, i, GL31.GL_UNIFORM_BLOCK_BINDING);

            if (RESERVED_UBO_SLOTS.contains(currentSlot))
            {
                collidingManaged.add(key);
                collidingIndices.add(i);
            }
        }

        for (int i = 0; i < collidingManaged.size(); i++)
        {
            int freeSlot = used.nextClearBit(0);

            if (freeSlot >= maxBindings)
            {
                break;
            }

            used.set(freeSlot);
            GL31.glUniformBlockBinding(program, collidingIndices.get(i), freeSlot);
            bindings.put(collidingManaged.get(i), freeSlot);
        }

        return toIntArray(unmanaged);
    }

    private static int[] discoverAndIsolateSsbos(int program, Object2IntMap<String> bindings)
    {
        if (!GL.getCapabilities().OpenGL43 && !GL.getCapabilities().GL_ARB_program_interface_query)
        {
            return EMPTY_SLOTS;
        }

        int count = GL43.glGetProgramInterfacei(program, GL43.GL_SHADER_STORAGE_BLOCK, GL43.GL_ACTIVE_RESOURCES);

        if (count <= 0)
        {
            return EMPTY_SLOTS;
        }

        int maxBindings = Math.max(8, GL11.glGetInteger(GL43.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS));
        BitSet used = new BitSet(maxBindings);
        List<Integer> unmanaged = new ArrayList<>();
        List<String> collidingManaged = new ArrayList<>();
        List<Integer> collidingIndices = new ArrayList<>();

        for (int slot : RESERVED_SSBO_SLOTS)
        {
            if (slot >= 0 && slot < maxBindings)
            {
                used.set(slot);
            }
        }

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer props = stack.ints(GL43.GL_BUFFER_BINDING);
            IntBuffer params = stack.mallocInt(1);

            for (int i = 0; i < count; i++)
            {
                String name = GL43.glGetProgramResourceName(program, GL43.GL_SHADER_STORAGE_BLOCK, i);
                String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;

                GL43.glGetProgramResourceiv(program, GL43.GL_SHADER_STORAGE_BLOCK, i, props, null, params);

                int currentSlot = params.get(0);

                if (!bindings.containsKey(name) && !bindings.containsKey(base))
                {
                    if (currentSlot >= 0 && currentSlot < maxBindings)
                    {
                        unmanaged.add(currentSlot);
                        RESERVED_SSBO_SLOTS.add(currentSlot);
                        used.set(currentSlot);
                    }
                }
                else if (currentSlot >= 0 && currentSlot < maxBindings)
                {
                    used.set(currentSlot);
                }
            }

            for (int i = 0; i < count; i++)
            {
                String name = GL43.glGetProgramResourceName(program, GL43.GL_SHADER_STORAGE_BLOCK, i);
                String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;
                String key = bindings.containsKey(name) ? name : (bindings.containsKey(base) ? base : null);

                if (key == null)
                {
                    continue;
                }

                GL43.glGetProgramResourceiv(program, GL43.GL_SHADER_STORAGE_BLOCK, i, props, null, params);

                int currentSlot = params.get(0);

                if (RESERVED_SSBO_SLOTS.contains(currentSlot))
                {
                    collidingManaged.add(key);
                    collidingIndices.add(i);
                }
            }
        }

        for (int i = 0; i < collidingManaged.size(); i++)
        {
            int freeSlot = used.nextClearBit(0);

            if (freeSlot >= maxBindings)
            {
                break;
            }

            used.set(freeSlot);
            GL43.glShaderStorageBlockBinding(program, collidingIndices.get(i), freeSlot);
            bindings.put(collidingManaged.get(i), freeSlot);
        }

        return toIntArray(unmanaged);
    }

    private static int[] toIntArray(List<Integer> values)
    {
        if (values.isEmpty())
        {
            return EMPTY_SLOTS;
        }

        int[] result = new int[values.size()];

        for (int i = 0; i < values.size(); i++)
        {
            result[i] = values.get(i);
        }

        return result;
    }

    /**
     * Parks unmanaged external sampler uniforms (such as IRL CAL's {@code sampler2DArray} and
     * {@code samplerCubeArray}) onto distinct unused high texture units per sampler type so they
     * never collide with Iris's {@code sampler2D} bindings on unit 0 (which violates OpenGL §7.10).
     */
    public static void parkUnmanagedSamplers(int program, Object2IntMap<String> bindings)
    {
        if (program <= 0 || bindings == null || !GraphicsBackend.isOpenGL())
        {
            return;
        }

        int count = GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORMS);

        if (count <= 0)
        {
            return;
        }

        int maxUnits = Math.max(16, GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS));
        BitSet used = new BitSet(maxUnits);

        for (int unit : bindings.values())
        {
            if (unit >= 0 && unit < maxUnits)
            {
                used.set(unit);
            }
        }

        Map<Integer, Integer> unitByType = new HashMap<>();
        int nextUnit = maxUnits - 1;
        int previousProgram = -1;

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);

            for (int i = 0; i < count; i++)
            {
                String name = GL20.glGetActiveUniform(program, i, size, type);
                int glType = type.get(0);

                if (!isSamplerType(glType))
                {
                    continue;
                }

                String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;

                if (bindings.containsKey(name) || bindings.containsKey(base) || ENGINE_SAMPLERS.contains(base))
                {
                    continue;
                }

                int location = GL20.glGetUniformLocation(program, name);

                if (location < 0)
                {
                    continue;
                }

                Integer parked = unitByType.get(glType);

                if (parked == null)
                {
                    while (nextUnit >= 0 && used.get(nextUnit))
                    {
                        nextUnit--;
                    }

                    if (nextUnit < 0)
                    {
                        break;
                    }

                    parked = nextUnit--;
                    used.set(parked);
                    unitByType.put(glType, parked);
                }

                if (previousProgram < 0)
                {
                    previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
                    GlStateManager._glUseProgram(program);
                }

                GlStateManager._glUniform1i(location, parked);
            }
        }
        finally
        {
            if (previousProgram >= 0)
            {
                GlStateManager._glUseProgram(previousProgram);
            }
        }
    }

    private static boolean isSamplerType(int type)
    {
        return (type >= 0x8B5D && type <= 0x8B64)
            || (type >= 0x8DC0 && type <= 0x8DD8)
            || (type >= 0x900C && type <= 0x900F)
            || (type >= 0x9108 && type <= 0x910D);
    }

    private static void recordReservedExternalSlot(ShaderResourceLayout.Descriptor descriptor)
    {
        if (descriptor.kind() == ShaderResourceLayout.Kind.UNIFORM_BUFFER && descriptor.originalBinding() != null)
        {
            RESERVED_UBO_SLOTS.add(descriptor.originalBinding());
        }
        else if (descriptor.kind() == ShaderResourceLayout.Kind.STORAGE_BUFFER)
        {
            int base = descriptor.originalBinding() == null ? 0 : descriptor.originalBinding();

            for (int i = 0; i < descriptor.count(); i++)
            {
                RESERVED_SSBO_SLOTS.add(base + i);
            }
        }
    }

    private static boolean isExternalUniformBlock(ShaderResourceLayout.Descriptor descriptor)
    {
        if (descriptor.kind() != ShaderResourceLayout.Kind.UNIFORM_BUFFER)
        {
            return false;
        }

        String name = descriptor.name();

        return descriptor.originalBinding() != null
            && !name.startsWith("iris_")
            && BBSUniforms.getBlock(name) == null;
    }

    private static boolean hasAllStorageBuffers(PackSamplers pack, ShaderResourceLayout.Descriptor descriptor)
    {
        int base = descriptor.originalBinding() == null ? 0 : descriptor.originalBinding();

        for (int i = 0; i < descriptor.count(); i++)
        {
            if (tryGetStorageBuffer(pack, base + i) == null)
            {
                return false;
            }
        }

        return true;
    }

    private static ShaderStorageBuffer tryGetStorageBuffer(PackSamplers pack, int index)
    {
        try
        {
            return pack.getStorageBuffer(index);
        }
        catch (IllegalArgumentException ignored)
        {
            return null;
        }
    }

    private static PatchedShader rebuild(PatchedShader shader, ShaderResourceLayout layout, List<ShaderResourceLayout.Descriptor> descriptors)
    {
        ShaderResourceLayout updated = new ShaderResourceLayout(
            layout.uniformBufferSize(),
            layout.uniforms(),
            List.copyOf(descriptors),
            layout.pushUniforms()
        );

        return new PatchedShader(shader.sources(), updated, shader.samplers(), shader.writtenAttachments());
    }
}
