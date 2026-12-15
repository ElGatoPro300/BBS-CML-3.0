package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.utils.colors.Color;

import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import org.lwjgl.system.MemoryStack;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class RecolorVertexSodiumConsumer extends RecolorVertexConsumer implements VertexBufferWriter
{
    private static final MethodHandle PUSH_HANDLE = resolvePushHandle();

    private static MethodHandle resolvePushHandle()
    {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        MethodType type = MethodType.methodType(void.class, MemoryStack.class, long.class, int.class, VertexFormat.class);

        try
        {
            return lookup.findVirtual(VertexBufferWriter.class, "sodium$push", type);
        }
        catch (NoSuchMethodException e)
        {
            try
            {
                return lookup.findVirtual(VertexBufferWriter.class, "push", type);
            }
            catch (ReflectiveOperationException fallbackError)
            {
                throw new IllegalStateException("Could not resolve VertexBufferWriter push method", fallbackError);
            }
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException("Could not access VertexBufferWriter.sodium$push", e);
        }
    }

    public RecolorVertexSodiumConsumer(VertexConsumer consumer, Color color)
    {
        super(consumer, color);
    }

    public void push(MemoryStack memoryStack, long ptr, int count, VertexFormat vertexFormat)
    {
        this.forwardPush(memoryStack, ptr, count, vertexFormat);
    }

    public void sodium$push(MemoryStack memoryStack, long ptr, int count, VertexFormat vertexFormat)
    {
        this.forwardPush(memoryStack, ptr, count, vertexFormat);
    }

    private void forwardPush(MemoryStack memoryStack, long ptr, int count, VertexFormat vertexFormat)
    {
        if (this.consumer instanceof VertexBufferWriter writer)
        {
            try
            {
                PUSH_HANDLE.invokeExact(writer, memoryStack, ptr, count, vertexFormat);
            }
            catch (RuntimeException | Error e)
            {
                throw e;
            }
            catch (Throwable t)
            {
                throw new RuntimeException("Failed to forward VertexBufferWriter push", t);
            }
        }
    }
}
