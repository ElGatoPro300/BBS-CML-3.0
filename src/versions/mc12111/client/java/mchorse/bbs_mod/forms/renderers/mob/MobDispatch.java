package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the entity a mob form is made of with the renderer of the game, in the space of the form. */
public final class MobDispatch
{
    /** A height with no block in it, so the rail search of a cart finds nothing. */
    private static final double VOID_Y = -100000D;

    private MobDispatch()
    {}

    /**
     * The entity is drawn through the preview helper, which does not add the shadow of the game: it does not belong to
     * a mob drawn for a form, and the film draws the shadow of its replays itself.
     */
    public static void draw(Entity entity, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        boolean cart = entity instanceof AbstractMinecart;
        double[] kept = cart ? new double[] {entity.getX(), entity.getY(), entity.getZ(), entity.xOld, entity.yOld, entity.zOld} : null;

        /*
         * The renderer of a minecart turns it along the rail it finds under the entity, at the place it lerps from the last frame to this
         * one, and the entity of a form is put at the place of the replay but not ticked, so that lerp runs from the origin and the cart is
         * turned by whatever rail it passes over. It is drawn from a place with nothing under it, so it keeps the turn the form gives it.
         */
        if (cart)
        {
            entity.setPosRaw(kept[0], VOID_Y, kept[2]);
            entity.xOld = kept[0];
            entity.yOld = VOID_Y;
            entity.zOld = kept[2];
        }

        try
        {
            EntityPreviewRenderHelper.renderEntityTo(entity, stack, tickDelta, light, consumers);
        }
        finally
        {
            if (cart)
            {
                entity.setPosRaw(kept[0], kept[1], kept[2]);
                entity.xOld = kept[3];
                entity.yOld = kept[4];
                entity.zOld = kept[5];
            }
        }
    }
}
