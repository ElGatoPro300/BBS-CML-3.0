package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.item.ItemPickupActionClip;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ItemEntity.class)
public class ItemEntityMixin
{
    @WrapMethod(method = "onPlayerCollision")
    private void bbs$recordPickup(PlayerEntity user, Operation<Void> original)
    {
        ItemEntity item = (ItemEntity) (Object) this;

        if (!(user instanceof ServerPlayerEntity player))
        {
            original.call(user);
            return;
        }

        boolean recording = BBSMod.getActions().isRecording(player);

        if (!recording)
        {
            if (BBSMod.getActions().isFirstPersonReplayPlayer(player))
            {
                BBSMod.getActions().pickedUpItem(item);
            }

            original.call(user);
            return;
        }

        ItemStack stack = item.getStack().copy();
        ItemPickupActionClip clip = new ItemPickupActionClip();
        clip.target.capture(item);
        BBSMod.getActions().pickedUpItem(item);
        original.call(user);
        int taken = item.isRemoved() ? stack.getCount() : stack.getCount() - item.getStack().getCount();

        if (taken > 0)
        {
            clip.itemStack.set(stack.copyWithCount(taken));
            BBSMod.getActions().addAction(player, () -> clip);
        }
    }
}
