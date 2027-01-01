package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.entity.IStepSoundSource;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(Entity.class)
public abstract class EntityStepSoundMixin implements IStepSoundSource
{
    /** Collects the sounds of this entity instead of playing them, only while a step is being asked for. */
    @Unique
    private List<IStepSoundSource.Step> bbs$steps;

    @Shadow
    protected void playStepSound(BlockPos pos, BlockState state)
    {}

    @Shadow
    public abstract boolean isSilent();

    @Override
    public List<IStepSoundSource.Step> bbs$captureStep(BlockPos pos, BlockState state)
    {
        List<IStepSoundSource.Step> steps = new ArrayList<>();

        this.bbs$steps = steps;

        try
        {
            this.playStepSound(pos, state);
        }
        finally
        {
            this.bbs$steps = null;
        }

        return steps;
    }

    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$collectStep(SoundEvent sound, float volume, float pitch, CallbackInfo info)
    {
        if (this.bbs$steps == null)
        {
            return;
        }

        if (!this.isSilent())
        {
            this.bbs$steps.add(new IStepSoundSource.Step(sound, volume, pitch));
        }

        info.cancel();
    }
}
