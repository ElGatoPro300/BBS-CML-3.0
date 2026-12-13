package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.client.CatCollarInvoker;
import mchorse.bbs_mod.mixin.client.CreeperAnimationAccessor;
import mchorse.bbs_mod.mixin.client.LivingEntityLeaningAccessor;
import mchorse.bbs_mod.mixin.client.WolfCollarInvoker;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.ShulkerEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.state.property.Property;
import net.minecraft.util.DyeColor;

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
        boolean aggressive,
        float deathTime,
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
                form.mobAggressive.get(),
                form.mobDeathTime.get(),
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

    /**
     * The game turns a dying mob by its death ticks plus the transition of the frame minus one, so with a whole number of ticks that
     * is held while the transition runs from 0 to 1 over and over, the mob would shake. The ticks are the whole part of the time
     * here and {@link #deathDelta} gives the rest, so the turn follows the time exactly.
     */
    private static int deathTicks(float time)
    {
        return MathUtils.clamp((int) Math.floor(time), 1, 20);
    }

    /** The transition to draw a mob with when its death time is set: the fraction of that time, or the frame's own when it is not dying. */
    public static float deathDelta(Snapshot state, float transition)
    {
        if (state == null || state.deathTime() <= 0F)
        {
            return transition;
        }

        float time = state.deathTime();

        return time < 1F || time >= 20F ? 0F : time - (float) Math.floor(time);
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

            restore.add(() -> entity.setOnFire(prevFire));
            entity.setOnFire(true);
        }

        float frozen = MathUtils.clamp(state.frozen(), 0F, 1F);

        if (frozen > 0F)
        {
            int prevFrozen = entity.getFrozenTicks();

            restore.add(() -> entity.setFrozenTicks(prevFrozen));
            entity.setFrozenTicks(Math.round(frozen * entity.getMinFreezeDamageTicks()));
        }

        if (state.sneaking())
        {
            boolean prevSneak = entity.isSneaking();
            EntityPose prevPose = entity.getPose();

            restore.add(() ->
            {
                entity.setSneaking(prevSneak);
                entity.setPose(prevPose);
            });
            entity.setSneaking(true);
            entity.setPose(EntityPose.CROUCHING);
        }

        if (entity instanceof LivingEntity living)
        {
            applyLiving(living, state, restore);
        }

        if (state.charged() && entity instanceof CreeperEntity creeper)
        {
            TrackedData<Boolean> key = CreeperAnimationAccessor.bbs$getCharged();
            boolean prevCharged = creeper.getDataTracker().get(key);

            restore.add(() -> creeper.getDataTracker().set(key, prevCharged));
            creeper.getDataTracker().set(key, true);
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

        if (state.aggressive() && living instanceof MobEntity mob)
        {
            boolean prevAggressive = mob.isAttacking();

            restore.add(() -> mob.setAttacking(prevAggressive));
            mob.setAttacking(true);
        }

        if (state.deathTime() > 0F)
        {
            int prevDeath = living.deathTime;

            restore.add(() -> living.deathTime = prevDeath);
            living.deathTime = deathTicks(state.deathTime());
        }

        float swim = MathUtils.clamp(state.swimming(), 0F, 1F);

        if (swim > 0F)
        {
            LivingEntityLeaningAccessor leaning = (LivingEntityLeaningAccessor) living;
            float prevLean = leaning.bbs$getLeaningPitch();
            float prevLastLean = leaning.bbs$getLastLeaningPitch();
            EntityPose prevPose = living.getPose();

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
                living.setPose(EntityPose.SWIMMING);
            }
        }

        applySlot(living, EquipmentSlot.MAINHAND, state.mainHand(), restore);
        applySlot(living, EquipmentSlot.OFFHAND, state.offHand(), restore);
        applySlot(living, EquipmentSlot.HEAD, state.head(), restore);
        applySlot(living, EquipmentSlot.CHEST, state.chest(), restore);
        applySlot(living, EquipmentSlot.LEGS, state.legs(), restore);
        applySlot(living, EquipmentSlot.FEET, state.feet(), restore);

        if (living instanceof EndermanEntity enderman)
        {
            applyCarriedBlock(enderman, restore);
        }
    }

    /**
     * An enderman shows no items in its hands, only the block it carries, so a block in its main hand is carried.
     * Anything else leaves the block of its data alone.
     */
    private static void applyCarriedBlock(EndermanEntity enderman, List<Runnable> restore)
    {
        ItemStack stack = enderman.getEquippedStack(EquipmentSlot.MAINHAND);

        if (!(stack.getItem() instanceof BlockItem item))
        {
            return;
        }

        BlockState previous = enderman.getCarriedBlock();

        restore.add(() -> enderman.setCarriedBlock(previous));
        enderman.setCarriedBlock(withStateTag(item.getBlock().getDefaultState(), stack));
    }

    /** The block of the item with the properties of its BlockStateTag, as the item carries them in this version of the game. */
    private static BlockState withStateTag(BlockState state, ItemStack stack)
    {
        NbtCompound tag = stack.getNbt() == null ? null : stack.getNbt().getCompound("BlockStateTag");

        if (tag == null)
        {
            return state;
        }

        for (String key : tag.getKeys())
        {
            Property<?> property = state.getBlock().getStateManager().getProperty(key);

            if (property != null)
            {
                state = withProperty(state, property, tag.getString(key));
            }
        }

        return state;
    }

    private static <T extends Comparable<T>> BlockState withProperty(BlockState state, Property<T> property, String value)
    {
        return property.parse(value).map((parsed) -> state.with(property, parsed)).orElse(state);
    }

    private static void applySlot(LivingEntity living, EquipmentSlot slot, ItemStack stack, List<Runnable> restore)
    {
        if (stack == null || stack.isEmpty())
        {
            return;
        }

        ItemStack previous = living.getEquippedStack(slot).copy();

        restore.add(() -> living.equipStack(slot, previous));
        living.equipStack(slot, stack.copy());
    }

    private static void applyDyeColor(Entity entity, DyeColor dye, List<Runnable> restore)
    {
        if (entity instanceof SheepEntity sheep)
        {
            DyeColor prev = sheep.getColor();

            restore.add(() -> sheep.setColor(prev));
            sheep.setColor(dye);
        }
        else if (entity instanceof WolfEntity wolf)
        {
            DyeColor prev = wolf.getCollarColor();

            restore.add(() -> ((WolfCollarInvoker) wolf).bbs$setCollarColor(prev));
            ((WolfCollarInvoker) wolf).bbs$setCollarColor(dye);
        }
        else if (entity instanceof CatEntity cat)
        {
            DyeColor prev = cat.getCollarColor();

            restore.add(() -> ((CatCollarInvoker) cat).bbs$setCollarColor(prev));
            ((CatCollarInvoker) cat).bbs$setCollarColor(dye);
        }
        else if (entity instanceof ShulkerEntity shulker)
        {
            Optional<DyeColor> prev = shulker.getVariant();

            restore.add(() -> shulker.setVariant(prev));
            shulker.setVariant(Optional.of(dye));
        }
    }

    private MobVisualStateApplier()
    {}
}
