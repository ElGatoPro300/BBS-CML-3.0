package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;

public class FirstPersonFilmController extends WorldFilmController
{
    public FirstPersonFilmController(Film film)
    {
        super(film);
    }

    @Override
    protected void renderEntity(WorldRenderContext context, Replay replay, IEntity entity)
    {
        if (replay.fp.get())
        {
            /* The player is this replay: from the outside the game shows the player, from its eyes the ropes are drawn here */
            if (replay.pov.ropes.get() && MinecraftClient.getInstance().options.getPerspective().isFirstPerson() && !BBSRendering.isIrisShadowPass())
            {
                this.renderFirstPersonRopes(context, replay, entity);
            }

            return;
        }

        super.renderEntity(context, replay, entity);
    }
}
