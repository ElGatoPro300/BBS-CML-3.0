package mchorse.bbs_mod.integration;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.forms.utils.FormLightLevel;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;

import dev.lambdaurora.lambdynlights.api.DynamicLightHandlers;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;

/**
 * Entrypoint of the optional LambDynLights mod: it is only loaded when that mod is present
 * (see the dynamiclights entrypoint of fabric.mod.json), so nothing changes without it.
 * Minecraft 1.20.4 only has the 2.x line of the mod, which has the handler API and not the entity light source one.
 */
public class LambDynLightsIntegration implements DynamicLightsInitializer
{
    @Override
    public void onInitializeDynamicLights()
    {
        DynamicLightHandlers.registerDynamicLightHandler(BBSMod.ACTOR_ENTITY, (ActorEntity entity) -> FormLightLevel.of(entity.getForm()));
        DynamicLightHandlers.registerDynamicLightHandler(BBSMod.GUN_PROJECTILE_ENTITY, (GunProjectileEntity entity) -> FormLightLevel.of(entity.getForm()));
        DynamicLightHandlers.registerDynamicLightHandler(EntityType.PLAYER, (PlayerEntity player) ->
        {
            Morph morph = Morph.getMorph(player);

            return morph == null ? 0 : FormLightLevel.of(morph.getForm());
        });
    }
}
