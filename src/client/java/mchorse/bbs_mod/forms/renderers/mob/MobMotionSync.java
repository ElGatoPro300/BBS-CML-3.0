package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Handles modifier pose evaluation, entity motion/tick synchronization, and per-limb tint/noshading grouping for mobs.
 */
public final class MobMotionSync
{
    private float prevYawHead;
    private float prevPitch;

    public static Pose posedByModifiers(MobForm form, Pose base, List<String> bones, float clientTick)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!ModifiersFeatures.isEnabled() || !frame.shouldApply(form))
        {
            return base;
        }

        Pose pose = base.copy();

        for (String bone : bones)
        {
            pose.get(bone);
        }

        if (pose.transforms.isEmpty())
        {
            return base;
        }

        if (frame.isExplicit())
        {
            ModifierPosePlayback.applyToPose(pose, form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers(), null);
        }
        else
        {
            ModifierPosePlayback.applyToPose(pose, form, ModifierKeyframeContext.FORM_DEFAULTS, null, clientTick, null, null);
        }

        return pose;
    }

    public static Set<String> noshadingBones(Pose... poses)
    {
        Set<String> bones = new HashSet<>();

        for (Pose pose : poses)
        {
            pose.transforms.forEach((bone, transform) ->
            {
                if (transform.noshadingOpacity)
                {
                    bones.add(bone);
                }
            });
        }

        return bones;
    }

    public static List<TintGroup> tintGroups(ColorPassPlan plan, Color base, Pose pose, Pose overlay)
    {
        Set<String> candidates = new LinkedHashSet<>();

        for (String limb : plan.alphaLimbs())
        {
            candidates.add(limb.startsWith(LimbTarget.LIMB_SEGMENT + "/") ? limb.substring(LimbTarget.LIMB_SEGMENT.length() + 1) : limb);
        }

        candidates.addAll(pose.transforms.keySet());
        candidates.addAll(overlay.transforms.keySet());

        Map<List<Float>, TintGroup> groups = new LinkedHashMap<>();

        for (String bone : candidates)
        {
            PoseTransform own = pose.transforms.get(bone);
            PoseTransform over = overlay.transforms.get(bone);
            Color a = own == null ? Color.white() : own.color;
            Color b = over == null ? Color.white() : over.color;
            float alpha = plan.alphaOfLimb(LimbTarget.boneId(bone), base.a * a.a * b.a);
            float red = base.r * a.r * b.r;
            float green = base.g * a.g * b.g;
            float blue = base.b * a.b * b.b;

            if (red == base.r && green == base.g && blue == base.b && alpha == base.a)
            {
                continue;
            }

            groups.computeIfAbsent(List.of(red, green, blue, alpha), (key) -> new TintGroup(new Color().set(red, green, blue, alpha), new HashSet<>())).bones().add(bone);
        }

        return new ArrayList<>(groups.values());
    }

    public static Predicate<String> narrow(Predicate<String> outer, Predicate<String> inner)
    {
        return outer == null ? inner : outer.and(inner);
    }

    public static Runnable syncHeldMotion(LivingEntity mob, IEntity target)
    {
        if (!(mob.walkAnimation instanceof LimbAnimatorAccessor own) || !(target.getLimbAnimator() instanceof LimbAnimatorAccessor source))
        {
            return null;
        }

        float pos = own.getPos();
        float speed = own.getSpeed();
        float prevSpeed = own.getPrevSpeed();
        int age = mob.tickCount;
        float headYaw = mob.yHeadRot;
        float prevHeadYaw = mob.yHeadRotO;
        float pitch = mob.getXRot();
        float prevPitch = mob.xRotO;

        mob.yHeadRot = target.getHeadYaw() - target.getBodyYaw();
        mob.yHeadRotO = target.getPrevHeadYaw() - target.getPrevBodyYaw();
        mob.setXRot(target.getPitch());
        mob.xRotO = target.getPrevPitch();
        own.setPos(source.getPos());
        own.setSpeed(source.getSpeed());
        own.setPrevSpeed(source.getPrevSpeed());
        mob.tickCount = target.getAge();

        return () ->
        {
            own.setPos(pos);
            own.setSpeed(speed);
            own.setPrevSpeed(prevSpeed);
            mob.tickCount = age;
            mob.yHeadRot = headYaw;
            mob.yHeadRotO = prevHeadYaw;
            mob.setXRot(pitch);
            mob.xRotO = prevPitch;
        };
    }

    public static Runnable applyMotion(LivingEntity mob, MobMotion motion)
    {
        int age = mob.tickCount;

        mob.tickCount = motion.age();

        if (!(mob.walkAnimation instanceof LimbAnimatorAccessor own))
        {
            return () -> mob.tickCount = age;
        }

        float pos = own.getPos();
        float speed = own.getSpeed();
        float prevSpeed = own.getPrevSpeed();

        own.setPos(motion.limbPos());
        own.setSpeed(motion.limbSpeed());
        own.setPrevSpeed(motion.limbPrevSpeed());

        return () ->
        {
            mob.tickCount = age;
            own.setPos(pos);
            own.setSpeed(speed);
            own.setPrevSpeed(prevSpeed);
        };
    }

    /** The entity of the replay that each mob is drawn for, to read the yaws it recorded for the line of sight of the hitbox view. */
    /* Weak values: the entity of the replay reaches the mob through its form, and a strong value would keep the mob (the key) alive */
    private static final Map<Entity, WeakReference<IEntity>> SOURCES = new WeakHashMap<>();

    /** Whether the mob is drawn in place of an entity of the world, such as a morphed player or an actor, which has a hitbox of its own. */
    public static boolean standsForWorldEntity(Entity mob)
    {
        WeakReference<IEntity> reference = SOURCES.get(mob);

        return reference != null && reference.get() instanceof MCEntity;
    }

    /** The recorded yaw and head yaw of the mob between the last two ticks, like the game does for an entity, or null. */
    public static float[] lookYaw(Entity mob, float tickDelta)
    {
        WeakReference<IEntity> reference = SOURCES.get(mob);
        IEntity source = reference == null ? null : reference.get();

        if (source == null)
        {
            return null;
        }

        return new float[] {
            Mth.rotLerp(tickDelta, source.getPrevYaw(), source.getYaw()),
            Mth.rotLerp(tickDelta, source.getPrevHeadYaw(), source.getHeadYaw())
        };
    }

    public void tickEntity(Entity mob, IEntity source)
    {
        SOURCES.put(mob, new WeakReference<>(source));
        mob.tick();
        mob.xRotO = this.prevPitch;
        mob.yRotO = 0F;

        if (mob instanceof LivingEntity livingEntity)
        {
            this.syncLivingAnimation(livingEntity, source);
        }

        mob.setYRot(0F);
        mob.setYHeadRot(source.getHeadYaw() - source.getBodyYaw());
        mob.setXRot(source.getPitch());
        mob.setYBodyRot(0F);
        mob.setPos(source.getX(), source.getY(), source.getZ());
        mob.setOnGround(source.isOnGround());
        mob.setShiftKeyDown(source.isSneaking());
        mob.setSprinting(source.isSprinting());
        net.minecraft.world.entity.Pose pose = source.getEntityPose();

        /* A rider, or a replay that sits alone, is drawn sitting */
        mob.setPose((source.isRiding() || source.isSitting()) && pose == net.minecraft.world.entity.Pose.STANDING ? net.minecraft.world.entity.Pose.SITTING : pose);

        if (mob instanceof LivingEntity living)
        {
            living.setItemSlot(EquipmentSlot.MAINHAND, source.getEquipmentStack(EquipmentSlot.MAINHAND));
            living.setItemSlot(EquipmentSlot.OFFHAND, source.getEquipmentStack(EquipmentSlot.OFFHAND));
            living.setItemSlot(EquipmentSlot.HEAD, source.getEquipmentStack(EquipmentSlot.HEAD));
            living.setItemSlot(EquipmentSlot.CHEST, source.getEquipmentStack(EquipmentSlot.CHEST));
            living.setItemSlot(EquipmentSlot.LEGS, source.getEquipmentStack(EquipmentSlot.LEGS));
            living.setItemSlot(EquipmentSlot.FEET, source.getEquipmentStack(EquipmentSlot.FEET));
            this.applyItemUse(living, source);
        }

        mob.tickCount = source.getAge();
        mob.noPhysics = true;

        this.prevYawHead = source.getHeadYaw() - source.getBodyYaw();
        this.prevPitch = source.getPitch();
    }

    /**
     * What the replay recorded of the use of an item (a bow being drawn, food being eaten, a shield raised): the mob draws the
     * item as it was used, and its model takes the arm pose of the game for it. Read from the same state the player tracks use.
     */
    private void applyItemUse(LivingEntity living, IEntity source)
    {
        PlayerAnimationState state = source.getPlayerAnimationState();
        LivingEntityItemAccessor accessor = (LivingEntityItemAccessor) living;
        boolean offHand = state.has(PlayerAnimationState.USING_OFFHAND);
        ItemStack stack = living.getItemInHand(offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);

        if (!state.has(PlayerAnimationState.USING_ITEM) || stack.isEmpty())
        {
            if (living.isUsingItem())
            {
                accessor.bbs$setLivingFlag(1, false);
                accessor.bbs$setLivingFlag(2, false);
                accessor.setActiveItemStack(ItemStack.EMPTY);
                accessor.setItemUseTimeLeft(0);
            }

            return;
        }

        accessor.setActiveItemStack(stack);
        accessor.bbs$setLivingFlag(1, true);
        accessor.bbs$setLivingFlag(2, offHand);
        accessor.setItemUseTimeLeft(Math.max(1, stack.getUseDuration(living) - state.useTicks()));
    }

    private void syncLivingAnimation(LivingEntity livingEntity, IEntity source)
    {
        livingEntity.yHeadRotO = this.prevYawHead;
        livingEntity.yBodyRotO = 0F;

        if (livingEntity.walkAnimation instanceof LimbAnimatorAccessor a && source.getLimbAnimator() instanceof LimbAnimatorAccessor b)
        {
            a.setPrevSpeed(b.getPrevSpeed());
            a.setSpeed(b.getSpeed());
            a.setPos(b.getPos());
        }

        /* The swing is copied rather than started again on the mob, which would trail the replay by a few ticks and
         * only advance on the mobs that tick their arm. The hand tells the biped models which arm it is */
        float prevSwing = source.getHandSwingProgress(0F);
        float swing = source.getHandSwingProgress(1F);

        livingEntity.swingState.oldAnimation = prevSwing;
        livingEntity.swingState.animation = swing;

        if ((prevSwing > 0F || swing > 0F) && livingEntity.swingState.currentSwing == null)
        {
            livingEntity.swingState.currentSwing = new LivingEntity.SwingDescription(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, 6);
        }
    }

    public record TintGroup(Color color, Set<String> bones)
    {}
}
