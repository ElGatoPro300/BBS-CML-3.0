package mchorse.bbs_mod.graphics.uniform;

import org.joml.Matrix3fc;
import org.joml.Matrix4fc;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;

/**
 * CPU copy of one std140 uniform block that BBS shaders declare.
 *
 * <p>Since 26.3 pipeline shaders are compiled for Vulkan, which forbids loose
 * non-sampler uniforms, so BBS groups them into blocks. Values persist until they
 * change, like the program uniforms they replace; a changed block is streamed
 * through {@link UniformRing} the next time a draw binds it.</p>
 */
public final class UniformBlock
{
    private final String name;
    private final BindGroupLayout layout;
    private final Map<String, Integer> offsets;
    private final ByteBuffer data;
    private GpuBufferSlice slice;

    public static Builder builder(String name)
    {
        return new Builder(name);
    }

    private UniformBlock(String name, Map<String, Integer> offsets, int size, ByteBuffer defaults)
    {
        this.name = name;
        this.offsets = offsets;
        this.data = MemoryUtil.memCalloc(size);
        this.data.put(0, defaults, 0, size);
        this.layout = BindGroupLayout.builder().withUniform(name, UniformType.UNIFORM_BUFFER).build();
    }

    public String getName()
    {
        return this.name;
    }

    /** Declares the block on a pipeline so the engine assigns it a binding. */
    public BindGroupLayout getLayout()
    {
        return this.layout;
    }

    public void set(String field, int value)
    {
        int offset = this.offset(field);

        if (this.data.getInt(offset) != value)
        {
            this.data.putInt(offset, value);
            this.slice = null;
        }
    }

    public void set(String field, float... values)
    {
        int offset = this.offset(field);

        for (int i = 0; i < values.length; i++)
        {
            this.putFloat(offset + i * 4, values[i]);
        }
    }

    public void set(String field, Matrix3fc matrix)
    {
        int offset = this.offset(field);

        /* std140 stores each mat3 column as a vec4. */
        for (int column = 0; column < 3; column++)
        {
            for (int row = 0; row < 3; row++)
            {
                this.putFloat(offset + column * 16 + row * 4, matrix.get(column, row));
            }
        }
    }

    public void set(String field, Matrix4fc matrix)
    {
        int offset = this.offset(field);

        for (int column = 0; column < 4; column++)
        {
            for (int row = 0; row < 4; row++)
            {
                this.putFloat(offset + column * 16 + row * 4, matrix.get(column, row));
            }
        }
    }

    /** Copies the whole block so a scope can restore what it changed. */
    public byte[] snapshot()
    {
        byte[] bytes = new byte[this.data.capacity()];

        this.data.get(0, bytes);

        return bytes;
    }

    public void restore(byte[] bytes)
    {
        this.data.put(0, bytes);
        this.slice = null;
    }

    /** Uploaded contents, streamed again only after a change. */
    public GpuBufferSlice getSlice()
    {
        if (this.slice == null || this.slice.buffer().isClosed())
        {
            this.slice = UniformRing.upload(this.data.duplicate().clear());
        }

        return this.slice;
    }

    private void putFloat(int offset, float value)
    {
        if (Float.floatToRawIntBits(this.data.getFloat(offset)) != Float.floatToRawIntBits(value))
        {
            this.data.putFloat(offset, value);
            this.slice = null;
        }
    }

    private int offset(String field)
    {
        Integer offset = this.offsets.get(field);

        if (offset == null)
        {
            throw new IllegalArgumentException("Uniform block " + this.name + " has no field " + field);
        }

        return offset;
    }

    /** Lays fields out with std140 rules in declaration order. */
    public static final class Builder
    {
        private final String name;
        private final Map<String, Integer> offsets = new HashMap<>();
        private final ByteBuffer defaults = ByteBuffer.allocate(1024).order(ByteOrder.nativeOrder());
        private int size;

        private Builder(String name)
        {
            this.name = name;
        }

        public Builder intField(String field)
        {
            this.add(field, 4, 4);

            return this;
        }

        public Builder floatField(String field)
        {
            this.add(field, 4, 4);

            return this;
        }

        public Builder vec2(String field)
        {
            this.add(field, 8, 8);

            return this;
        }

        public Builder vec3(String field)
        {
            this.add(field, 16, 12);

            return this;
        }

        public Builder vec4(String field, float... defaults)
        {
            int offset = this.add(field, 16, 16);

            for (int i = 0; i < defaults.length; i++)
            {
                this.defaults.putFloat(offset + i * 4, defaults[i]);
            }

            return this;
        }

        /** Defaults to identity, matching the engine's initial program state. */
        public Builder mat3(String field)
        {
            int offset = this.add(field, 16, 48);

            for (int i = 0; i < 3; i++)
            {
                this.defaults.putFloat(offset + i * 16 + i * 4, 1F);
            }

            return this;
        }

        public Builder mat4(String field)
        {
            int offset = this.add(field, 16, 64);

            for (int i = 0; i < 4; i++)
            {
                this.defaults.putFloat(offset + i * 16 + i * 4, 1F);
            }

            return this;
        }

        public UniformBlock build()
        {
            int size = (this.size + 15) / 16 * 16;

            return new UniformBlock(this.name, this.offsets, size, this.defaults);
        }

        private int add(String field, int alignment, int length)
        {
            int offset = (this.size + alignment - 1) / alignment * alignment;

            this.offsets.put(field, offset);
            this.size = offset + length;

            return offset;
        }
    }
}
