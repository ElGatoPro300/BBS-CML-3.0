package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.AnimatedPlayerState;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(HumanoidRenderState.class)
public class HumanoidRenderStateMixin implements AnimatedPlayerState
{
    @Unique
    private IEntity bbs$target;

    @Unique
    private float bbs$transition;

    @Override
    public void bbs$setAnimation(IEntity target, float transition)
    {
        this.bbs$target = target;
        this.bbs$transition = transition;
    }

    @Override
    public IEntity bbs$getTarget()
    {
        return this.bbs$target;
    }

    @Override
    public float bbs$getTransition()
    {
        return this.bbs$transition;
    }
}
