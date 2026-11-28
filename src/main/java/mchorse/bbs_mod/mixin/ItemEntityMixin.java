package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.RecordedWorldItem;
import mchorse.bbs_mod.actions.types.item.ItemPickupActionClip;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ItemEntity.class)
public class ItemEntityMixin implements RecordedWorldItem
{
    @Unique
    private static final TrackedData<Boolean> BBS_RECORDED = DataTracker.registerData(ItemEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    @Unique
    private static final TrackedData<Integer> BBS_RECORDED_AGE = DataTracker.registerData(ItemEntity.class, TrackedDataHandlerRegistry.INTEGER);
    @Unique
    private NbtCompound bbs$restoreData;
    @Unique
    private boolean bbs$discardOnLoad;
    @Unique
    private boolean bbs$simulating;

    @Shadow
    private int itemAge;

    @Inject(method = "initDataTracker", at = @At("TAIL"))
    private void bbs$initRecorded(DataTracker.Builder builder, CallbackInfo info)
    {
        builder.add(BBS_RECORDED, false);
        builder.add(BBS_RECORDED_AGE, 0);
    }

    @Override
    public boolean bbs$isRecorded()
    {
        return ((ItemEntity) (Object) this).getDataTracker().get(BBS_RECORDED);
    }

    @Override
    public void bbs$setRecorded(boolean value)
    {
        ((ItemEntity) (Object) this).getDataTracker().set(BBS_RECORDED, value);
    }

    @Override
    public void bbs$setRecordedAge(int age)
    {
        ((ItemEntity) (Object) this).getDataTracker().set(BBS_RECORDED_AGE, age);
    }

    @Inject(method = "getItemAge", at = @At("HEAD"), cancellable = true)
    private void bbs$sampleAnimationAge(CallbackInfoReturnable<Integer> info)
    {
        if (this.bbs$isRecorded())
        {
            info.setReturnValue(((ItemEntity) (Object) this).getDataTracker().get(BBS_RECORDED_AGE));
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void bbs$freezeRecorded(CallbackInfo info)
    {
        ItemEntity item = (ItemEntity) (Object) this;
        if (this.bbs$discardOnLoad)
        {
            item.discard();
            info.cancel();
        }
        else if (this.bbs$isRecorded())
        {
            /* A recorded item does not despawn: its age is the one of the recording */
            this.itemAge = Math.min(this.itemAge, 5000);

            if (!this.bbs$simulating)
            {
                item.lastX = item.getX();
                item.lastY = item.getY();
                item.lastZ = item.getZ();
                info.cancel();
            }
        }
    }

    @Override
    public void bbs$setSimulating(boolean value)
    {
        this.bbs$simulating = value;
    }

    @Override
    public void bbs$setRestoreData(NbtCompound data)
    {
        this.bbs$restoreData = data;
    }

    @Inject(method = "writeCustomData", at = @At("TAIL"))
    private void bbs$saveRecovery(WriteView data, CallbackInfo info)
    {
        if (this.bbs$isRecorded())
        {
            data.putBoolean("BBSRecordedItem", true);
            if (this.bbs$restoreData != null)
            {
                data.put("BBSOriginalItem", NbtCompound.CODEC, this.bbs$restoreData.copy());
            }
        }
    }

    @Inject(method = "readCustomData", at = @At("TAIL"))
    private void bbs$loadRecovery(ReadView data, CallbackInfo info)
    {
        if (data.getBoolean("BBSRecordedItem", false))
        {
            if (data.read("BBSOriginalItem", NbtCompound.CODEC).isPresent())
            {
                ActionEntityData.restore((ItemEntity) (Object) this, data.read("BBSOriginalItem", NbtCompound.CODEC).orElseThrow());
            }
            else
            {
                this.bbs$discardOnLoad = true;
            }
        }
    }

    @Inject(method = "canMerge()Z", at = @At("HEAD"), cancellable = true)
    private void bbs$preventRecordedMerge(CallbackInfoReturnable<Boolean> info)
    {
        if (this.bbs$isRecorded())
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void bbs$protectRecorded(ServerWorld world, DamageSource source, float amount, CallbackInfoReturnable<Boolean> info)
    {
        if (this.bbs$isRecorded())
        {
            info.setReturnValue(false);
        }
    }

    @WrapMethod(method = "onPlayerCollision")
    private void bbs$recordPickup(PlayerEntity user, Operation<Void> original)
    {
        if (this.bbs$isRecorded())
        {
            return;
        }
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

        BBSMod.getActions().getRecorder(player).observeItem(item);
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
