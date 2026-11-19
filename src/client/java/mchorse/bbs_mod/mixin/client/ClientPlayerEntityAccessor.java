package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LocalPlayer.class)
public interface ClientPlayerEntityAccessor
{
    @Accessor("crouching")
    public void bbs$setIsSneakingPose(boolean sneaking);

    @Accessor("startedUsingItem")
    boolean bbs$isPovUsingItem();

    @Accessor("startedUsingItem")
    void bbs$setPovUsingItem(boolean using);

    @Accessor("usingItemHand")
    InteractionHand bbs$getPovActiveHand();

    @Accessor("usingItemHand")
    void bbs$setPovActiveHand(InteractionHand hand);
}
