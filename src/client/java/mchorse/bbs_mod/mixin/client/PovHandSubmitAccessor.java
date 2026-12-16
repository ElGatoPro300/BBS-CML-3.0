package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public interface PovHandSubmitAccessor
{
    @Invoker("submitArmWithItem")
    void bbs$submitPovHand(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handState,
        float delta, float pitch, InteractionHand hand, float swing, ItemStack item, float equip,
        PoseStack matrices, SubmitNodeCollector consumers, int light);

    @Invoker("submitPlayerArm")
    void bbs$submitPovEmptyArm(PoseStack matrices, SubmitNodeCollector consumers, int light,
        float equip, float swing, InteractionHand hand, HumanoidArm arm, PlayerRenderState playerState);
}
