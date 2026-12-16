package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.forms.renderers.mob.ExtraNbtHolder;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Appends to an entity's NBT the extra keys it was given (see {@link ExtraNbtHolder}). Only the entities of mob forms are
 * given any, so every other entity writes what it always wrote; a key the entity writes itself is never replaced.
 */
@Mixin(Entity.class)
public abstract class EntityExtraNbtMixin implements ExtraNbtHolder
{
    @Unique
    private NbtCompound bbs$extraNbt;

    @Override
    public void bbs$setExtraNbt(NbtCompound extra)
    {
        this.bbs$extraNbt = extra;
    }

    @Override
    public NbtCompound bbs$getExtraNbt()
    {
        return this.bbs$extraNbt;
    }

    @Inject(method = "writeNbt", at = @At("RETURN"))
    private void bbs$appendExtraNbt(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> info)
    {
        if (this.bbs$extraNbt != null && BBSSettings.recordingMobNbtForTextureMods.get())
        {
            NbtPathOverlay.addMissing(info.getReturnValue(), this.bbs$extraNbt);
        }
    }
}
