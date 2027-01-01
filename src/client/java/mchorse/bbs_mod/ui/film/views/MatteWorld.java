package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * What stays of the world in a picture with no background. What is of the film is never hidden.
 *
 * @param terrain     the blocks, with the block entities of the game
 * @param entities    mobs, items, vehicles and any other entity that is not a player
 * @param modelBlocks the model blocks that don't ask to be seen over a chroma sky, which always stay
 */
public record MatteWorld(boolean terrain, boolean entities, boolean players, boolean particles, boolean modelBlocks)
{
    public static MatteWorld of(ValueVideoSettings settings)
    {
        return new MatteWorld(settings.transparentTerrain.get(), settings.transparentEntities.get(), settings.transparentPlayers.get(),
            settings.transparentParticles.get(), settings.transparentModelBlocks.get());
    }

    /** @return {@code null} when the picture that is being drawn now has its background */
    public static MatteWorld current()
    {
        MatteBackdrop backdrop = BBSModClient.getVideoRecorder() == null ? null : BBSModClient.getVideoRecorder().getMatte().getBackdrop();

        return backdrop == null ? null : backdrop.world();
    }

    public boolean hides(Entity entity)
    {
        return !(entity instanceof Player ? this.players : this.entities) && !BBSModClient.getFilms().getWorldEntities().contains(entity);
    }

    public boolean hides(ModelBlockEntity block)
    {
        return !this.modelBlocks && !block.getProperties().isChromaSky();
    }

    /** The rain and the snow go with the particles, unless a curve of the film sets the weather. */
    public boolean hidesWeather()
    {
        return !this.particles && BBSRendering.getWeather() == null;
    }

    /** Whether a particle is left out of the picture that is being drawn now. The isolated ones are drawn by their form, which is already hidden when it has to be. */
    public static boolean hidesNow(ManagedVanillaParticle particle)
    {
        MatteWorld world = VanillaParticleScope.active() ? null : current();

        return world != null && world.hides(particle);
    }

    /** The particles of a form go with who has the form. */
    public boolean hides(ManagedVanillaParticle particle)
    {
        VanillaParticleEmitter emitter = particle.bbs$getEmitter();

        if (emitter == null)
        {
            return !this.particles && !particle.bbs$isOfFilm();
        }

        if (emitter.getModelBlock() != null)
        {
            return this.hides(emitter.getModelBlock());
        }

        return emitter.getEntity() != null && this.hides(emitter.getEntity());
    }
}
