package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.ItemInHandRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemInHandRenderer.class)
public interface PovHeldItemAccessor
{
    @Accessor("mainHand")
    ItemStack bbs$getPovMainItem();

    @Accessor("offHand")
    ItemStack bbs$getPovOffItem();

    @Accessor("equipProgressMainHand")
    float bbs$getPovMainEquip();

    @Accessor("equipProgressOffHand")
    float bbs$getPovOffEquip();

    @Invoker("renderFirstPersonItem")
    void bbs$drawPovHand(AbstractClientPlayer player, float delta, float pitch, InteractionHand hand,
        float swing, ItemStack stack, float equip, PoseStack matrices,
        SubmitNodeCollector consumers, int light);

    @Invoker("renderArmHoldingItem")
    void bbs$drawPovEmptyArm(PoseStack matrices, SubmitNodeCollector consumers, int light,
        float equip, float swing, HumanoidArm arm);
}
