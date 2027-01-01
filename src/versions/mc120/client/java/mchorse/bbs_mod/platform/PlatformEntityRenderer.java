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

    /** To be called when it is drawn: the game reads the radius after it. */
    protected void updateShadow(T entity)
    {
        this.shadowRadius = this.shadowOf(entity);
    }
}
