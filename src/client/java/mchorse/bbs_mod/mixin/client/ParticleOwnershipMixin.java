package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.particle.Particle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Particle.class)
public abstract class ParticleOwnershipMixin implements ManagedVanillaParticle
{
    @Unique private VanillaParticleEmitter bbs$emitter;
    @Unique private boolean bbs$freeOfWater;
    @Unique private boolean bbs$ofFilm;
    @Shadow protected boolean collidesWithWorld;
    @Shadow protected int age;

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
    public boolean bbs$isFreeOfWater()
    {
        return this.bbs$freeOfWater;
    }

    @Override
    public void bbs$freeFromWater()
    {
        this.bbs$freeOfWater = true;
    }

    @Override
    public boolean bbs$isOfFilm()
    {
        return this.bbs$ofFilm;
    }

    @Override
    public void bbs$setOfFilm()
    {
        this.bbs$ofFilm = true;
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

    @Override
    public void bbs$tint(float red, float green, float blue, float alpha)
    {}

    @Override
    public float bbs$baseRed()
    {
        return 1F;
    }

    @Override
    public float bbs$baseGreen()
    {
        return 1F;
    }

    @Override
    public float bbs$baseBlue()
    {
        return 1F;
    }

    @Override
    public float bbs$baseAlpha()
    {
        return 1F;
    }

    @Override
    public int bbs$getAge()
    {
        return this.age;
    }

    @Override
    public void bbs$setColor(float red, float green, float blue, float alpha)
    {}

    @Inject(method = "getBrightness", at = @At("HEAD"), cancellable = true)
    private void bbs$viewLight(float transition, CallbackInfoReturnable<Integer> info)
    {
        Integer light = VanillaParticleScope.light();
        if (light != null && this.bbs$emitter != null)
        {
            info.setReturnValue(light);
        }
    }
}
