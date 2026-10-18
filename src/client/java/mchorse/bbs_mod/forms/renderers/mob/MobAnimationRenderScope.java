package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.mixin.client.CreeperAnimationAccessor;
import mchorse.bbs_mod.mixin.client.SheepAnimationAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.component.SwingAnimation;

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
                && Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?, ?> renderer
                && renderer.getModel() instanceof HumanoidModel;
            case "mob_baby" -> entity instanceof AgeableMob || entity instanceof Zombie;
            case "mob_sitting" -> entity instanceof TamableAnimal;
            case "mob_sheared", "mob_eating_progress" -> entity instanceof Sheep;
            case "mob_swelling" -> entity instanceof Creeper;
            default -> false;
        };
    }

    public MobAnimationRenderScope(Entity entity, MobForm form)
    {
        this(entity, form, 1F);
    }

    public MobAnimationRenderScope(Entity entity, MobForm form, float transition)
    {
        if (!form.mobAnimationEnabled.get() || !(entity instanceof LivingEntity living))
        {
            return;
        }

        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) living.walkAnimation;
        float speed = limbs.getSpeed();
        float previous = limbs.getPrevSpeed();
        float position = limbs.getPos();
        float attack = living.swingState.animation;
        float lastAttack = living.swingState.oldAnimation;
        LivingEntity.SwingDescription swingDesc = living.swingState.currentSwing;
        this.restore.add(() ->
        {
            limbs.setSpeed(speed);
            limbs.setPrevSpeed(previous);
            limbs.setPos(position);
            living.swingState.animation = attack;
            living.swingState.oldAnimation = lastAttack;
            living.swingState.currentSwing = swingDesc;
        });
        limbs.setSpeed(form.mobWalkStrength.get());
        limbs.setPrevSpeed(form.mobWalkStrength.get());
        limbs.setPos(form.mobWalkPosition.get() + form.mobWalkStrength.get() * (1F - transition));
        float mobAttack = form.mobAttackProgress.get();
        living.swingState.animation = mobAttack;
        living.swingState.oldAnimation = mobAttack;

        if (mobAttack > 0F && living.swingState.currentSwing == null)
        {
            living.swingState.currentSwing = new LivingEntity.SwingDescription(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, 6);
        }

        if (entity instanceof AgeableMob passive)
        {
            int age = passive.getAge();
            this.restore.add(() -> passive.setAge(age));
            passive.setBaby(form.mobBaby.get());
        }
        else if (entity instanceof Zombie zombie)
        {
            boolean baby = zombie.isBaby();
            this.restore.add(() -> zombie.setBaby(baby));
            zombie.setBaby(form.mobBaby.get());
        }

        if (entity instanceof TamableAnimal tameable)
        {
            boolean sitting = tameable.isInSittingPose();
            this.restore.add(() -> tameable.setInSittingPose(sitting));
            tameable.setInSittingPose(form.mobSitting.get());
        }

        if (entity instanceof Sheep sheep)
        {
            boolean sheared = sheep.isSheared();
            SheepAnimationAccessor animation = (SheepAnimationAccessor) sheep;
            int timer = animation.bbs$getEatingTimer();
            this.restore.add(() ->
            {
                sheep.setSheared(sheared);
                animation.bbs$setEatingTimer(timer);
            });
            sheep.setSheared(form.mobSheared.get());
            float progress = form.mobEatingProgress.get();
            animation.bbs$setEatingTimer(progress <= 0F || progress >= 1F ? 0 : Math.round(40F * (1F - progress)));
        }

        if (entity instanceof Creeper creeper)
        {
            CreeperAnimationAccessor animation = (CreeperAnimationAccessor) creeper;
            int last = animation.bbs$getLastFuseTime();
            int current = animation.bbs$getCurrentFuseTime();
            this.restore.add(() ->
            {
                animation.bbs$setLastFuseTime(last);
                animation.bbs$setCurrentFuseTime(current);
            });
            int time = Math.round(form.mobSwelling.get() * Math.max(1, animation.bbs$getFuseTime() - 2));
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
