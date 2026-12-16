package mchorse.bbs_mod.client.render;

import mchorse.bbs_mod.graphics.RenderPipelineUtils;

import mchorse.bbs_mod.graphics.ImmediateDraw;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.HashMap;
import java.util.Map;
import java.util.SequencedMap;

/**
 * Compatibility bridge for BBS vertex buffering and form rendering.
 * Preserves the MultiBufferSource contract for BBS forms and immediate drawing.
 */
public interface MultiBufferSource
{
    VertexConsumer getBuffer(RenderType renderType);

    public static class BufferSource implements MultiBufferSource
    {
        protected final ByteBufferBuilder allocator;
        protected final SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers;
        protected final Map<RenderType, BufferBuilder> startedBuffers = new HashMap<>();
        protected RenderType lastSharedType;

        public BufferSource(ByteBufferBuilder allocator, SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers)
        {
            this.allocator = allocator;
            this.fixedBuffers = fixedBuffers;
        }

        @Override
        public VertexConsumer getBuffer(RenderType renderType)
        {
            BufferBuilder started = this.startedBuffers.get(renderType);

            if (started != null)
            {
                return started;
            }

            ByteBufferBuilder bufferAllocator = this.fixedBuffers.get(renderType);

            if (bufferAllocator != null)
            {
                BufferBuilder builder = new BufferBuilder(bufferAllocator, renderType.primitiveTopology(), renderType.format());

                this.startedBuffers.put(renderType, builder);

                return builder;
            }

            if (this.lastSharedType != null)
            {
                this.endBatch(this.lastSharedType);
            }

            this.lastSharedType = renderType;
            BufferBuilder builder = new BufferBuilder(this.allocator, renderType.primitiveTopology(), renderType.format());

            this.startedBuffers.put(renderType, builder);

            return builder;
        }

        public void endBatch()
        {
            if (this.lastSharedType != null)
            {
                this.endBatch(this.lastSharedType);
            }

            for (RenderType type : this.fixedBuffers.keySet())
            {
                this.endBatch(type);
            }
        }

        public void endBatch(RenderType renderType)
        {
            BufferBuilder builder = this.startedBuffers.remove(renderType);

            if (builder != null)
            {
                MeshData built = builder.build();

                if (built != null)
                {
                    this.drawBuffer(renderType, built);
                }

                if (renderType.equals(this.lastSharedType))
                {
                    this.lastSharedType = null;
                }
            }
        }

        public void endLastBatch()
        {
            if (this.lastSharedType != null)
            {
                this.endBatch(this.lastSharedType);
            }
        }

        public void drawBuffer(RenderType layer, MeshData buffer)
        {
            ImmediateDraw.draw(buffer, RenderPipelineUtils.pipeline(layer));
        }
    }
}
