package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/**
 * The end of a mob: the puff of smoke the game shows when it disappears after dying. It plays on
 * the client at the tick of the clip, over the middle of the body of the replay.
 */
public class MobDeathActionClip extends ActionClip
{
    private static final int PARTICLES = 20;
    private static final double WIDTH = 0.6D;

    @Override
    public boolean isClient()
    {
        return true;
    }

    @Override
    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {
        Level world = entity.getWorld();

        if (world == null || !world.isClientSide())
        {
            return;
        }

        RandomSource random = world.getRandom();
        double x = entity.getX();
        double y = entity.getY() + entity.getEyeHeight() * 0.5D;
        double z = entity.getZ();

        for (int i = 0; i < PARTICLES; i++)
        {
            double offsetX = (random.nextDouble() - 0.5D) * WIDTH;
            double offsetY = random.nextDouble() * 0.5D;
            double offsetZ = (random.nextDouble() - 0.5D) * WIDTH;

            world.addParticle(
                ParticleTypes.POOF,
                x + offsetX, y + offsetY, z + offsetZ,
                random.nextGaussian() * 0.02D, random.nextGaussian() * 0.02D, random.nextGaussian() * 0.02D
            );
        }
    }

    @Override
    protected Clip create()
    {
        return new MobDeathActionClip();
    }
}
