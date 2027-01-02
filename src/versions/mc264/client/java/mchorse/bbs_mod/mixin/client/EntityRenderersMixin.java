package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.renderer.entity.GunProjectileEntityRenderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderers.class)
public class EntityRenderersMixin
{
    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void bbs$registerModEntities(WritableRegistry<EntityRendererProvider<?>> registry, CallbackInfo ci)
    {
        EntityRenderers.register(registry, BBSMod.ACTOR_ENTITY, ActorEntityRenderer::new);
        EntityRenderers.register(registry, BBSMod.GUN_PROJECTILE_ENTITY, GunProjectileEntityRenderer::new);
    }
}
