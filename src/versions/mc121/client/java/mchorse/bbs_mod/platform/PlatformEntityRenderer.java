package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;

/** Draws an entity whose shadow depends on what it looks like. */
public abstract class PlatformEntityRenderer<T extends Entity> extends EntityRenderer<T>
{
    protected PlatformEntityRenderer(EntityRendererProvider.Context context)
    {
        super(context);
    }

    /** The radius of its shadow, in blocks. */
    protected abstract float shadowOf(T entity);

    /** To be called when it is drawn, for the versions of the game that read the radius after it. */
    protected void updateShadow(T entity)
    {}

    @Override
    protected float getShadowRadius(T entity)
    {
        return this.shadowOf(entity);
    }
}
