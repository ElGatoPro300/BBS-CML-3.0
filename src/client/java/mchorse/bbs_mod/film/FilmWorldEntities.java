package mchorse.bbs_mod.film;

import mchorse.bbs_mod.actions.RecordedWorldItem;
import mchorse.bbs_mod.entity.ActorEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Tells the entities that a film put in the world, or that play one of its replays, from the ones that live there. */
public final class FilmWorldEntities
{
    private final Films films;
    /** The ones that an action of a film made. The server says it: nothing else tells an item that a replay dropped from any other. */
    private final Set<Integer> born = new HashSet<>();

    FilmWorldEntities(Films films)
    {
        this.films = films;
    }

    /** The entity may not be here yet. */
    public void add(int entityId)
    {
        this.born.add(entityId);
    }

    void clear()
    {
        this.born.clear();
    }

    public boolean contains(Entity entity)
    {
        if (entity instanceof ActorEntity || this.born.contains(entity.getId()) || entity instanceof RecordedWorldItem item && item.bbs$isRecorded())
        {
            return true;
        }

        for (BaseFilmController controller : this.films.getControllers())
        {
            if (this.plays(controller, entity))
            {
                return true;
            }
        }

        if (this.plays(Films.getActiveEditor(), entity))
        {
            return true;
        }

        return entity instanceof Projectile projectile && projectile.getOwner() != null && projectile.getOwner() != entity && this.contains(projectile.getOwner());
    }

    private boolean plays(BaseFilmController controller, Entity entity)
    {
        Map<String, Integer> actors = controller == null ? null : controller.getActors();

        return actors != null && actors.containsValue(entity.getId());
    }
}
