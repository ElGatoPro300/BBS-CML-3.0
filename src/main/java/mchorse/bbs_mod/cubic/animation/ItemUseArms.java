package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.animation.ItemUsePoses.ArmRotations;
import mchorse.bbs_mod.cubic.animation.ItemUsePoses.Kind;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;

/**
 * Reads what an entity is using or holding and poses the arms of a procedural
 * model with {@link ItemUsePoses}. Called after the walk pose and before the
 * swing, so keyframed poses that the form applies later still layer on top.
 */
public final class ItemUseArms
{
    /** Pull time of a crossbow when the entity is not a real one to ask. */
    private static final float DEFAULT_PULL_TICKS = 25F;

    private ItemUseArms()
    {}

    /** @return whether an item pose was applied */
    public static boolean apply(IEntity target, ModelGroup left, ModelGroup right, float pitch, float yaw, float transition)
    {
        if (left == null || right == null)
        {
            return false;
        }

        PlayerAnimationState state = target.getPlayerAnimationState();

        /* Riding, flying and swimming have their own poses. */
        if (state.has(PlayerAnimationState.RIDING) || state.isSwimming() || target.isFallFlying() || target.isUsingRiptide())
        {
            return false;
        }

        ItemStack main = target.getEquipmentStack(EquipmentSlot.MAINHAND);
        ItemStack offhand = target.getEquipmentStack(EquipmentSlot.OFFHAND);
        ArmRotations leftArm = new ModelArm(left);
        ArmRotations rightArm = new ModelArm(right);
        float age = target.getAge() + transition;

        if (state.has(PlayerAnimationState.USING_ITEM))
        {
            boolean rightHand = !state.has(PlayerAnimationState.USING_OFFHAND);
            ItemStack active = rightHand ? main : offhand;
            Kind kind = active.isEmpty() ? null : usingKind(PlayerAnimationAdapter.getUseAction(target));

            if (kind == null)
            {
                return false;
            }

            ItemUsePoses.apply(kind, leftArm, rightArm, rightHand, pitch, yaw, age, pull(target, active, state, transition), target.isSneaking());

            return true;
        }

        /* A charged crossbow is held up only while idle, so the walk and the swing stay as they are. */
        if (target.getHandSwingProgress(transition) > 0F)
        {
            return false;
        }

        boolean rightHeld = isChargedCrossbow(main);

        if (rightHeld || isChargedCrossbow(offhand))
        {
            ItemUsePoses.apply(Kind.CROSSBOW_HOLD, leftArm, rightArm, rightHeld, pitch, yaw, age, 0F, false);

            return true;
        }

        return false;
    }

    private static Kind usingKind(UseAction action)
    {
        return switch (action)
        {
            case BOW -> Kind.BOW;
            case CROSSBOW -> Kind.CROSSBOW_CHARGE;
            case SPEAR -> Kind.SPEAR;
            case SPYGLASS -> Kind.SPYGLASS;
            default -> null;
        };
    }

    private static boolean isChargedCrossbow(ItemStack stack)
    {
        return stack.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(stack);
    }

    private static float pull(IEntity target, ItemStack stack, PlayerAnimationState state, float transition)
    {
        float pullTime = DEFAULT_PULL_TICKS;

        if (target instanceof MCEntity mc && mc.getMcEntity() instanceof LivingEntity living)
        {
            pullTime = Math.max(1F, CrossbowItem.getPullTime(stack, living));
        }

        return MathHelper.clamp((state.useTicks() + transition) / pullTime, 0F, 1F);
    }

    /** Model arms keep degrees on the transform of the group. */
    private static final class ModelArm implements ArmRotations
    {
        private final ModelGroup group;

        private ModelArm(ModelGroup group)
        {
            this.group = group;
        }

        @Override
        public void set(float xDeg, float yDeg, float zDeg)
        {
            this.group.current.rotate.x = xDeg;
            this.group.current.rotate.y = yDeg;
            this.group.current.rotate.z += zDeg;
        }

        @Override
        public void lock(float xDeg, float yDeg, float zDeg)
        {
            this.group.current.rotate.set(xDeg, yDeg, zDeg);
        }
    }
}
