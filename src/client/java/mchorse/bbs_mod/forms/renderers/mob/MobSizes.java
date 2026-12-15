package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.client.EntityShadowInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.player.Player;

/** The sizes the game gives a mob, for the settings of the form and the replay that show it. */
public final class MobSizes
{
    private MobSizes()
    {}

    /** Gives the custom hitbox of the form the size and eye height of the entity, without turning it on. */
    public static void fitHitbox(MobForm form, Entity entity)
    {
        EntityDimensions dimensions = entity.getDimensions(Pose.STANDING);

        if (dimensions.height() <= 0F)
        {
            return;
        }

        /* Only players crouch */
        float sneak = entity instanceof Player ? entity.getDimensions(Pose.CROUCHING).height() / dimensions.height() : 1F;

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
        if (entity instanceof Slime slime)
        {
            return 0.25F * slime.getSize();
        }

        /* The radius is read from the state the renderer fills for the entity, as the game does */
        EntityRenderer<Entity, EntityRenderState> renderer = (EntityRenderer<Entity, EntityRenderState>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);

        return ((EntityShadowInvoker) renderer).bbs$getShadowRadius(renderer.createRenderState(entity, 0F));
    }
}
