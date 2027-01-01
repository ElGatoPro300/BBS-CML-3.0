package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws an entity whose shadow depends on what it looks like. */
public abstract class PlatformEntityRenderer<T extends Entity> extends EntityRenderer<T>
{
    private static final ResourceLocation TEXTURE = Ids.parse("minecraft:textures/entity/player/wide/steve.png");

    protected PlatformEntityRenderer(EntityRendererProvider.Context context)
    {
        super(context);
    }

    /** The radius of its shadow, in blocks. */
    protected abstract float shadowOf(T entity);

    /** @param label draws what the game adds to every entity, its name */
    protected abstract void draw(T entity, float tickDelta, PoseStack matrices, MultiBufferSource consumers, int light, Runnable label);

    @Override
    public ResourceLocation getTextureLocation(T entity)
    {
        return TEXTURE;
    }

    @Override
    public void render(T entity, float yaw, float tickDelta, PoseStack matrices, MultiBufferSource consumers, int light)
    {
        this.draw(entity, tickDelta, matrices, consumers, light, () -> super.render(entity, yaw, tickDelta, matrices, consumers, light));
    }

    @Override
    protected float getShadowRadius(T entity)
    {
        return this.shadowOf(entity);
    }
}
