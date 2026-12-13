package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.mixin.client.CreeperAnimationAccessor;
import mchorse.bbs_mod.mixin.client.EntityWaterAccessor;
import mchorse.bbs_mod.mixin.client.SheepAnimationAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.AxolotlEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.TurtleEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Evaluates visual action channels at the current frame, without running world actions. */
public final class MobAnimationRenderScope implements AutoCloseable
{
    private final List<Runnable> restore = new ArrayList<>();

    public static boolean supports(Entity entity, String property)
    {
        return switch (property)
        {
            case "mob_animation_enabled", "mob_walk_position", "mob_walk_strength" -> entity instanceof LivingEntity;
            case "mob_attack_progress" -> entity instanceof LivingEntity && !(entity instanceof PlayerAnimationEntity)
                && MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?> renderer
                && renderer.getModel() instanceof BipedEntityModel;
            case "mob_on_fire", "mob_frozen", "mob_sneaking" -> true;
            case "mob_hurt", "mob_death_time", "mob_swimming" -> entity instanceof LivingEntity;
            case "mob_charged" -> entity instanceof CreeperEntity;
            case "mob_aggressive" -> entity instanceof MobEntity;
            case "mob_baby" -> entity instanceof PassiveEntity || entity instanceof ZombieEntity;
            case "mob_sitting" -> entity instanceof TameableEntity;
            case "mob_sheared", "mob_eating_progress" -> entity instanceof SheepEntity;
            case "mob_swelling" -> entity instanceof CreeperEntity;
            case "mob_in_water" -> entity instanceof WaterCreatureEntity || entity instanceof AxolotlEntity || entity instanceof TurtleEntity;
            default -> false;
        };
    }

    public MobAnimationRenderScope(Entity entity, MobForm form)
    {
        this(entity, form, 1F);
    }

    public MobAnimationRenderScope(Entity entity, MobForm form, float transition)
    {
        this(entity, MobAnimationValues.of(form), transition);
    }

    public MobAnimationRenderScope(Entity entity, MobAnimationValues values, float transition)
    {
        /*
         * The game draws a yellow plate from the rider to the seat it sits on (F3 + B), measured in the world and drawn in the
         * frame of the form, which is turned by the film: it would land far from the mob. With the rider on its seat the plate
         * is at its feet.
         */
        Entity vehicle = entity.getVehicle();

        if (vehicle != null)
        {
            Vec3d own = entity.getPos();

            this.restore.add(() -> entity.setPosition(own));
            entity.setPosition(vehicle.getX(), vehicle.getY() + vehicle.getMountedHeightOffset() + entity.getHeightOffset(), vehicle.getZ());
        }

        /* Always-active visual states and non-empty equipment overrides */
        MobVisualStateApplier.apply(entity, values.visual(), this.restore);

        /* Where the mob is does not wait for the manual animation: a fish is drawn in the water unless the form says it is out of it */
        if (supports(entity, "mob_in_water"))
        {
            EntityWaterAccessor water = (EntityWaterAccessor) entity;
            boolean touching = water.bbs$isTouchingWater();

            this.restore.add(() -> water.bbs$setTouchingWater(touching));
            water.bbs$setTouchingWater(values.inWater());
        }

        if (!values.animationEnabled() || !(entity instanceof LivingEntity living))
        {
            return;
        }

        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) living.limbAnimator;
        float speed = limbs.getSpeed();
        float previous = limbs.getPrevSpeed();
        float position = limbs.getPos();
        float attack = living.handSwingProgress;
        float lastAttack = living.lastHandSwingProgress;
        this.restore.add(() ->
        {
            limbs.setSpeed(speed);
            limbs.setPrevSpeed(previous);
            limbs.setPos(position);
            living.handSwingProgress = attack;
            living.lastHandSwingProgress = lastAttack;
        });
        limbs.setSpeed(values.walkStrength());
        limbs.setPrevSpeed(values.walkStrength());
        limbs.setPos(values.walkPosition() + values.walkStrength() * (1F - transition));
        living.handSwingProgress = values.attackProgress();
        living.lastHandSwingProgress = values.attackProgress();

        if (entity instanceof PassiveEntity passive)
        {
            int age = passive.getBreedingAge();
            this.restore.add(() -> passive.setBreedingAge(age));
            passive.setBaby(values.baby());
        }
        else if (entity instanceof ZombieEntity zombie)
        {
            boolean baby = zombie.isBaby();
            this.restore.add(() -> zombie.setBaby(baby));
            zombie.setBaby(values.baby());
        }

        if (entity instanceof TameableEntity tameable)
        {
            boolean sitting = tameable.isInSittingPose();
            this.restore.add(() -> tameable.setInSittingPose(sitting));
            tameable.setInSittingPose(values.sitting());
        }

        if (entity instanceof SheepEntity sheep)
        {
            boolean sheared = sheep.isSheared();
            SheepAnimationAccessor animation = (SheepAnimationAccessor) sheep;
            int timer = animation.bbs$getEatingTimer();
            this.restore.add(() ->
            {
                sheep.setSheared(sheared);
                animation.bbs$setEatingTimer(timer);
            });
            sheep.setSheared(values.sheared());
            float progress = values.eatingProgress();
            animation.bbs$setEatingTimer(progress <= 0F || progress >= 1F ? 0 : Math.round(40F * (1F - progress)));
        }

        if (entity instanceof CreeperEntity creeper)
        {
            CreeperAnimationAccessor animation = (CreeperAnimationAccessor) creeper;
            int last = animation.bbs$getLastFuseTime();
            int current = animation.bbs$getCurrentFuseTime();
            this.restore.add(() ->
            {
                animation.bbs$setLastFuseTime(last);
                animation.bbs$setCurrentFuseTime(current);
            });
            int time = Math.round(values.swelling() * Math.max(1, animation.bbs$getFuseTime() - 2));
            animation.bbs$setLastFuseTime(time);
            animation.bbs$setCurrentFuseTime(time);
        }
    }

    @Override
    public void close()
    {
        for (int i = this.restore.size() - 1; i >= 0; i--)
        {
            this.restore.get(i).run();
        }

        this.restore.clear();
    }
}
