package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.BBSModClient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

/** The particles of the game that are made while it is open are of a film, and not of the world. */
public final class FilmParticleScope implements AutoCloseable
{
    private final IsolatedParticleHost host;

    public static FilmParticleScope open()
    {
        return new FilmParticleScope(true);
    }

    /** Does nothing for an entity that lives in the world. */
    public static FilmParticleScope of(Entity entity)
    {
        return new FilmParticleScope(BBSModClient.getFilms() != null && BBSModClient.getFilms().getWorldEntities().contains(entity));
    }

    /** Does nothing for a particle of the world. */
    public static FilmParticleScope of(ManagedVanillaParticle particle)
    {
        return new FilmParticleScope(particle.bbs$isOfFilm());
    }

    private FilmParticleScope(boolean film)
    {
        this.host = film && MinecraftClient.getInstance().particleManager instanceof IsolatedParticleHost host ? host : null;

        if (this.host != null)
        {
            this.host.bbs$moveFilmDepth(1);
        }
    }

    @Override
    public void close()
    {
        if (this.host != null)
        {
            this.host.bbs$moveFilmDepth(-1);
        }
    }
}
