package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;

public class FirstPersonFilmController extends WorldFilmController
{
    public FirstPersonFilmController(Film film)
    {
        super(film);
    }

    @Override
    protected void renderEntity(AbstractLevelRenderContext context, Replay replay, IEntity entity)
    {
        if (replay.fp.get())
        {
            /* The player is this replay: from the outside the game shows the player, from its eyes the ropes are drawn here */
            if (replay.pov.ropes.get() && Minecraft.getInstance().options.getCameraType().isFirstPerson() && !BBSRendering.isIrisShadowPass())
            {
                this.renderFirstPersonRopes(context, replay, entity);
            }

            return;
        }

        super.renderEntity(context, replay, entity);
    }
}
