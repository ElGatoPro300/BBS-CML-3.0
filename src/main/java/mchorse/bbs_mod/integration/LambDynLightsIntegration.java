package mchorse.bbs_mod.integration;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.EntityType;
import net.minecraft.util.Identifier;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;

/**
 * Entrypoint of the optional LambDynLights mod: it is only loaded when that mod is present
 * (see the lambdynlights:initializer entrypoint of fabric.mod.json), so nothing changes without it.
 */
public class LambDynLightsIntegration implements DynamicLightsInitializer
{
    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context)
    {
        context.entityLightSourceManager().onRegisterEvent().register(Identifier.of(BBSMod.MOD_ID, "forms"), (register) ->
        {
            register.register(BBSMod.ACTOR_ENTITY, FormEntityLuminance.INSTANCE);
            register.register(BBSMod.GUN_PROJECTILE_ENTITY, FormEntityLuminance.INSTANCE);
            register.register(EntityType.PLAYER, FormEntityLuminance.INSTANCE);
        });
    }

    /**
     * Required by LambDynLights for Minecraft 1.21.1 and removed from 1.21.4 on, so it has no override annotation
     * and does nothing: everything is registered through the context above.
     */
    @SuppressWarnings("removal")
    public void onInitializeDynamicLights(ItemLightSourceManager itemLightSourceManager)
    {}
}
