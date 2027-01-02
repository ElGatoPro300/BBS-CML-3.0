package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.ParticleLayers;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.particle.SingleQuadParticle;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/** Billboard colors moved out of the base particle in Minecraft 1.21.11. */
@Mixin(SingleQuadParticle.class)
public abstract class BillboardParticleColorMixin implements ManagedVanillaParticle
{
    @Shadow protected float rCol;
    @Shadow protected float gCol;
    @Shadow protected float bCol;
    @Shadow public float alpha;
    @Unique private float bbs$red;
    @Unique private float bbs$green;
    @Unique private float bbs$blue;
    @Unique private float bbs$alpha;

    /** The opaque layer ignores the opacity that a film gives to its particles. */
    @ModifyExpressionValue(method = "extractRotatedQuad*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/SingleQuadParticle;getLayer()Lnet/minecraft/client/particle/SingleQuadParticle$Layer;"))
    private SingleQuadParticle.Layer bbs$showOpacity(SingleQuadParticle.Layer layer)
    {
        return VanillaParticleScope.translucent() ? ParticleLayers.translucent(layer) : layer;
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
    public void bbs$setColor(float red, float green, float blue, float alpha)
    {
        this.rCol = red;
        this.gCol = green;
        this.bCol = blue;
        this.alpha = alpha;
    }
}
