package mchorse.bbs_mod.integration;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.EntityType;
import net.minecraft.util.Identifier;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;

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
     * Required by this version of the API and not by others, so it has no override annotation and does nothing:
     * everything is registered through the context above.
     */
    public void onInitializeDynamicLights()
    {}
}
