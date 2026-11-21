package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.mixin.client.PovHorseInventoryAccessor;
import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HorseScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.AbstractDonkeyEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.HorseScreenHandler;

/** Mount previews own their entity, body equipment and storage; nothing is spawned or ticked. */
public final class PovGuiMountAdapter
{
    public static void preset(PovGuiClip clip)
    {
        NbtCompound data = PovGuiMetadata.decode(clip.metadata.interpolate(0F, ""));
        if (!data.contains("mount"))
        {
            NbtCompound mount = new NbtCompound();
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

    public static void capture(Screen screen, NbtCompound data)
    {
        if (screen instanceof HorseScreen)
        {
            PovHorseScreenAccessor source = (PovHorseScreenAccessor) screen;
            AbstractHorseEntity horse = source.bbs$getPovHorse();
            NbtCompound mount = new NbtCompound();
            horse.writeCustomDataToNbt(mount);
            mount.putString("id", EntityType.getId(horse.getType()).toString());
            data.put("mount", mount);
            data.putInt("mount_columns", horse instanceof AbstractDonkeyEntity donkey && donkey.hasChest() ? donkey.getInventoryColumns() : 0);
        }
    }

    public static Screen create(PovGuiPlayer player, NbtCompound data)
    {
        NbtCompound mount = data.getCompound("mount");
        Entity entity = EntityType.get(mount.getString("id")).map(type -> type.create(player.getWorld())).orElse(null);
        if (!(entity instanceof AbstractHorseEntity horse))
        {
            return null;
        }
        horse.readCustomDataFromNbt(mount.copy());
        horse.setSilent(true);
        int columns = Math.max(0, Math.min(5, data.getInt("mount_columns")));
        if (((PovHorseInventoryAccessor) horse).bbs$getPovHorseStorage().size() < 1 + columns * 3)
        {
            return null;
        }
        HorseScreenHandler handler = new HorseScreenHandler(0, player.getInventory(),
            ((PovHorseInventoryAccessor) horse).bbs$getPovHorseStorage(), horse);
        player.currentScreenHandler = handler;
        return new HorseScreen(handler, player.getInventory(), horse);
    }

    private PovGuiMountAdapter()
    {}
}
