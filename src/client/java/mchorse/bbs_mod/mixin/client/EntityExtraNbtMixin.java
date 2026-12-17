package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.forms.renderers.mob.ExtraNbtHolder;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.storage.WriteView;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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

    @Inject(method = "writeData", at = @At("RETURN"))
    private void bbs$appendExtraNbt(WriteView view, CallbackInfo info)
    {
        if (this.bbs$extraNbt != null && BBSSettings.recordingMobNbtForTextureMods.get() && view instanceof NbtWriteView nbtView)
        {
            NbtPathOverlay.addMissing(nbtView.getNbt(), this.bbs$extraNbt);
        }
    }
}
