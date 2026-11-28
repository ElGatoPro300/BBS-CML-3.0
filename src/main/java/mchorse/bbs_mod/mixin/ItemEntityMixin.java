package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.RecordedWorldItem;
import mchorse.bbs_mod.actions.types.item.ItemPickupActionClip;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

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
    private static final EntityDataAccessor<Boolean> BBS_RECORDED = SynchedEntityData.defineId(ItemEntity.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final EntityDataAccessor<Integer> BBS_RECORDED_AGE = SynchedEntityData.defineId(ItemEntity.class, EntityDataSerializers.INT);
    @Unique
    private CompoundTag bbs$restoreData;
    @Unique
    private boolean bbs$discardOnLoad;
    @Unique
    private boolean bbs$simulating;

    @Shadow
    private int age;

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void bbs$initRecorded(SynchedEntityData.Builder builder, CallbackInfo info)
    {
        builder.define(BBS_RECORDED, false);
        builder.define(BBS_RECORDED_AGE, 0);
    }

    @Override
    public boolean bbs$isRecorded()
    {
        return ((ItemEntity) (Object) this).getEntityData().get(BBS_RECORDED);
    }

    @Override
    public void bbs$setRecorded(boolean value)
    {
        ((ItemEntity) (Object) this).getEntityData().set(BBS_RECORDED, value);
    }

    @Override
    public void bbs$setRecordedAge(int age)
    {
        ((ItemEntity) (Object) this).getEntityData().set(BBS_RECORDED_AGE, age);
    }

    @Inject(method = "getAge", at = @At("HEAD"), cancellable = true)
    private void bbs$sampleAnimationAge(CallbackInfoReturnable<Integer> info)
    {
        if (this.bbs$isRecorded())
        {
            info.setReturnValue(((ItemEntity) (Object) this).getEntityData().get(BBS_RECORDED_AGE));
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
            this.age = Math.min(this.age, 5000);

            if (!this.bbs$simulating)
            {
                item.xo = item.getX();
                item.yo = item.getY();
                item.zo = item.getZ();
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
    public void bbs$setRestoreData(CompoundTag data)
    {
        this.bbs$restoreData = data;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void bbs$saveRecovery(ValueOutput data, CallbackInfo info)
    {
        if (this.bbs$isRecorded())
        {
            data.putBoolean("BBSRecordedItem", true);
            if (this.bbs$restoreData != null)
            {
                data.store("BBSOriginalItem", CompoundTag.CODEC, this.bbs$restoreData.copy());
            }
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void bbs$loadRecovery(ValueInput data, CallbackInfo info)
    {
        if (data.getBooleanOr("BBSRecordedItem", false))
        {
            if (data.read("BBSOriginalItem", CompoundTag.CODEC).isPresent())
            {
                ActionEntityData.restore((ItemEntity) (Object) this, data.read("BBSOriginalItem", CompoundTag.CODEC).orElseThrow());
            }
            else
            {
                this.bbs$discardOnLoad = true;
            }
        }
    }

    @Inject(method = "isMergable()Z", at = @At("HEAD"), cancellable = true)
    private void bbs$preventRecordedMerge(CallbackInfoReturnable<Boolean> info)
    {
        if (this.bbs$isRecorded())
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void bbs$protectRecorded(ServerLevel world, DamageSource source, float amount, CallbackInfoReturnable<Boolean> info)
    {
        if (this.bbs$isRecorded())
        {
            info.setReturnValue(false);
        }
    }

    @WrapMethod(method = "playerTouch")
    private void bbs$recordPickup(Player user, Operation<Void> original)
    {
        if (this.bbs$isRecorded())
        {
            return;
        }
        ItemEntity item = (ItemEntity) (Object) this;

        if (!(user instanceof ServerPlayer player))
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
        ItemStack stack = item.getItem().copy();
        ItemPickupActionClip clip = new ItemPickupActionClip();
        clip.target.capture(item);
        BBSMod.getActions().pickedUpItem(item);
        original.call(user);
        int taken = item.isRemoved() ? stack.getCount() : stack.getCount() - item.getItem().getCount();

        if (taken > 0)
        {
            clip.itemStack.set(stack.copyWithCount(taken));
            BBSMod.getActions().addAction(player, () -> clip);
        }
    }
}
