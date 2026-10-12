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
    @Unique private float bbs$red;
    @Unique private float bbs$green;
    @Unique private float bbs$blue;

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
}
