package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(ItemInHandRenderer.class)
public interface PovHeldItemAccessor
{
    @Accessor("mainHandItem")
    ItemStack bbs$getPovMainItem();

    @Accessor("offHandItem")
    ItemStack bbs$getPovOffItem();

    @Accessor("mainHandHeight")
    float bbs$getPovMainEquip();

    @Accessor("offHandHeight")
    float bbs$getPovOffEquip();

    @Invoker("renderArmWithItem")
    void bbs$drawPovHand(AbstractClientPlayer player, float delta, float pitch, InteractionHand hand,
        float swing, ItemStack stack, float equip, PoseStack matrices,
        SubmitNodeCollector consumers, int light);

    @Invoker("renderPlayerArm")
    void bbs$drawPovEmptyArm(PoseStack matrices, SubmitNodeCollector consumers, int light,
        float equip, float swing, HumanoidArm arm);
}
