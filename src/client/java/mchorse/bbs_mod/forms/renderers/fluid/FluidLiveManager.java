package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.FluidFormRenderer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;

/** World ticks, never draw passes, advance live fluids. */
public final class FluidLiveManager
{
    private final Map<FluidFormRenderer, Boolean> renderers = new WeakHashMap<>();
    private long tick;
    private BlockScope block;

    public void register(FluidFormRenderer renderer)
    {
        this.renderers.put(renderer, Boolean.TRUE);
    }

    public void tick()
    {
        if (MinecraftClient.getInstance().world == null || MinecraftClient.getInstance().isPaused())
        {
            return;
        }

        this.tick++;

        for (FluidFormRenderer renderer : this.renderers.keySet())
        {
            renderer.stepWorld(this.tick);
        }
    }

    public long tickCount()
    {
        return this.tick;
    }

    public BlockScope openBlock(IEntity owner, Matrix4f stackToWorld)
    {
        return new BlockScope(owner, stackToWorld);
    }

    public Matrix4f blockSurface(IEntity owner, MatrixStack stack)
    {
        return this.block != null && this.block.owner == owner
            ? new Matrix4f(this.block.stackToWorld).mul(stack.peek().getPositionMatrix()) : null;
    }

    public void clear()
    {
        for (FluidFormRenderer renderer : this.renderers.keySet())
        {
            renderer.clearWorld();
        }

        this.renderers.clear();
        this.tick = 0L;
    }

    /** Captures a placed block's outer transform without retaining its entity beyond the draw. */
    public final class BlockScope implements AutoCloseable
    {
        private final IEntity owner;
        private final Matrix4f stackToWorld;
        private final BlockScope previous;

        private BlockScope(IEntity owner, Matrix4f stackToWorld)
        {
            this.owner = owner;
            this.stackToWorld = stackToWorld;
            this.previous = FluidLiveManager.this.block;
            FluidLiveManager.this.block = this;
        }

        @Override
        public void close()
        {
            FluidLiveManager.this.block = this.previous;
        }
    }
}
