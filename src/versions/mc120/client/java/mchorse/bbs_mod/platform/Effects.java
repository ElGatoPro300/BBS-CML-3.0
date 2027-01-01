package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** The status effects of the game. */
public final class Effects
{
    private Effects()
    {}

    public static ResourceLocation id(MobEffectInstance instance)
    {
        return BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect());
    }

    /** @return the picture of an effect, or {@code null} when there is no such effect */
    public static TextureAtlasSprite icon(ResourceLocation id)
    {
        return BuiltInRegistries.MOB_EFFECT.getOptional(id).map((effect) -> Minecraft.getInstance().getMobEffectTextures().get(effect)).orElse(null);
    }

    /** How much of it is seen now, for the ones that come and go little by little. */
    public static float strength(MobEffectInstance instance, LivingEntity entity)
    {
        return instance.getFactorData().map((data) -> data.getFactor(entity, 0F)).orElse(0F);
    }
}
