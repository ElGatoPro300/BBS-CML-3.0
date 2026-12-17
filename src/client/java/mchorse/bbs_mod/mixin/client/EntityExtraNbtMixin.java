package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.forms.renderers.mob.ExtraNbtHolder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;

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
    private CompoundTag bbs$extraNbt;

    @Override
    public void bbs$setExtraNbt(CompoundTag extra)
    {
        this.bbs$extraNbt = extra;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void bbs$appendExtraNbt(ValueOutput view, CallbackInfo info)
    {
        if (this.bbs$extraNbt != null && BBSSettings.recordingMobNbtForTextureMods.get() && view instanceof TagValueOutput nbtView)
        {
            NbtPathOverlay.addMissing(nbtView.buildResult(), this.bbs$extraNbt);
        }
    }
}
