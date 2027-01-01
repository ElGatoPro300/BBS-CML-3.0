package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** The status effects of the game. */
public final class Effects
{
    private Effects()
    {}

    public static Identifier id(MobEffectInstance instance)
    {
        return BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect().value());
    }

    /** @return the picture of an effect, or {@code null} when there is no such effect */
    public static TextureAtlasSprite icon(Identifier id)
    {
        return BuiltInRegistries.MOB_EFFECT.get(id).<TextureAtlasSprite>map((effect) -> Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.GUI).getSprite(Gui.getMobEffectSprite(effect))).orElse(null);
    }

    /** How much of it is seen now, for the ones that come and go little by little. */
    public static float strength(MobEffectInstance instance, LivingEntity entity)
    {
        return instance.getBlendFactor(entity, 0F);
    }
}
