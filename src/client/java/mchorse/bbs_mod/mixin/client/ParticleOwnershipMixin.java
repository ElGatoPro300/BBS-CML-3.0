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
    @Shadow protected float red;
    @Shadow protected float green;
    @Shadow protected float blue;
    @Shadow protected boolean collidesWithWorld;
    @Unique private float bbs$red;
    @Unique private float bbs$green;
    @Unique private float bbs$blue;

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
    {
        this.bbs$red = this.red;
        this.bbs$green = this.green;
        this.bbs$blue = this.blue;
    }

    @Override
    public void bbs$restoreColor()
    {
        this.red = this.bbs$red;
        this.green = this.bbs$green;
        this.blue = this.bbs$blue;
    }

    @Override
    public void bbs$setCollision(boolean collision)
    {
        this.collidesWithWorld = collision;
    }
}
