package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface EntityShadowInvoker
{
    @Invoker("getShadowRadius")
    public float bbs$getShadowRadius(Entity entity);
}
