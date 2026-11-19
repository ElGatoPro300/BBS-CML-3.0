package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface ClientPlayerEntityAccessor
{
    @Accessor("inSneakingPose")
    public void bbs$setIsSneakingPose(boolean sneaking);

    @Accessor("usingItem")
    boolean bbs$isPovUsingItem();

    @Accessor("usingItem")
    void bbs$setPovUsingItem(boolean using);

    @Accessor("activeHand")
    Hand bbs$getPovActiveHand();

    @Accessor("activeHand")
    void bbs$setPovActiveHand(Hand hand);
}
