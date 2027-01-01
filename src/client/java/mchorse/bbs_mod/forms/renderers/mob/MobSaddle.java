package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.mixin.client.HorseSaddleInvoker;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The saddle of horses, donkeys, mules and camels. The client only knows it by a flag of the data tracker: it does not
 * write {@code SaddleItem} to the NBT, and reading it there does not put the saddle on.
 */
public final class MobSaddle
{
    private static final String KEY = "SaddleItem";
    /** The bit of the horse flags that shows the saddle. */
    private static final int SADDLED_FLAG = 4;

    private MobSaddle()
    {}

    /** Makes the NBT written by a mob of the world say whether it is saddled. */
    public static void write(Entity entity, CompoundTag compound)
    {
        if (!(entity instanceof AbstractHorse horse))
        {
            return;
        }

        if (!horse.getItemBySlot(EquipmentSlot.SADDLE).isEmpty())
        {
            CompoundTag saddle = new CompoundTag();

            saddle.putString("id", "minecraft:saddle");
            saddle.putInt("count", 1);
            compound.put(KEY, saddle);
        }
        else
        {
            compound.remove(KEY);
        }
    }

    /** Puts the saddle on a mob of a form, or takes it off, as the NBT it was given says. */
    public static void apply(Entity entity, CompoundTag compound)
    {
        if (entity instanceof AbstractHorse horse)
        {
            boolean saddled = compound.contains(KEY);

            horse.setItemSlot(EquipmentSlot.SADDLE, saddled ? new ItemStack(Items.SADDLE) : ItemStack.EMPTY);
            ((HorseSaddleInvoker) horse).bbs$setHorseFlag(SADDLED_FLAG, saddled);
        }
    }
}
