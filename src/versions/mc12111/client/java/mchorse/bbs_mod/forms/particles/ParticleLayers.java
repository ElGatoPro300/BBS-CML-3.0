package mchorse.bbs_mod.forms.particles;

import net.minecraft.client.particle.SingleQuadParticle;

/** The layers of the particles of the game. */
public final class ParticleLayers
{
    private ParticleLayers()
    {}

    /** @return the layer that also shows the opacity of what is drawn with the given one */
    public static SingleQuadParticle.Layer translucent(SingleQuadParticle.Layer layer)
    {
        return layer == SingleQuadParticle.Layer.OPAQUE ? SingleQuadParticle.Layer.TRANSLUCENT : layer;
    }
}
