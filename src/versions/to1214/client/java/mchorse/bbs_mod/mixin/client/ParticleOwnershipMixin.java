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
    @Shadow protected float rCol;
    @Shadow protected float gCol;
    @Shadow protected float bCol;
    @Shadow protected float alpha;
    @Shadow protected boolean hasPhysics;
    @Shadow protected int age;
    @Unique private float bbs$red;
    @Unique private float bbs$green;
    @Unique private float bbs$blue;
    @Unique private float bbs$alpha;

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
    {
        this.bbs$red = this.rCol;
        this.bbs$green = this.gCol;
        this.bbs$blue = this.bCol;
        this.bbs$alpha = this.alpha;
    }

    @Override
    public void bbs$restoreColor()
    {
        this.rCol = this.bbs$red;
        this.gCol = this.bbs$green;
        this.bCol = this.bbs$blue;
        this.alpha = this.bbs$alpha;
    }

    @Override
    public void bbs$setCollision(boolean collision)
    {
        this.hasPhysics = collision;
    }

    @Override
    public void bbs$tint(float red, float green, float blue, float alpha)
    {
        this.rCol = this.bbs$red * red;
        this.gCol = this.bbs$green * green;
        this.bCol = this.bbs$blue * blue;
        this.alpha = this.bbs$alpha * alpha;
    }

    @Override
    public float bbs$baseRed()
    {
        return this.bbs$red;
    }

    @Override
    public float bbs$baseGreen()
    {
        return this.bbs$green;
    }

    @Override
    public float bbs$baseBlue()
    {
        return this.bbs$blue;
    }

    @Override
    public float bbs$baseAlpha()
    {
        return this.bbs$alpha;
    }

    @Override
    public int bbs$getAge()
    {
        return this.age;
    }

    @Override
    public void bbs$setColor(float red, float green, float blue, float alpha)
    {
        this.rCol = red;
        this.gCol = green;
        this.bCol = blue;
        this.alpha = alpha;
    }

    @Inject(method = "getLightCoords", at = @At("HEAD"), cancellable = true)
    private void bbs$viewLight(float transition, CallbackInfoReturnable<Integer> info)
    {
        Integer light = VanillaParticleScope.light();
        if (light != null && this.bbs$emitter != null)
        {
            info.setReturnValue(light);
        }
    }
}
