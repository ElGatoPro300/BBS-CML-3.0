package mchorse.bbs_mod.entity;

import net.minecraft.block.BlockState;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/** Implemented on every entity by a mixin: asks it for its own footstep without playing it. */
public interface IStepSoundSource
{
    public List<Step> bbs$captureStep(BlockPos pos, BlockState state);

    public record Step(SoundEvent sound, float volume, float pitch)
    {}
}
