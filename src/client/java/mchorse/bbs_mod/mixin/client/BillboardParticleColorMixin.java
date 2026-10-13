package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;

import net.minecraft.client.particle.SingleQuadParticle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Billboard colors moved out of the base particle in Minecraft 1.21.11. */
@Mixin(SingleQuadParticle.class)
public abstract class BillboardParticleColorMixin implements ManagedVanillaParticle
{
    @Shadow protected float rCol;
    @Shadow protected float gCol;
    @Shadow protected float bCol;
    @Unique private float bbs$red;
    @Unique private float bbs$green;
    @Unique private float bbs$blue;

    @Override
    public void bbs$saveColor()
    {
        this.bbs$red = this.rCol;
        this.bbs$green = this.gCol;
        this.bbs$blue = this.bCol;
    }

    @Override
    public void bbs$restoreColor()
    {
        this.rCol = this.bbs$red;
        this.gCol = this.bbs$green;
        this.bCol = this.bbs$blue;
    }
}
