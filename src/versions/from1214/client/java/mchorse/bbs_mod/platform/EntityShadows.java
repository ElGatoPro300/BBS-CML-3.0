package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.EntityShadowInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

/** What is known of the shadow that the game draws under an entity. */
public final class EntityShadows
{
    private EntityShadows()
    {}

    /** @return its radius, in blocks */
    @SuppressWarnings("unchecked")
    public static float radius(Entity entity)
    {
        EntityRenderer<Entity, EntityRenderState> renderer = (EntityRenderer<Entity, EntityRenderState>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);

        return ((EntityShadowInvoker) renderer).bbs$getShadowRadius(renderer.createRenderState(entity, 0F));
    }
}
