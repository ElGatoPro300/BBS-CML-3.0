package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;

/** Draws the entity a mob form is made of with the renderer of the game, in the space of the form. */
public final class MobDispatch
{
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

        dispatcher.setRenderShadows(false);

        try
        {
            dispatcher.render(entity, 0D, 0D, 0D, 0F, tickDelta, stack, consumers, light);
        }
        finally
        {
            dispatcher.setRenderShadows(shadows);
        }
    }
}
