package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.film.capture.CartDebugLog;
import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;

/** Draws the entity a mob form is made of with the renderer of the game, in the space of the form. */
public final class MobDispatch
{
    /** A height with no block in it, so the rail search of a cart finds nothing. */
    private static final double VOID_Y = -100000D;

    private MobDispatch()
    {}

    /**
     * The game would add its own shadow, which does not belong to a mob drawn for a form: that entity is not ticked by
     * the world, so the shadow is placed between the origin of the world and the mob, and flickers. The film draws the
     * shadow of its replays itself.
     */
    public static void draw(Entity entity, float tickDelta, MatrixStack stack, VertexConsumerProvider consumers, int light)
    {
        EntityRenderDispatcher dispatcher = MinecraftClient.getInstance().getEntityRenderDispatcher();
        boolean shadows = ((EntityRendererDispatcherInvoker) dispatcher).bbs$getRenderShadows();
        boolean cart = entity instanceof AbstractMinecartEntity;
        double[] kept = cart ? new double[] {entity.getX(), entity.getY(), entity.getZ(), entity.lastRenderX, entity.lastRenderY, entity.lastRenderZ} : null;

        /*
         * The renderer of a minecart turns it along the rail it finds under the entity, at the place it lerps from the last frame to this
         * one, and the entity of a form is put at the place of the replay but not ticked, so that lerp runs from the origin and the cart is
         * turned by whatever rail it passes over. It is drawn from a place with nothing under it, so it keeps the turn the form gives it.
         */
        if (cart)
        {
            entity.setPos(kept[0], VOID_Y, kept[2]);
            entity.lastRenderX = kept[0];
            entity.lastRenderY = VOID_Y;
            entity.lastRenderZ = kept[2];
        }

        dispatcher.setRenderShadows(false);

        try
        {
            if (cart)
            {
                CartDebugLog.frame((AbstractMinecartEntity) entity, tickDelta);
            }

            dispatcher.render(entity, 0D, 0D, 0D, 0F, tickDelta, stack, consumers, light);
        }
        finally
        {
            dispatcher.setRenderShadows(shadows);

            if (cart)
            {
                entity.setPos(kept[0], kept[1], kept[2]);
                entity.lastRenderX = kept[3];
                entity.lastRenderY = kept[4];
                entity.lastRenderZ = kept[5];
            }
        }
    }
}
