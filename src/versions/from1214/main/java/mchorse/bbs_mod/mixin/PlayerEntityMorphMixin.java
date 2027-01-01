package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.entity.IStepSoundSource;
import mchorse.bbs_mod.entity.MobStepSounds;
import mchorse.bbs_mod.morphing.IMorphProvider;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Player.class)
public abstract class PlayerEntityMorphMixin extends LivingEntity implements IMorphProvider
{
    public Morph morph = new Morph(this);

    @Unique
    private final MobStepSounds bbs$mobSteps = new MobStepSounds();

    protected PlayerEntityMorphMixin(EntityType<? extends LivingEntity> entityType, Level world)
    {
        super(entityType, world);
    }

    @Override
    public Morph getMorph()
    {
        return this.morph;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void onTick(CallbackInfo info)
    {
        this.morph.update();
    }

    /**
     * A player morphed into a mob steps like it. The sounds go through the player's own method, so
     * the player hears them from the client and everybody else from the server, like vanilla steps.
     * In water the vanilla swimming sound stays.
     */
    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void bbs$playMobStep(BlockPos pos, BlockState state, CallbackInfo info)
    {
        if (this.isInWater())
        {
            return;
        }

        List<IStepSoundSource.Step> steps = this.bbs$mobSteps.capture(this.level(), this.morph.getForm(), this.getX(), this.getY(), this.getZ(), pos, state);

        if (steps == null)
        {
            return;
        }

        for (IStepSoundSource.Step step : steps)
        {
            this.playSound(step.sound(), step.volume(), step.pitch());
        }

        info.cancel();
    }
}
