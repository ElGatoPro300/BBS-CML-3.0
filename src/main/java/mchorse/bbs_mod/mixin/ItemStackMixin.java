package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.item.UseBlockItemActionClip;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.forms.forms.ItemForm;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ItemStack.class)
public class ItemStackMixin
{
    @WrapMethod(method = "hasFoil")
    private boolean bbs$renderGlint(Operation<Boolean> original)
    {
        CompoundTag nbt = ((ItemStack) (Object) this).getTag();

        return nbt != null && nbt.contains(ItemForm.GLINT_OVERRIDE_NBT, 1)
            ? nbt.getBoolean(ItemForm.GLINT_OVERRIDE_NBT)
            : original.call();
    }

    @WrapMethod(method = "use")
    private InteractionResultHolder<ItemStack> bbs$recordUse(Level world, Player user, InteractionHand hand, Operation<InteractionResultHolder<ItemStack>> original)
    {
        if (!(user instanceof ServerPlayer player) || !BBSMod.getActions().isRecording(player))
        {
            return original.call(world, user, hand);
        }

        UseItemActionClip clip = this.bbs$useClip(user, hand, UseItemActionClip.START, 0);
        return BBSMod.getActions().capture(player, clip, () -> original.call(world, user, hand), result -> result.getResult().consumesAction());
    }

    @WrapMethod(method = "releaseUsing")
    private void bbs$recordRelease(Level world, LivingEntity user, int remainingTicks, Operation<Void> original)
    {
        if (!(user instanceof ServerPlayer player) || !BBSMod.getActions().isRecording(player))
        {
            original.call(world, user, remainingTicks);
            return;
        }

        UseItemActionClip clip = this.bbs$useClip(player, user.getUsedItemHand(), UseItemActionClip.RELEASE, remainingTicks);
        BBSMod.getActions().capture(player, clip, () ->
        {
            original.call(world, user, remainingTicks);
            return true;
        }, result -> result);
    }

    @WrapMethod(method = "finishUsingItem")
    private ItemStack bbs$recordFinish(Level world, LivingEntity user, Operation<ItemStack> original)
    {
        if (!(user instanceof ServerPlayer player) || !BBSMod.getActions().isRecording(player))
        {
            return original.call(world, user);
        }

        UseItemActionClip clip = this.bbs$useClip(player, user.getUsedItemHand(), UseItemActionClip.FINISH, 0);
        return BBSMod.getActions().capture(player, clip, () ->
        {
            ItemStack result = original.call(world, user);
            clip.resultStack.set(result.copy());
            clip.recordedResult.set(true);
            return result;
        }, result -> true);
    }

    @WrapMethod(method = "useOn")
    private InteractionResult bbs$recordUseOnBlock(UseOnContext context, Operation<InteractionResult> original)
    {
        if (!(context.getPlayer() instanceof ServerPlayer player) || !BBSMod.getActions().isRecording(player))
        {
            return original.call(context);
        }

        UseBlockItemActionClip clip = new UseBlockItemActionClip();
        clip.hit.setHitResult(context);
        clip.itemStack.set(context.getItemInHand().copy());
        clip.hand.set(context.getHand() == InteractionHand.MAIN_HAND);
        clip.creative.set(player.getAbilities().instabuild);
        return BBSMod.getActions().capture(player, clip, () -> original.call(context), InteractionResult::consumesAction);
    }

    @Unique
    private UseItemActionClip bbs$useClip(Player user, InteractionHand hand, int phase, int remainingTicks)
    {
        UseItemActionClip clip = new UseItemActionClip();
        clip.itemStack.set(((ItemStack) (Object) this).copy());
        clip.hand.set(hand == InteractionHand.MAIN_HAND);
        clip.creative.set(user.getAbilities().instabuild);
        clip.phase.set(phase);
        clip.remainingTicks.set(remainingTicks);
        return clip;
    }
}
