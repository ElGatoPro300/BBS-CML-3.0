package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.client.EntityShadowInvoker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.player.PlayerEntity;

/** The sizes the game gives a mob, for the settings of the form and the replay that show it. */
public final class MobSizes
{
    private MobSizes()
    {}

    /** Gives the custom hitbox of the form the size and eye height of the entity, without turning it on. */
    public static void fitHitbox(MobForm form, Entity entity)
    {
        EntityDimensions dimensions = entity.getDimensions(EntityPose.STANDING);

        if (dimensions.height() <= 0F)
        {
            return;
        }

        /* Only players crouch */
        float sneak = entity instanceof PlayerEntity ? entity.getDimensions(EntityPose.CROUCHING).height() / dimensions.height() : 1F;

        form.hitboxWidth.set(dimensions.width());
        form.hitboxHeight.set(dimensions.height());
        form.hitboxSneakMultiplier.set(sneak);
        form.hitboxEyeHeight.set(dimensions.eyeHeight() / dimensions.height());
    }

    /** The radius of the shadow the game draws under the entity. */
    @SuppressWarnings("unchecked")
    public static float shadowRadius(Entity entity)
    {
        /* The slimes (and magma cubes) only size their shadow while they are drawn */
        if (entity instanceof SlimeEntity slime)
        {
            return 0.25F * slime.getSize();
        }

        /* The radius is read from the state the renderer fills for the entity, as the game does */
        EntityRenderer<Entity, EntityRenderState> renderer = (EntityRenderer<Entity, EntityRenderState>) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity);

        return ((EntityShadowInvoker) renderer).bbs$getShadowRadius(renderer.getAndUpdateRenderState(entity, 0F));
    }
}
