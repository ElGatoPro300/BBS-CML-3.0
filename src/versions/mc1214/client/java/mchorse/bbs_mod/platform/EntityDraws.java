package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the entities of the game. */
public final class EntityDraws
{
    private EntityDraws()
    {}

    /** Where the stack is. The yaw is the one the game gives to the renderers, in the versions that give it apart from the entity. */
    public static void draw(EntityRenderDispatcher dispatcher, Entity entity, float yaw, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        dispatcher.render(entity, 0D, 0D, 0D, tickDelta, stack, consumers, light);
    }

    /** What its renderer alone draws: no shadow, fire nor hitbox. */
    public static void alone(Entity entity, float tickDelta, PoseStack stack, MultiBufferSource consumers, int light)
    {
        EntityRenderer<Entity, EntityRenderState> renderer = renderer(entity);

        renderer.render(renderer.createRenderState(entity, tickDelta), stack, consumers, light);
    }

    /** The round shadow of an entity, where the stack is. */
    public static void shadow(PoseStack matrices, MultiBufferSource consumers, Entity entity, float opacity, float tickDelta, float radius)
    {
        EntityRenderState state = new EntityRenderState();

        state.x = Mth.lerp(tickDelta, entity.xOld, entity.getX());
        state.y = Mth.lerp(tickDelta, entity.yOld, entity.getY());
        state.z = Mth.lerp(tickDelta, entity.zOld, entity.getZ());

        EntityRendererDispatcherInvoker.bbs$renderShadow(matrices, consumers, state, opacity, tickDelta, entity.level(), radius);
    }

    /** @return the texture its renderer gives for it, or {@code null} */
    @SuppressWarnings("unchecked")
    public static ResourceLocation texture(Entity entity)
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

    @SuppressWarnings("unchecked")
    private static EntityRenderer<Entity, EntityRenderState> renderer(Entity entity)
    {
        return (EntityRenderer<Entity, EntityRenderState>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
    }
}
