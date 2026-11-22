package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.client.render.PreviewEntityIds;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.mixin.client.PovHorseInventoryAccessor;
import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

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
            AbstractHorse horse = (AbstractHorse) source.bbs$getPovMount();
            TagValueOutput writeView = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, horse.registryAccess());
            horse.saveWithoutId(writeView);
            CompoundTag mount = writeView.buildResult();
            mount.putString("id", EntityType.getKey(horse.getType()).toString());
            data.put("mount", mount);
            data.putInt("mount_columns", source.bbs$getPovHorseColumns());
        }
    }

    public static Screen create(PovGuiPlayer player, CompoundTag data)
    {
        CompoundTag mount = data.getCompound("mount").orElseGet(CompoundTag::new);
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.tryParse(mount.getString("id").orElse(""))).map(type -> type.create(player.level(), EntitySpawnReason.COMMAND)).orElse(null);
        if (!(entity instanceof AbstractHorse horse))
        {
            return null;
        }
        horse.load(TagValueInput.create(ProblemReporter.DISCARDING, horse.registryAccess(), mount.copy()));
        PreviewEntityIds.assign(horse);
        horse.setSilent(true);
        int columns = Math.max(0, Math.min(5, data.getInt("mount_columns").orElse(0)));
        if (((PovHorseInventoryAccessor) horse).bbs$getPovHorseStorage().getContainerSize() < 1 + columns * 3)
        {
            return null;
        }
        HorseInventoryMenu handler = new HorseInventoryMenu(0, player.getInventory(),
            ((PovHorseInventoryAccessor) horse).bbs$getPovHorseStorage(), horse, columns);
        player.containerMenu = handler;
        return new HorseInventoryScreen(handler, player.getInventory(), horse, columns);
    }

    private PovGuiMountAdapter()
    {}
}
