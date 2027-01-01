package mchorse.bbs_mod.particles.emitter;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.platform.BuiltMesh;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.Programs;

/** Draws the particle that stands for an emitter in the lists. */
public final class ParticleIcon
{
    private ParticleIcon()
    {}

    public static void draw(BuiltMesh mesh)
    {
        Programs.use(Programs::positionTexColor);
        GlState.disableCull();
        Meshes.draw(mesh);
        GlState.enableCull();
    }
}
