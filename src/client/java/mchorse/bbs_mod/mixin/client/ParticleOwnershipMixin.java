package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;

import net.minecraft.client.particle.Particle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Particle.class)
public abstract class ParticleOwnershipMixin implements ManagedVanillaParticle
{
    @Unique private VanillaParticleEmitter bbs$emitter;
    @Shadow protected boolean collidesWithWorld;

    @Override
    public VanillaParticleEmitter bbs$getEmitter()
    {
        return this.bbs$emitter;
    }

    @Override
    public void bbs$setEmitter(VanillaParticleEmitter emitter)
    {
        this.bbs$emitter = emitter;
        this.bbs$saveColor();
    }

    @Override
    public void bbs$saveColor()
    {}

    @Override
    public void bbs$restoreColor()
    {}

    @Override
    public void bbs$setCollision(boolean collision)
    {
        this.collidesWithWorld = collision;
    }
}
