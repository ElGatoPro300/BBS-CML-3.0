package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.render.MultiBufferSource;

import net.minecraft.world.entity.Entity;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the entity a mob form is made of with the renderer of the game, in the space of the form. */
public final class MobDispatch
{
    private MobDispatch()
    {}

    /**
     * The entity is drawn through the preview helper, which does not add the shadow of the game: it does not belong to
     * a mob drawn for a form, and the film draws the shadow of its replays itself.
     */
    public static void draw(Entity entity, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        EntityPreviewRenderHelper.renderEntityTo(entity, stack, tickDelta, light, consumers);
    }
}
