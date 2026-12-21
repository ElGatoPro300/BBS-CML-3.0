package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;

import net.minecraft.client.particle.BillboardParticle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Billboard colors moved out of the base particle in Minecraft 1.21.11. */
@Mixin(BillboardParticle.class)
public abstract class BillboardParticleColorMixin implements ManagedVanillaParticle
{
    @Shadow protected float red;
    @Shadow protected float green;
    @Shadow protected float blue;
    @Shadow public float alpha;
    @Unique private float bbs$red;
    @Unique private float bbs$green;
    @Unique private float bbs$blue;
    @Unique private float bbs$alpha;

    @Override
    public void bbs$saveColor()
    {
        this.bbs$red = this.red;
        this.bbs$green = this.green;
        this.bbs$blue = this.blue;
        this.bbs$alpha = this.alpha;
    }

    @Override
    public void bbs$restoreColor()
    {
        this.red = this.bbs$red;
        this.green = this.bbs$green;
        this.blue = this.bbs$blue;
        this.alpha = this.bbs$alpha;
    }

    @Override
    public void bbs$tint(float red, float green, float blue, float alpha)
    {
        this.red = this.bbs$red * red;
        this.green = this.bbs$green * green;
        this.blue = this.bbs$blue * blue;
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
    public void bbs$setColor(float red, float green, float blue, float alpha)
    {
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.alpha = alpha;
    }
}
