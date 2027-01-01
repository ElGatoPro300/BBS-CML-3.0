package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws an entity whose shadow depends on what it looks like. */
public abstract class PlatformEntityRenderer<T extends Entity> extends EntityRenderer<T, PlatformEntityRenderer.State<T>>
{
    protected PlatformEntityRenderer(EntityRendererProvider.Context context)
    {
        super(context);
    }

    /** The radius of its shadow, in blocks. */
    protected abstract float shadowOf(T entity);

    /** @param label draws what the game adds to every entity, its name */
    protected abstract void draw(T entity, float tickDelta, PoseStack matrices, MultiBufferSource consumers, int light, Runnable label);

    @Override
    public State<T> createRenderState()
    {
        return new State<>();
    }

    @Override
    public void extractRenderState(T entity, State<T> state, float tickDelta)
    {
        super.extractRenderState(entity, state, tickDelta);

        state.entity = entity;
        state.tickDelta = tickDelta;
    }

    @Override
    public void render(State<T> state, PoseStack matrices, MultiBufferSource consumers, int light)
    {
        /* A state that nobody filled has no entity to draw */
        if (state.entity != null)
        {
            this.draw(state.entity, state.tickDelta, matrices, consumers, light, () -> super.render(state, matrices, consumers, light));
        }
    }

    @Override
    protected float getShadowRadius(State<T> state)
    {
        return state.entity == null ? super.getShadowRadius(state) : this.shadowOf(state.entity);
    }

    /** The mod draws from the entity itself, as what it looks like changes while it is drawn. */
    public static class State<T> extends EntityRenderState
    {
        T entity;
        float tickDelta;
    }
}
