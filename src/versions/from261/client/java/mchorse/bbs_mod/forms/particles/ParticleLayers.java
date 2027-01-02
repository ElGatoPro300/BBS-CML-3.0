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
        if (layer == SingleQuadParticle.Layer.OPAQUE_TERRAIN)
        {
            return SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN;
        }

        if (layer == SingleQuadParticle.Layer.OPAQUE_ITEMS)
        {
            return SingleQuadParticle.Layer.TRANSLUCENT_ITEMS;
        }

        return layer == SingleQuadParticle.Layer.OPAQUE ? SingleQuadParticle.Layer.TRANSLUCENT : layer;
    }
}
