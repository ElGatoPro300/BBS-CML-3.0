package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.mixin.client.PovHorseInventoryAccessor;
import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.inventory.HorseInventoryMenu;

/** Mount previews own their entity, body equipment and storage; nothing is spawned or ticked. */
public final class PovGuiMountAdapter
{
    public static void preset(PovGuiClip clip)
    {
        CompoundTag data = PovGuiMetadata.decode(clip.metadata.interpolate(0F, ""));
        if (!data.contains("mount"))
        {
            CompoundTag mount = new CompoundTag();
            mount.putString("id", "minecraft:horse");
            mount.putBoolean("Tame", true);
            data.put("mount", mount);
            clip.metadata.insert(0F, data.toString());
            for (int i = 0; i < 38; i++)
            {
                clip.slot(i);
            }
        }
    }

    public static void capture(Screen screen, CompoundTag data)
    {
        if (screen instanceof HorseInventoryScreen)
        {
            PovHorseScreenAccessor source = (PovHorseScreenAccessor) screen;
            AbstractHorse horse = source.bbs$getPovHorse();
            CompoundTag mount = new CompoundTag();
            horse.addAdditionalSaveData(mount);
            mount.putString("id", EntityType.getKey(horse.getType()).toString());
            data.put("mount", mount);
            data.putInt("mount_columns", horse instanceof AbstractChestedHorse donkey && donkey.hasChest() ? donkey.getInventoryColumns() : 0);
        }
    }

    public static Screen create(PovGuiPlayer player, CompoundTag data)
    {
        CompoundTag mount = data.getCompound("mount");
        Entity entity = EntityType.byString(mount.getString("id")).map(type -> type.create(player.level())).orElse(null);
        if (!(entity instanceof AbstractHorse horse))
        {
            return null;
        }
        horse.readAdditionalSaveData(mount.copy());
        horse.setSilent(true);
        int columns = Math.max(0, Math.min(5, data.getInt("mount_columns")));
        if (((PovHorseInventoryAccessor) horse).bbs$getPovHorseStorage().getContainerSize() < 1 + columns * 3)
        {
            return null;
        }
        HorseInventoryMenu handler = new HorseInventoryMenu(0, player.getInventory(),
            ((PovHorseInventoryAccessor) horse).bbs$getPovHorseStorage(), horse);
        player.containerMenu = handler;
        return new HorseInventoryScreen(handler, player.getInventory(), horse);
    }

    private PovGuiMountAdapter()
    {}
}
