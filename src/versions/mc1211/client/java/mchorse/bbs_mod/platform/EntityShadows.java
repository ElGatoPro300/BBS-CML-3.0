package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.EntityShadowInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** What is known of the shadow that the game draws under an entity. */
public final class EntityShadows
{
    private EntityShadows()
    {}

    /** @return its radius, in blocks */
    public static float radius(Entity entity)
    {
        return ((EntityShadowInvoker) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity)).bbs$getShadowRadius(entity);
    }
}
