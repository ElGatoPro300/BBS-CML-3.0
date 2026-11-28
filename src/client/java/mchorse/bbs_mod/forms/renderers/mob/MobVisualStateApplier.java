package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.client.CatCollarInvoker;
import mchorse.bbs_mod.mixin.client.CreeperAnimationAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityLeaningAccessor;
import mchorse.bbs_mod.mixin.client.WolfCollarInvoker;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/**
 * Applies always-active visual states (fire, freeze, hurt flash, sneaking, swimming,
 * charged creeper, wool/collar/shulker dye color) and non-empty equipment overrides
 * onto a mob entity within a scoped render pass, restoring prior state on exit.
 */
public final class MobVisualStateApplier
{
    public record Snapshot(
        boolean onFire,
        float frozen,
        boolean hurt,
        boolean sneaking,
        float swimming,
        boolean charged,
        int dyeColor,
        ItemStack mainHand,
        ItemStack offHand,
        ItemStack head,
        ItemStack chest,
        ItemStack legs,
        ItemStack feet
    )
    {
        public static Snapshot of(MobForm form)
        {
            return new Snapshot(
                form.mobOnFire.get(),
                form.mobFrozen.get(),
                form.mobHurt.get(),
                form.mobSneaking.get(),
                form.mobSwimming.get(),
                form.mobCharged.get(),
                form.mobDyeColor.get(),
                copyStack(form.mainHand.get()),
                copyStack(form.offHand.get()),
                copyStack(form.armorHead.get()),
                copyStack(form.armorChest.get()),
                copyStack(form.armorLegs.get()),
                copyStack(form.armorFeet.get())
            );
        }

        private static ItemStack copyStack(ItemStack stack)
        {
            return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        }
    }

    public static void apply(Entity entity, Snapshot state, List<Runnable> restore)
    {
        if (entity == null || state == null)
        {
            return;
        }

        if (state.onFire())
        {
            boolean prevFire = entity.isOnFire();

            restore.add(() -> entity.setSharedFlagOnFire(prevFire));
            entity.setSharedFlagOnFire(true);
        }

        float frozen = MathUtils.clamp(state.frozen(), 0F, 1F);

        if (frozen > 0F)
        {
            int prevFrozen = entity.getTicksFrozen();

            restore.add(() -> entity.setTicksFrozen(prevFrozen));
            entity.setTicksFrozen(Math.round(frozen * entity.getTicksRequiredToFreeze()));
        }

        if (state.sneaking())
        {
            boolean prevSneak = entity.isShiftKeyDown();
            Pose prevPose = entity.getPose();

            restore.add(() ->
            {
                entity.setShiftKeyDown(prevSneak);
                entity.setPose(prevPose);
            });
            entity.setShiftKeyDown(true);
            entity.setPose(Pose.CROUCHING);
        }

        if (entity instanceof LivingEntity living)
        {
            applyLiving(living, state, restore);
        }

        if (state.charged() && entity instanceof Creeper creeper)
        {
            EntityDataAccessor<Boolean> key = CreeperAnimationAccessor.bbs$getCharged();
            boolean prevCharged = creeper.getEntityData().get(key);

            restore.add(() -> creeper.getEntityData().set(key, prevCharged));
            creeper.getEntityData().set(key, true);
        }

        if (state.dyeColor() >= 0 && state.dyeColor() <= 15)
        {
            applyDyeColor(entity, DyeColor.byId(state.dyeColor()), restore);
        }
    }

    private static void applyLiving(LivingEntity living, Snapshot state, List<Runnable> restore)
    {
        if (state.hurt())
        {
            int prevHurt = living.hurtTime;

            restore.add(() -> living.hurtTime = prevHurt);
            living.hurtTime = 10;
        }

        float swim = MathUtils.clamp(state.swimming(), 0F, 1F);

        if (swim > 0F)
        {
            LivingEntityLeaningAccessor leaning = (LivingEntityLeaningAccessor) living;
            float prevLean = leaning.bbs$getLeaningPitch();
            float prevLastLean = leaning.bbs$getLastLeaningPitch();
            Pose prevPose = living.getPose();

            restore.add(() ->
            {
                leaning.bbs$setLeaningPitch(prevLean);
                leaning.bbs$setLastLeaningPitch(prevLastLean);
                living.setPose(prevPose);
            });
            leaning.bbs$setLeaningPitch(swim);
            leaning.bbs$setLastLeaningPitch(swim);

            if (swim >= 0.5F)
            {
                living.setPose(Pose.SWIMMING);
            }
        }

        applySlot(living, EquipmentSlot.MAINHAND, state.mainHand(), restore);
        applySlot(living, EquipmentSlot.OFFHAND, state.offHand(), restore);
        applySlot(living, EquipmentSlot.HEAD, state.head(), restore);
        applySlot(living, EquipmentSlot.CHEST, state.chest(), restore);
        applySlot(living, EquipmentSlot.LEGS, state.legs(), restore);
        applySlot(living, EquipmentSlot.FEET, state.feet(), restore);
    }

    private static void applySlot(LivingEntity living, EquipmentSlot slot, ItemStack stack, List<Runnable> restore)
    {
        if (stack == null || stack.isEmpty())
        {
            return;
        }

        ItemStack previous = living.getItemBySlot(slot).copy();

        restore.add(() -> living.setItemSlot(slot, previous));
        living.setItemSlot(slot, stack.copy());
    }

    private static void applyDyeColor(Entity entity, DyeColor dye, List<Runnable> restore)
    {
        if (entity instanceof Sheep sheep)
        {
            DyeColor prev = sheep.getColor();

            restore.add(() -> sheep.setColor(prev));
            sheep.setColor(dye);
        }
        else if (entity instanceof Wolf wolf)
        {
            DyeColor prev = wolf.getCollarColor();

            restore.add(() -> ((WolfCollarInvoker) wolf).bbs$setCollarColor(prev));
            ((WolfCollarInvoker) wolf).bbs$setCollarColor(dye);
        }
        else if (entity instanceof Cat cat)
        {
            DyeColor prev = cat.getCollarColor();

            restore.add(() -> ((CatCollarInvoker) cat).bbs$setCollarColor(prev));
            ((CatCollarInvoker) cat).bbs$setCollarColor(dye);
        }
        else if (entity instanceof Shulker shulker)
        {
            Optional<DyeColor> prev = shulker.getVariant();

            restore.add(() -> shulker.setComponent(DataComponents.SHULKER_COLOR, prev.orElse(null)));
            shulker.setComponent(DataComponents.SHULKER_COLOR, dye);
        }
    }

    private MobVisualStateApplier()
    {}
}
