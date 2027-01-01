package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the entities of the game. */
public final class EntityDraws
{
    private EntityDraws()
    {}

    /** Where the stack is. */
    public static void draw(EntityRenderDispatcher dispatcher, Entity entity, float yaw, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        EntityPreviewRenderHelper.renderEntity(entity, stack, tickDelta, light);
    }

    /** What its renderer alone draws: no shadow, fire nor hitbox. */
    public static void alone(Entity entity, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        EntityPreviewRenderHelper.renderEntityTo(entity, stack, tickDelta, light, consumers);
    }

    /** @return the texture its renderer gives for it, or {@code null} */
    @SuppressWarnings("unchecked")
    public static Identifier texture(Entity entity)
    {
        if (!(entity instanceof LivingEntity living) || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?, ?> renderer))
        {
            return null;
        }

        LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?> typed = (LivingEntityRenderer<LivingEntity, LivingEntityRenderState, ?>) renderer;

        return typed.getTextureLocation(typed.createRenderState(living, 0F));
    }

    /** Poses the model of an entity as its draw would. {@code null} for the ones whose renderer has no model to pose. */
    @SuppressWarnings("unchecked")
    public static EntityModel<?> pose(LivingEntity entity, float tickDelta)
    {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?, ?> renderer))
        {
            return null;
        }

        /* The state of the game holds the limb, the age and the yaws that the model reads: it is filled the way a draw would */
        LivingEntityRenderState state = ((EntityRenderer<LivingEntity, LivingEntityRenderState>) renderer).createRenderState(entity, tickDelta);
        EntityModel<LivingEntityRenderState> model = (EntityModel<LivingEntityRenderState>) renderer.getModel();

        model.setupAnim(state);

        return model;
    }
}
