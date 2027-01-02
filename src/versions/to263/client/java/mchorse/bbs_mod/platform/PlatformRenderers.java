package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.renderer.entity.GunProjectileEntityRenderer;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/** How the entities and the blocks of the mod are drawn. */
public final class PlatformRenderers
{
    private PlatformRenderers()
    {}

    public static void register()
    {
        EntityRendererRegistry.register(BBSMod.ACTOR_ENTITY, ActorEntityRenderer::new);
        EntityRendererRegistry.register(BBSMod.GUN_PROJECTILE_ENTITY, GunProjectileEntityRenderer::new);
        BlockEntityRenderers.register(BBSMod.MODEL_BLOCK_ENTITY, ModelBlockEntityRenderer::new);
    }
}
